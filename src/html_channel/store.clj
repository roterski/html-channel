(ns html-channel.store
  "Pages, revision snapshots and decisions under one channel root.

    <root>/<session>/<page>.html        written by the agent
    <root>/<session>/<page>@<n>.html    snapshot of revision n
    <root>/<session>/decisions.jsonl    append-only {page session rev id value at}, and on a questions
                                        page what `answer-context-keys` lists
    <root>/<session>/<page>.questions.edn  a questions page's questions, written only by html-channel.questions
    <root>/<session>/errors.jsonl       append-only {page session rev kind message source? at},
                                        one line per distinct error and revision
    <root>/<session>/<page>.asks.json   the agent's answers to the reader's asks
                                        {version ops resolved}, written only by html-channel.asks
    <root>/<session>/.check/            git-ignored: screenshots <page>@<rev>-<scheme>.png, and
                                        <check>.ran / <check>.errors.jsonl while a check runs

  Invariants:
  - decisions.jsonl and errors.jsonl are only ever appended to;
  - snapshot n+1 differs in content from snapshot n;
  - `value: null` means the answer was cleared.

  Every reader and writer goes through `current-rev!` first, so a rewritten
  page gets its new revision no matter which entry point notices it."
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [clojure.string :as str]
            [html-channel.compose :as compose])
  (:import [java.nio.file Files FileAlreadyExistsException]
           [java.security MessageDigest]))

(def default-root "ai/html-channel")

(defn project-dir
  "The project relative paths resolve against: $CLAUDE_PROJECT_DIR, else the cwd."
  ([] (project-dir (System/getenv)))
  ([env] (or (not-empty (get env "CLAUDE_PROJECT_DIR")) (System/getProperty "user.dir"))))

(defn root-from
  "The channel root: `opt`, else $HTML_CHANNEL_ROOT, else `default-root`.
  A relative root resolves against the project (project-dir)."
  ([opt] (root-from opt (System/getenv)))
  ([opt env]
   (str (fs/path (project-dir env) (or opt (not-empty (get env "HTML_CHANNEL_ROOT")) default-root)))))

(def name-re #"[a-z0-9][a-z0-9-]{0,63}")

(defn valid-name? [s] (and (string? s) (boolean (re-matches name-re s))))

(defn- check-name! [kind s]
  (when-not (valid-name? s)
    (throw (ex-info (str kind " must match " name-re ", got " (pr-str s)) {:status 400}))))

(defn session-dir [root session]
  (check-name! "session" session)
  (fs/path root session))

(defn page-file [root session page]
  (check-name! "page" page)
  (fs/path (session-dir root session) (str page ".html")))

(defn snapshot-file [root session page n]
  (fs/path (session-dir root session) (str page "@" n ".html")))

(defn decisions-file [root session]
  (fs/path (session-dir root session) "decisions.jsonl"))

(defn errors-file [root session]
  (fs/path (session-dir root session) "errors.jsonl"))

(defn asks-file [root session page]
  (check-name! "page" page)
  (fs/path (session-dir root session) (str page ".asks.json")))

(defn check-dir [root session]
  (fs/path (session-dir root session) ".check"))

(defn- sha256 [f]
  (.digest (MessageDigest/getInstance "SHA-256") (Files/readAllBytes f)))

(defn latest-snapshot
  "Highest n with an existing `<page>@<n>.html`, or 0."
  [root session page]
  (let [dir (session-dir root session)
        re (re-pattern (str "\\Q" page "\\E@(\\d+)\\.html"))]
    (if-not (fs/directory? dir)
      0
      (transduce (keep #(some-> (re-matches re (str (fs/file-name %))) second parse-long))
                 max 0 (fs/list-dir dir)))))

(defn- link-snapshot!
  "Atomically publishes a copy of `page` as `target`: copy to a temp file, then
  hard-link it into place, which fails if `target` already exists."
  [page target]
  (let [tmp (fs/create-temp-file {:dir (fs/parent target) :prefix ".snapshot-"})]
    (try
      (fs/copy page tmp {:replace-existing true})
      (Files/createLink target tmp)
      true
      (catch FileAlreadyExistsException _ false)
      (finally (fs/delete-if-exists tmp)))))

(defn current-rev!
  "The page's current revision, snapshotting it first when its content differs
  from the latest snapshot. 0 when the page has never existed.
  Safe to call from several processes at once: one snapshot per change."
  [root session page]
  (let [f (page-file root session page)]
    (loop []
      (let [n (latest-snapshot root session page)]
        (cond
          (not (fs/regular-file? f)) n
          (and (pos? n) (MessageDigest/isEqual (sha256 f) (sha256 (snapshot-file root session page n)))) n
          (link-snapshot! f (snapshot-file root session page (inc n))) (inc n)
          :else (recur))))))

(defn- read-jsonl
  "Every parseable line of `f`, oldest first; [] when `f` doesn't exist."
  [f]
  (if (fs/exists? f)
    (keep #(try (json/parse-string % true) (catch Exception _ nil)) (fs/read-all-lines f))
    []))

(defn entries
  "Every entry in the session's decisions file, oldest first. Unparseable lines are skipped."
  [root session]
  (read-jsonl (decisions-file root session)))

(def answer-context-keys
  "What a questions page saves with an answer (decide.interview), next to its value:
    :wording   the text and options the reader saw when answering
    :place     the question's place among those opened
    :skipped   true when they skipped it: its value is null
    :outcomes  with Done's status, what became of each question"
  [:wording :place :skipped :outcomes])

(def per-revision-ids
  "Decision ids that count only at the revision they were given in, so they
  never carry over: the Done button, requests to go deeper, and what the runtime
  records on Done: the code-link settings, the map of the page's diff hunks, the
  map of what the page's links made moot, and the asks still open."
  #{"status" "deeper" "sources" "hunks" "moot" "asks"})

(defn- deeper-in
  "Targets requested on `page` at revision `rev` among entries `es`, once each, in order."
  [es page rev]
  (->> es
       (filter #(and (= page (:page %)) (= "deeper" (:id %)) (= rev (:rev %)) (string? (:value %))))
       (map :value) distinct vec))

(defn deeper-requests
  "{:targets :upto}: the targets requested on `page` at revision `rev` by
  entries [from, upto) of the session's decisions file, where upto is how many
  entries this read saw. Passing upto back as the next `from` misses nothing."
  [root session page rev from]
  (let [es (vec (entries root session))]
    {:targets (deeper-in (subvec es (min from (count es))) page rev)
     :upto (count es)}))

;; ---- asks ------------------------------------------------------------------------
;; An ask is the reader asking about a question or an option without leaving the
;; page: one decisions entry with id "ask" whose value is
;;   {ask "ask-…" anchor "ID"|"ID=VALUE" kind "ask"|"more" text context?}
;; It stays open, across revisions, until the page's answers file resolves it.

(def ask-id-re #"ask-[a-z0-9-]{1,64}")

(def ask-kinds #{"ask" "more"})

(defn anchor-parts
  "[id value] of anchor `a`: [\"evict\" nil] for \"evict\", [\"evict\" \"lru\"] for
  \"evict=lru\". nil when `a` isn't an anchor."
  [a]
  (when (string? a)
    (let [[id value :as parts] (str/split a #"=" 2)]
      (when (and (seq id) (or (= 1 (count parts)) (seq value)))
        [id value]))))

(defn ask-problem
  "Why `value` can't be an ask's value, or nil when it can."
  [value]
  (let [{:keys [ask anchor kind text context]} value]
    (cond
      (not (map? value)) "an ask's value must be an object"
      (not (and (string? ask) (re-matches ask-id-re ask))) (str "an ask needs an id matching " ask-id-re)
      (not (anchor-parts anchor)) "an ask needs an anchor, ID or ID=VALUE"
      (not (ask-kinds kind)) (str "an ask's kind must be one of " (sort ask-kinds))
      (not (string? text)) "an ask needs a string text"
      (and (= "ask" kind) (str/blank? text)) "an ask of kind ask needs a question in its text"
      (not (or (nil? context) (map? context))) "an ask's context must be an object")))

(def empty-answers {:version 0 :ops [] :resolved {}})

(declare append-error!)

(defn read-answers
  "The page's answers file, {:version :ops :resolved}; `empty-answers` when there
  is none. Keys are keywords, so :resolved is keyed by (keyword ask-id).
  Throws when the file isn't one: only html-channel.asks writes it, atomically."
  [root session page]
  (let [f (asks-file root session page)]
    (if-not (fs/exists? f)
      empty-answers
      (let [m (try (json/parse-string (slurp (fs/file f)) true)
                   (catch Exception e
                     (throw (ex-info (str f " isn't JSON: " (ex-message e)) {}))))]
        (when-not (and (map? m) (integer? (:version m)) (vector? (:ops m)) (map? (:resolved m)))
          (throw (ex-info (str f " isn't an answers file: it needs version, ops and resolved") {})))
        m))))

(defn answers-or-empty
  "`read-answers` for readers (the poll, wait, decisions, export): a file that
  isn't an answers file reads as `empty-answers`, and is recorded as an `ask`
  error of the page, once per revision, so one bad file never takes the page,
  its poll or a wait down. `html-channel answer` reads strictly and refuses it."
  [root session page]
  (try (read-answers root session page)
       (catch clojure.lang.ExceptionInfo e
         (append-error! root session {:page page :kind "ask" :source "answers-file"
                                      :message (str (ex-message e) "; it reads as empty until fixed")})
         empty-answers)))

(defn asks-in
  "The asks recorded on `page` among entries `es`, oldest first, once each: an
  ask id recorded twice keeps its first entry. Each is its value plus :rev and :at."
  [es page]
  (->> es
       (filter #(and (= page (:page %)) (= "ask" (:id %)) (nil? (ask-problem (:value %)))))
       (reduce (fn [[seen out] e]
                 (let [id (get-in e [:value :ask])]
                   (if (seen id)
                     [seen out]
                     [(conj seen id) (conj out (merge (select-keys (:value e) [:ask :anchor :kind :text :context])
                                                      (select-keys e [:rev :at])))])))
               [#{} []])
       second))

(defn open-asks
  "The asks on `page` that `answers` hasn't resolved, oldest first."
  [es page answers]
  (filterv #(not (contains? (:resolved answers) (keyword (:ask %)))) (asks-in es page)))

;; compose/questions of recent snapshots, which never change: {:qs {[root session
;; page n] questions} :order [key …]}, oldest first, at most `questions-memo-size`
(def questions-memo (atom {:qs {} :order []}))

(def questions-memo-size
  "How many snapshots' questions are kept: enough for every page a reader has
  open, bounded so a server that runs for days doesn't grow without end."
  256)

(defn- remember-questions!
  "Keeps `qs` for key `k`, forgetting the oldest kept when there are too many."
  [k qs]
  (swap! questions-memo
         (fn [{:keys [order] :as m}]
           (let [order (conj order k)
                 drop-n (max 0 (- (count order) questions-memo-size))]
             {:qs (apply dissoc (assoc (:qs m) k qs) (take drop-n order))
              :order (vec (drop drop-n order))}))))

(defn- questions-at
  "compose/questions of revision `n`'s snapshot; {} when it doesn't exist."
  [root session page n]
  (let [k [root session page n]]
    (or (get-in @questions-memo [:qs k])
        (let [f (snapshot-file root session page n)
              qs (if (fs/regular-file? f) (compose/questions (slurp (fs/file f))) {})]
          (remember-questions! k qs)
          qs))))

(defn- current-since?
  "True when answer `id`, given at revision `from`, counts at revision `to`: a
  question container holds it at `to`, and that container's markup is the same
  at `from`. An answer outside every container never is."
  [root session page id from to]
  (let [now (questions-at root session page to)]
    (when-let [q (compose/question-of now id)]
      (= (get-in now [q :source]) (get-in (questions-at root session page from) [q :source])))))

(defn effective
  "{:rev :done :deeper :asks :decisions {id {:value :rev :at}}} for one page.
  Each id takes its latest entry across all revisions (answers carry over),
  except `per-revision-ids`, which count only when given at the current revision.
  A carried answer whose question container is unchanged since it was given
  counts at the current revision: its :rev is the current one (current-since?),
  so it isn't shown carried. Carried only where the question changed.
  :deeper lists every target requested at the current revision, in order.
  :asks lists the open asks, whatever revision they were given at; asks are
  requests, not answers, so `ask` is never among :decisions."
  [root session page]
  (let [rev (current-rev! root session page)
        es (filter #(and (= page (:page %)) (string? (:id %))) (entries root session))
        latest (reduce (fn [m {:keys [id] :as e}]
                         (if (or (not (per-revision-ids id)) (= rev (:rev e)))
                           (assoc m id (select-keys e (into [:value :rev :at] answer-context-keys)))
                           m))
                       {} es)]
    {:rev rev
     :done (= "done" (get-in latest ["status" :value]))
     :decisions (into {} (map (fn [[id e]]
                                [id (if (and (< (:rev e) rev) (not (per-revision-ids id))
                                             (current-since? root session page id (:rev e) rev))
                                      (assoc e :rev rev)
                                      e)]))
                      (dissoc latest "deeper" "ask"))
     :deeper (deeper-in es page rev)
     :asks (open-asks es page (answers-or-empty root session page))}))

;; ---- live regions ---------------------------------------------------------------------
;; A change to an answer a data-live region lists wakes the agent's wait with
;; status answer (html-channel.wait). Each change is reported once: a cursor per
;; page, <session>/.<page>.live = {rev upto}, says how many decisions entries an
;; answer exit has read at that revision.

(defn live-cursor-file [root session page]
  (check-name! "page" page)
  (fs/path (session-dir root session) (str "." page ".live")))

(defn live-cursor
  "How many entries an answer exit at revision `rev` has read: the cursor's upto
  when it is for `rev`, else 0."
  [root session page rev]
  (let [f (live-cursor-file root session page)
        c (when (fs/exists? f) (try (json/parse-string (slurp (fs/file f)) true) (catch Exception _ nil)))]
    (if (and (map? c) (= rev (:rev c)) (integer? (:upto c))) (:upto c) 0)))

(defn advance-live-cursor!
  "Records that an answer exit at revision `rev` has read `upto` entries."
  [root session page rev upto]
  (spit (fs/file (live-cursor-file root session page)) (json/generate-string {:rev rev :upto upto})))

(defn live-changes
  "{:changed [id …] :count n :upto m}: the ids among `listed` answered on `page` at
  revision `rev` in decisions entries [from, upto), in first-change order, and how
  many such entries there are."
  [root session page rev listed from]
  (let [es (vec (entries root session))
        hits (filter #(and (= page (:page %)) (= rev (:rev %)) (contains? listed (:id %)))
                     (subvec es (min from (count es))))]
    {:changed (vec (distinct (map :id hits))) :count (count hits) :upto (count es)}))

(def ^:private write-lock (Object.))

(defn append-entry!
  "Appends one decision and returns it as stored.
  `session` comes from the caller (the URL), never from the entry.
  A missing `rev` means the current one; a rev from the future is a caller bug."
  [root session entry]
  (let [{:keys [page id rev]} entry
        _ (check-name! "page" page)
        _ (when-not (string? id) (throw (ex-info "entry needs a string id" {:status 400})))
        current (current-rev! root session page)
        rev (if (nil? rev) current rev)]
    (when-not (and (integer? rev) (<= rev current))
      (throw (ex-info (str "rev " (pr-str rev) " is not a known revision (current " current ")")
                      {:status 400})))
    (when-let [problem (and (= "ask" id) (ask-problem (:value entry)))]
      (throw (ex-info problem {:status 400})))
    (let [stored (-> (select-keys entry (into [:page :id :value :at] answer-context-keys))
                     (assoc :session session :rev rev)
                     (update :at #(or % (str (java.time.Instant/now)))))]
      (locking write-lock
        (fs/create-dirs (session-dir root session))
        (spit (fs/file (decisions-file root session)) (str (json/generate-string stored) "\n") :append true))
      stored)))

(def error-kinds #{"load" "js" "viz" "undeclared" "dialog" "explorable" "inert" "unprobed" "code-link" "statechart" "highlight" "diff" "moot" "ask" "reserved-id" "morph" "attr" "live" "choice" "questions"})

(defn- check-error-file
  "The errors one headless check's page load reported."
  [root session check]
  (fs/path (check-dir root session) (str check ".errors.jsonl")))

(defn- check-ran-file
  "Present once /_kit/boot.js reported in during a check; holds the page name."
  [root session check]
  (fs/path (check-dir root session) (str check ".ran")))

(defn- probe-file
  "The interaction probe's last stage during a check, \"started\" or \"done\"."
  [root session check]
  (fs/path (check-dir root session) (str check ".probe")))

(defn- valid-error
  "The page error a client sent, as stored: stamped with the page's current
  revision and the server's clock; a non-string `source` is dropped.
  `session` comes from the caller (the URL), never from the error."
  [root session {:keys [page kind message check] :as error}]
  (check-name! "page" page)
  (when check (check-name! "check" check))
  (when-not (error-kinds kind)
    (throw (ex-info (str "error kind must be one of " (sort error-kinds) ", got " (pr-str kind)) {:status 400})))
  (when-not (string? message)
    (throw (ex-info "error needs a string message" {:status 400})))
  (-> (select-keys error [:page :kind :message])
      (merge (into {} (filter (comp string? val)) (select-keys error [:source])))
      (assoc :session session :rev (current-rev! root session page) :at (str (java.time.Instant/now)))))

(defn- same-error? [a b]
  (= (select-keys a [:page :rev :kind :message :source]) (select-keys b [:page :rev :kind :message :source])))

(defn append-error!
  "Stores one page error and returns it as stored.
  A reader's page load goes to errors.jsonl, once per distinct error and
  revision: reloads add nothing, so the file grows only with new errors.
  A headless check's load (`check` set) goes to that check's own file under
  .check/, which `discard-check!` deletes."
  [root session error]
  (let [stored (valid-error root session error)
        check (:check error)
        f (if check (check-error-file root session check) (errors-file root session))]
    (locking write-lock
      (fs/create-dirs (fs/parent f))
      (when-not (and (nil? check) (some #(same-error? stored %) (read-jsonl f)))
        (spit (fs/file f) (str (json/generate-string stored) "\n") :append true)))
    stored))

(defn errors
  "The page's errors at revision `rev`, one per distinct {kind message source},
  oldest first: readers' page loads, or with `check` only that check's load.
  Lines without string kind, message and at are skipped, so no single line can
  make this throw."
  ([root session page rev] (errors root session page rev nil))
  ([root session page rev check]
   (->> (read-jsonl (if check (check-error-file root session check) (errors-file root session)))
        (filter #(and (map? %) (= page (:page %)) (= rev (:rev %)) (nil? (:check %))
                      (string? (:kind %)) (string? (:message %)) (string? (:at %))))
        (group-by (juxt :kind :message :source))
        vals
        (map #(select-keys (first %) [:kind :message :source :at]))
        (sort-by :at)
        vec)))

(def probe-stages #{"started" "done"})

(defn append-check-run!
  "Records that /_kit/boot.js ran on `page` during check `check`, or, with
  `probe`, the stage the interaction probe reached."
  [root session {:keys [page check probe]}]
  (check-name! "page" page)
  (check-name! "check" check)
  (when (and probe (not (probe-stages probe)))
    (throw (ex-info (str "probe must be one of " (sort probe-stages) ", got " (pr-str probe)) {:status 400})))
  (let [f (if probe (probe-file root session check) (check-ran-file root session check))]
    (fs/create-dirs (fs/parent f))
    (spit (fs/file f) (or probe page))
    {:page page :check check}))

(defn probe-stage
  "The stage the interaction probe last reported during check `check`, or nil."
  [root session check]
  (let [f (probe-file root session check)]
    (when (fs/exists? f) (slurp (fs/file f)))))

(defn check-ran?
  "True when /_kit/boot.js reported in on `page` during check `check`."
  [root session page check]
  (let [f (check-ran-file root session check)]
    (and (fs/exists? f) (= page (slurp (fs/file f))))))

(defn discard-check!
  "Deletes what check `check` recorded; its screenshots stay."
  [root session check]
  (fs/delete-if-exists (check-error-file root session check))
  (fs/delete-if-exists (check-ran-file root session check))
  (fs/delete-if-exists (probe-file root session check)))

(defn page-state
  "What the agent reads about a page: `effective` plus :errors at the current revision."
  [root session page]
  (let [eff (effective root session page)]
    (assoc eff :errors (errors root session page (:rev eff)))))

(defn pages
  "{session [page …]} for every page file under root, snapshots excluded."
  [root]
  (into (sorted-map)
        (for [d (when (fs/directory? root) (fs/list-dir root))
              :let [s (str (fs/file-name d))]
              :when (and (fs/directory? d) (valid-name? s))
              :let [ps (->> (fs/list-dir d)
                            (keep #(second (re-matches #"([a-z0-9][a-z0-9-]*)\.html" (str (fs/file-name %)))))
                            sort)]
              :when (seq ps)]
          [s (vec ps)])))
