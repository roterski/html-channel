(ns html-channel.asks
  "`html-channel answer`: the agent answers the reader's asks in place, by
  applying a patch to the page's answers file (store/asks-file). The page file
  is never touched, so answering makes no revision and no reload.

  A patch is a JSON list of operations:
    {op answer    anchor body ask?}            HTML appended to the anchor's thread
    {op resolve   ask by note?}                closes ask `ask`; `by` lists the anchors
                                               that answer it; a note alone declines it.
                                               The resolved entry keeps the ask's anchor,
                                               kind and text
  An anchor is ID (a question), ID.KEY (one item of a rating) or ID=VALUE (one of
  a question's options), as in Moot keys.
  Anything else an answer changes on the page, an option added or a part
  revised, is a rewrite of the page, which an open tab takes without a reload
  (html-channel.events); 0.10's addOption and revise ops are refused with that.

  Contract
    Pre:  the page file exists (else caller bug: thrown).
    Post: either every operation is applied and `version` rose by exactly one, or
          the file is byte-identical and the thrown ex-info lists every problem
          by operation position (1-based) under :problems.
    Invariants: every op naming an open ask is in a patch that resolves that ask;
          an ask is resolved at most once; each stored op carries the :version of
          the patch that added it and the page :rev it was applied at.
  Writers are serialized across processes by a lock file beside the answers file."
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [clojure.string :as str]
            [html-channel.compose :as compose]
            [html-channel.store :as store])
  (:import [java.nio.file FileAlreadyExistsException]))

;; ---- the page's markup, read as tags ------------------------------------------

(defn- tags
  "Every start tag in `html`, as its source text."
  [html]
  (re-seq #"<[a-zA-Z][^>]*>" html))

(defn- attr
  "The value of attribute `a` in start tag `tag`, quoted with \" or ', or nil."
  [tag a]
  (some->> (re-find (re-pattern (str "\\s" (java.util.regex.Pattern/quote a) "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')")) tag)
           rest (some identity)))

(defn- has-attr? [tag a v] (= v (attr tag a)))

(defn- question-container?
  "True when a container on the page holds question `id`: its own data-question,
  or a rating of which it is an item."
  [html id]
  (or (some #(has-attr? % "data-question" id) (tags html))
      (contains? (compose/rating-items html) id)))

(defn- option-values
  "The values of question `id`'s button, radio and multi-choice options in `html`."
  [html id]
  (into (set (get (compose/multi-choice-values html) id))
       (for [t (tags html)
             :when (has-attr? t "data-decision" id)
             :let [v (or (attr t "data-choice")
                         (when (re-find #"(?i)\stype\s*=\s*[\"']?radio\b" t) (attr t "value")))]
             :when v]
         v)))

;; ---- checking ---------------------------------------------------------------------

(def op-names #{"answer" "resolve"})

(def removed-ops
  "Ops 0.10 had, refused with what to do instead."
  #{"addOption" "revise"})

(defn- blank-body? [b] (or (not (string? b)) (str/blank? b)))

(defn- anchor-problem
  "Why `anchor` can't hold an answer on a page whose markup is `html`, or nil."
  [html anchor]
  (if-let [[id value] (store/anchor-parts anchor)]
    (if value
      (when-not (contains? (option-values html id) value)
        (str "anchor " anchor ": question " id " has no "
             (if (contains? (compose/multi-choice-values html) id) "box" "button or radio option") " " value))
      (when-not (question-container? html id)
        (str "anchor " anchor ": no data-question=\"" id "\" container holds that question")))
    (str "anchor " (pr-str anchor) " is not ID or ID=VALUE")))

(defn- op-problem
  "Why op `o` can't apply to markup `html`, or nil. Ask references are checked apart (ask-problems)."
  [html {:keys [op anchor body ask by note] :as o}]
  (cond
    (not (map? o)) "must be an object"
    (removed-ops op) (str op " was removed in 1.0: change the page by rewriting it, which an open tab takes without a reload")
    (not (op-names op)) (str "op must be one of " (sort op-names) ", got " (pr-str op))
    (and ask (not (string? ask))) "ask must be an ask id"

    (= "answer" op)
    (cond (blank-body? body) "needs a body"
          :else (anchor-problem html anchor))

    (= "resolve" op)
    (cond (not (string? ask)) "needs the ask it resolves"
          (not (sequential? by)) "by must be a list of anchors"
          (not-every? store/anchor-parts by) "every entry of by must be ID or ID=VALUE"
          (and (empty? by) (or (not (string? note)) (str/blank? note))) "needs by, or a note saying why it is declined"
          (and (some? note) (not (string? note))) "note must be text")))

(defn- ask-problems
  "[[position message]] for the patch's references to asks: each must be an ask
  of the page; an open ask named by any op must be resolved in the patch; an ask
  is resolved at most once, and only while open."
  [patch known open]
  (let [resolves (frequencies (keep #(when (and (map? %) (= "resolve" (:op %))) (:ask %)) patch))]
    (concat
     (for [[i o] (map-indexed vector patch)
           :when (map? o)
           :let [{:keys [op ask]} o]
           :when (string? ask)
           :let [m (cond
                     (not (known ask)) (str "ask " ask " is not an ask of this page")
                     (and (= "resolve" op) (not (open ask))) (str "ask " ask " is already resolved")
                     (and (= "resolve" op) (> (resolves ask) 1)) (str "ask " ask " is resolved more than once")
                     (and (not= "resolve" op) (open ask) (not (resolves ask)))
                     (str "ask " ask " is open: end the patch with {\"op\": \"resolve\", \"ask\": \"" ask "\", \"by\": [...]}"))]
           :when m]
       [i m]))))

(defn problems
  "Every problem of `patch` against the page markup `page-html`, the answers
  file `answers` and the page's decisions entries `es`, as strings naming the
  op's 1-based position."
  [patch page-html answers es page]
  (if-not (and (sequential? patch) (seq patch))
    ["a patch is a non-empty JSON list of operations"]
    (let [known (set (map :ask (store/asks-in es page)))
          open (set (map :ask (store/open-asks es page answers)))
          shape (keep-indexed (fn [i o] (some->> (op-problem page-html o) (vector i))) patch)
          refs (ask-problems patch known open)]
      (->> (concat shape refs)
           (sort-by first)
           (mapv (fn [[i m]] (let [o (nth patch i nil)]
                               (str "op " (inc i) " (" (or (when (map? o) (:op o)) "?") "): " m))))))))

;; ---- writing ----------------------------------------------------------------------

(def ^:private in-process-lock (Object.))

(def lock-stale-ms
  "A lock file older than this was left by a writer that died: no patch takes this long."
  30000)

(defn- with-file-lock
  "Runs `f` holding `lock-path`, a lock file other processes honour: creating a
  file fails when it exists, so one writer at a time holds it."
  [lock-path f]
  (locking in-process-lock
    (loop []
      (if (try (fs/create-file lock-path) true (catch FileAlreadyExistsException _ false))
        (try (f) (finally (fs/delete-if-exists lock-path)))
        (do (when (some-> (try (fs/last-modified-time lock-path) (catch Exception _ nil))
                          fs/file-time->millis
                          (< (- (System/currentTimeMillis) lock-stale-ms)))
              (fs/delete-if-exists lock-path))
            (Thread/sleep 10)
            (recur))))))

(defn- write-atomically! [path text]
  (let [tmp (fs/create-temp-file {:dir (fs/parent path) :prefix ".asks-"})]
    (try
      (spit (fs/file tmp) text)
      (fs/move tmp path {:replace-existing true :atomic-move true})
      (finally (fs/delete-if-exists tmp)))))

(defn answer!
  "Applies `patch` (a parsed list of ops, keyword keys) to the answers file of
  `session`/`page`. Returns {:version :applied :resolved [ask ids] :asks [open asks]}.
  See the namespace doc for the contract."
  [root session page patch]
  (let [f (store/page-file root session page)]
    (when-not (fs/regular-file? f)
      (throw (ex-info (str "no page at " f "; write it first") {})))
    (let [lock (fs/path (store/session-dir root session) (str "." page ".asks.lock"))]
      (with-file-lock lock
        (fn []
          (let [answers (store/read-answers root session page)
                es (filterv #(= page (:page %)) (store/entries root session))
                ps (problems patch (slurp (fs/file f)) answers es page)]
            (when (seq ps)
              (throw (ex-info (str "the patch was refused, nothing changed:\n" (str/join "\n" ps)) {:problems ps})))
            (let [rev (store/current-rev! root session page)
                  version (inc (:version answers))
                  at (str (java.time.Instant/now))
                  stamp #(assoc % :version version :rev rev :at at)
                  resolves (filter #(= "resolve" (:op %)) patch)
                  asked (into {} (map (juxt :ask identity)) (store/asks-in es page))
                  written (-> answers
                              (assoc :version version)
                              (update :ops into (map stamp (remove #(= "resolve" (:op %)) patch)))
                              (update :resolved into (for [{:keys [ask by note]} resolves]
                                                       [(keyword ask) (cond-> (stamp {:by (vec by)})
                                                                        note (assoc :note note)
                                                                        ;; what was asked, so the page shows it after a reload
                                                                        true (merge (select-keys (asked ask) [:anchor :kind :text])))])))]
              (write-atomically! (store/asks-file root session page) (json/generate-string written {:pretty true}))
              {:version version
               :applied (count patch)
               :resolved (mapv :ask resolves)
               :asks (store/open-asks es page written)})))))))

(defn read-patch
  "The patch in JSON file `path`, keys as keywords. Throws when it isn't JSON."
  [path]
  (when-not (fs/regular-file? path)
    (throw (ex-info (str "no such file: " path) {})))
  (try (json/parse-string (slurp (fs/file path)) true)
       (catch Exception e (throw (ex-info (str path " isn't JSON: " (ex-message e)) {})))))
