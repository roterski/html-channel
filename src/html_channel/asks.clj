(ns html-channel.asks
  "`html-channel answer`: the agent answers the reader's asks in place, by
  applying a patch to the page's answers file (store/asks-file). The page file
  is never touched, so answering makes no revision and no reload.

  A patch is a JSON list of operations:
    {op answer    anchor body ask?}            HTML appended to the anchor's thread
    {op addOption question body ask?}          one new option control of `question`
    {op revise    question part body option? ask?}
                                               new HTML for the [data-part=part] region
                                               of `question`; `option` names the option
                                               whose meaning it changes, if any
    {op resolve   ask by note?}                closes ask `ask`; `by` lists the anchors
                                               that answer it; a note alone declines it.
                                               The resolved entry keeps the ask's anchor,
                                               kind and text
  An anchor is ID (a question) or ID=VALUE (one of its options), as in Moot keys.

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

(defn- question-container? [html id] (some #(has-attr? % "data-question" id) (tags html)))

(defn- answered-by? [html id] (some #(has-attr? % "data-decision" id) (tags html)))

(defn- option-values
  "The values of question `id`'s button and radio options in `html`."
  [html id]
  (set (for [t (tags html)
             :when (has-attr? t "data-decision" id)
             :let [v (or (attr t "data-choice")
                         (when (re-find #"(?i)\stype\s*=\s*[\"']?radio\b" t) (attr t "value")))]
             :when v]
         v)))

(defn- part-count [html part] (count (filter #(has-attr? % "data-part" part) (tags html))))

;; ---- checking ---------------------------------------------------------------------

(def op-names #{"answer" "addOption" "revise" "resolve"})

(defn- blank-body? [b] (or (not (string? b)) (str/blank? b)))

(defn- anchor-problem
  "Why `anchor` can't hold an answer on a page whose markup is `html`, or nil."
  [html anchor]
  (if-let [[id value] (store/anchor-parts anchor)]
    (if value
      (when-not (contains? (option-values html id) value)
        (str "anchor " anchor ": question " id " has no button or radio option " value))
      (when-not (question-container? html id)
        (str "anchor " anchor ": no data-question=\"" id "\" container holds that question")))
    (str "anchor " (pr-str anchor) " is not ID or ID=VALUE")))

(defn- option-body-problem
  "Why `body` isn't one new option of `question` on a page whose markup is `html`, or nil."
  [html question body]
  (let [controls (filter #(attr % "data-decision") (tags body))
        values (option-values body question)]
    (cond
      (not= 1 (count controls)) (str "its body must hold exactly one data-decision control, not " (count controls))
      (not= question (attr (first controls) "data-decision")) (str "its control answers " (pr-str (attr (first controls) "data-decision")) ", not " question)
      (empty? values) "its control must be a button with data-choice or a radio with a value"
      (contains? (option-values html question) (first values)) (str "question " question " already has an option " (first values)))))

(defn- op-problem
  "Why op `o` can't apply to markup `html`, or nil. Ask references are checked apart (ask-problems)."
  [html {:keys [op anchor question part body option ask by note] :as o}]
  (cond
    (not (map? o)) "must be an object"
    (not (op-names op)) (str "op must be one of " (sort op-names) ", got " (pr-str op))
    (and ask (not (string? ask))) "ask must be an ask id"

    (= "answer" op)
    (cond (blank-body? body) "needs a body"
          :else (anchor-problem html anchor))

    (= "addOption" op)
    (cond (not (answered-by? html question)) (str "question " (pr-str question) " has no control on the page")
          (blank-body? body) "needs a body"
          :else (option-body-problem html question body))

    (= "revise" op)
    (cond (not (question-container? html question)) (str "no data-question=" (pr-str question) " container")
          (not (string? part)) "needs a part"
          (not= 1 (part-count html part)) (str "data-part=" (pr-str part) " appears " (part-count html part) " times on the page, not once")
          (blank-body? body) "needs a body"
          (str/includes? body "data-decision") "its body holds a data-decision control: a revision never adds or replaces controls (use addOption)"
          (and option (not (contains? (option-values html question) option))) (str "question " question " has no option " (pr-str option)))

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
  "Every problem of `patch` against the page markup `page-html` at revision
  `rev`, the answers file `answers` and the page's decisions entries `es`, as
  strings naming the op's 1-based position. Options added at `rev` (in the file,
  then earlier in the patch) count as markup: like the page, earlier revisions'
  in-place options don't (decide.asks)."
  [patch page-html rev answers es page]
  (if-not (and (sequential? patch) (seq patch))
    ["a patch is a non-empty JSON list of operations"]
    (let [known (set (map :ask (store/asks-in es page)))
          open (set (map :ask (store/open-asks es page answers)))
          added (fn [ops] (str/join "\n" (keep #(when (= "addOption" (:op %)) (:body %)) ops)))
          base (str page-html "\n" (added (filter #(= rev (:rev %)) (:ops answers))))
          shape (keep-indexed (fn [i o]
                                (let [html (str base "\n" (added (take i patch)))]
                                  (some->> (op-problem html o) (vector i))))
                              patch)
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
                ps (problems patch (slurp (fs/file f)) (store/current-rev! root session page) answers es page)]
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
