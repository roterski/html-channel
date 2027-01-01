(ns html-channel.send-questions
  "Starts a questions page, and adds questions to it (see html-channel.questions).

  Contract of `send!`
    Post: either the page has the new questions and its version rose by one,
          or nothing changed and the thrown ex-info lists every problem under :problems.
    Invariant: the questions on the page passed path-dependent.checker together.
  Writers are serialized across processes by a lock file.

  Loaded, with the checker, only when questions are sent."
  (:require [babashka.fs :as fs]
            [clojure.edn :as edn]
            [clojure.string :as str]
            [html-channel.lock :as lock]
            [html-channel.questions :as questions]
            [html-channel.store :as store]
            [path-dependent.checker :as checker]))

;; ---- what an agent may write --------------------------------------------------------

(def ^:private first-keys #{:title :intro :confidence :libs :repos :derive :questions})
(def ^:private addition-keys #{:derive :questions})
(def ^:private question-keys #{:id :type :text :when :after :evidence :wakes :options :min :max :step})
(def ^:private option-keys #{:id :label :detail :recommended})
(def ^:private types #{:single-choice :multi-choice :range :free-text})

(def ^:private reserved-ids
  "Ids the kit gives a meaning of its own (decide.reserved), and names every JavaScript object has,
  which the lib can't keep apart in a browser."
  #{"status" "deeper" "ask" "asks" "sources" "hunks" "moot" "notes" "constructor"})

(defn- name-problem
  "Why `id` can't name a question, or nil."
  [id]
  (let [s (when (simple-keyword? id) (name id))]
    (cond
      (not (and s (re-matches #"[a-z][a-z0-9-]*" s))) "an id is a keyword of lower-case letters, digits and -, such as :cache-size"
      (reserved-ids s) "the kit reserves this id: give it another"
      (re-find #"-(note|confidence)$" s) "an id can't end in -note or -confidence, which the kit adds itself")))

(defn- derived-name-problem [id]
  (when-not (and (simple-keyword? id) (re-matches #"[a-z][a-z0-9?-]*" (name id)) (not= "constructor" (name id)))
    "a derived value's name is a keyword of lower-case letters, digits, ? and -"))

(defn- unknown-keys [m known what]
  (when-let [unknown (seq (remove known (keys m)))]
    (str what " has unknown keys " (str/join ", " (map pr-str unknown)) ": it takes " (str/join ", " (sort known)))))

(defn- text-or-nil? [x] (or (nil? x) (string? x)))

(defn- option-problems [{:keys [id detail recommended] :as option}]
  (if-not (map? option)
    ["an option is a map with :id and :label"]
    (remove nil?
            [(unknown-keys option option-keys (str "option " (pr-str id)))
             (when-not (and (simple-keyword? id) (re-matches #"[A-Za-z0-9][A-Za-z0-9_.-]*" (name id)))
               (str "option id " (pr-str id) " must be a keyword of letters, digits, _ . and -"))
             (when-not (text-or-nil? detail) (str "option " (pr-str id) ": :detail is HTML in a string"))
             (when-not (contains? #{nil true false} recommended) (str "option " (pr-str id) ": :recommended is true or false"))])))

(defn- question-problems [{:keys [id type evidence wakes options] :as question}]
  (if-not (map? question)
    ["a question is a map"]
    (remove nil?
            (concat
             [(name-problem id)
              (unknown-keys question question-keys "it")
              (when-not (types type)
                (str ":type is one of " (str/join ", " (sort types)) ", not " (pr-str type)
                     "; ranking, ratings and choices per diff hunk need an ordinary page"))
              (when-not (text-or-nil? evidence) ":evidence is HTML in a string")
              (when-not (contains? #{nil true false} wakes) ":wakes is true or false")]
             (when (sequential? options) (mapcat option-problems options))))))

(defn- shape-problems
  "What is wrong with `sent` before the checker looks at it, each naming its question."
  [sent first?]
  (if-not (and (map? sent) (vector? (:questions sent)) (seq (:questions sent)))
    ["the file is a map with :questions, a vector of at least one question"]
    (vec (concat
          (when-let [p (unknown-keys sent (if first? first-keys addition-keys)
                                     (if first? "the file" "an addition"))]
            [p])
          (when first?
            (remove nil? [(when (str/blank? (str (:title sent))) "the first file needs a :title")
                          (when-not (text-or-nil? (:intro sent)) ":intro is HTML in a string")
                          (when-not (contains? #{nil true false} (:confidence sent)) ":confidence is true or false")
                          (when-not (or (nil? (:libs sent)) (and (sequential? (:libs sent)) (every? string? (:libs sent))))
                            ":libs is a vector of strings, such as [\"mermaid\"]")
                          (when-not (or (nil? (:repos sent)) (and (sequential? (:repos sent)) (every? string? (:repos sent))))
                            ":repos is a vector of hc-repo contents, such as [\"name=api; root=/src/api\"]")]))
          (when-not (or (nil? (:derive sent)) (map? (:derive sent))) [":derive is a map of named values"])
          (when (map? (:derive sent))
            (for [k (keys (:derive sent)) :let [p (derived-name-problem k)] :when p] (str "derived value " (pr-str k) ": " p)))
          (for [q (:questions sent), p (question-problems q)]
            (str "question " (pr-str (if (map? q) (:id q) q)) ": " p))))))

;; ---- the page ------------------------------------------------------------------------------

(defn- escape [s] (str/escape s {\& "&amp;" \< "&lt;" \> "&gt;" \" "&quot;"}))

(defn page-html [{:keys [title intro libs repos]}]
  (str "<!doctype html>
<html lang=\"en\">
<head>
<meta charset=\"utf-8\">
<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">
<title>" (escape title) "</title>
<link rel=\"stylesheet\" href=\"/_kit/decide.css\">
<script src=\"/_kit/boot.js\"></script>
<script type=\"module\" src=\"/_kit/decide.mjs\"></script>
"
       (when (seq libs) (str "<meta name=\"hc-libs\" content=\"" (escape (str/join " " libs)) "\">\n"))
       (apply str (for [r repos] (str "<meta name=\"hc-repo\" content=\"" (escape r) "\">\n")))
       "</head>
<body>
<div id=\"decide-offline\" style=\"position:sticky;top:0;z-index:1;background:#fef3c7;color:#78350f;border:1px solid #f59e0b;padding:.6rem .9rem;border-radius:6px;margin-bottom:1rem;font:14px system-ui\">
  <strong>html-channel server is not running</strong>: your answers stay in this browser and are sent once it's back.
  Start it with <code>html-channel serve</code> in the project; this notice then disappears on its own.
</div>
<h1>" (escape title) "</h1>
" (when intro (str intro "\n"))
       "<main data-interview></main>
<p><button data-decision=\"status\" data-choice=\"done\">Done</button></p>
</body>
</html>
"))

;; ---- writing -------------------------------------------------------------------------------

(defn- refuse! [problems]
  (throw (ex-info (str "the questions were refused, nothing changed:\n" (str/join "\n" (map #(str "- " %) problems)))
                  {:problems (vec problems)})))

(defn- check-problems
  "The checker's errors about `structure`, each naming its question."
  [structure]
  (let [{:keys [errors]} (checker/check structure)]
    (for [{:keys [rule site at message]} errors]
      (str (when (seq site) (str (name (first site)) " " (str/join " " (map pr-str (rest site))) ": "))
           message
           (when (seq at) (str " (at " (pr-str at) ")"))
           (when-not (= "schema" rule) (str " [rule " rule "]"))))))

(defn- growth-problem [{:keys [problem name question after]}]
  (case problem
    :name-in-use   (str "question " (pr-str name) ": the name is already in use on this page; sent questions can't be changed")
    :unknown-place (str "question " (pr-str question) ": :after " (pr-str after) " is no question on this page")))

(defn- numbered [questions from]
  (vec (map-indexed (fn [i q] (assoc q :number (+ from i 1))) questions)))

(def ^:private letters "ABCDEFGHIJKLMNOPQRSTUVWXYZ")

(defn option-mark
  "How an option is marked on the page, after its question's number: A to Z, then AA, AB …"
  [i]
  (if (< i 26)
    (str (nth letters i))
    (str (option-mark (dec (quot i 26))) (nth letters (mod i 26)))))

(defn- labels
  "{question-id {:number n :options {option-id \"2A\"}}}: what the reader sees, for the agent to name."
  [questions]
  (into {} (for [{:keys [id number options]} questions]
             [id (cond-> {:number number}
                   (seq options) (assoc :options (into {} (map-indexed (fn [i o] [(:id o) (str number (option-mark i))]) options))))])))

(defn- done? [root session page]
  (:done (store/effective root session page)))

(defn- start! [root session page sent]
  (when (fs/exists? (store/page-file root session page))
    (refuse! [(str "page " page " exists and isn't a questions page: give this one another name")]))
  (let [structure {:structure/version "1" :questions (numbered (:questions sent) 0)}
        structure (cond-> structure (seq (:derive sent)) (assoc :derive (:derive sent)))]
    (some-> (seq (concat (for [q (:questions sent) :when (contains? q :after)]
                           (str "question " (pr-str (:id q)) ": :after is for additions; write the first questions in order"))
                         (check-problems structure)))
            refuse!)
    ;; the questions first: a page without them can't open
    (lock/write-atomically! (questions/questions-file root session page)
                            (pr-str (cond-> {:questionnaire structure :additions []}
                                      (:confidence sent) (assoc :confidence true))))
    (lock/write-atomically! (store/page-file root session page) (page-html sent))
    (store/current-rev! root session page)
    {:version 1 :added (labels (:questions structure))}))

(defn- add! [root session page sent]
  (when (done? root session page)
    (refuse! ["the reader clicked Done on this page, so nobody would see new questions: start another page"]))
  (let [qs        (questions/read-questions root session page)
        before    (questions/structure qs)
        from      (count (:questions before))
        addition  (cond-> {:base (:structure/version before) :version (str (inc (questions/version qs)))
                           :questions (numbered (:questions sent) from)}
                    (seq (:derive sent)) (assoc :derive (:derive sent)))
        {grown :structure :as added} (questions/grow before addition)]
    (when-not grown (refuse! [(growth-problem added)]))
    (some-> (seq (check-problems grown)) refuse!)
    (lock/write-atomically! (questions/questions-file root session page) (pr-str (update qs :additions conj addition)))
    {:version (inc (questions/version qs)) :added (labels (:questions addition))}))

(defn send!
  "Starts `session`/`page` with the questions in `sent`, or adds them to it when it is a questions page.
  Returns {:version n :added {id {:number :options}}}. See the namespace doc for the contract."
  [root session page sent]
  (let [f (questions/questions-file root session page)]
    (fs/create-dirs (fs/parent f))
    (lock/with-file-lock (fs/path (fs/parent f) (str "." page ".questions.lock"))
      (fn []
        (let [first? (not (questions/questions-page? root session page))]
          (some-> (seq (shape-problems sent first?)) refuse!)
          ((if first? start! add!) root session page sent))))))

(defn read-sent
  "The questions in EDN text `text`. `what` names the text in the message when it isn't EDN."
  [text what]
  (try (edn/read-string text)
       (catch Exception e (throw (ex-info (str what " isn't EDN: " (ex-message e)) {})))))

(defn read-sent-file [path]
  (when-not (fs/regular-file? path)
    (throw (ex-info (str "no such file: " path) {})))
  (read-sent (slurp (fs/file path)) (str path)))
