(ns html-channel.questions-test
  "Questions pages (QUESTIONS.md): the command, its refusals, what wakes the wait, and what the agent reads."
  (:require [babashka.fs :as fs]
            [clojure.edn :as edn]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [html-channel.asks :as asks]
            [html-channel.attendance :as attendance]
            [html-channel.compose :as compose]
            [html-channel.export :as export]
            [html-channel.mcp :as mcp]
            [html-channel.questions :as questions]
            [html-channel.send-questions :as send-questions]
            [html-channel.store :as store]
            [html-channel.test-support :refer [temp-dir with-state-dir write-page!]]
            [html-channel.wait :as wait]))

(def ^:private yes-no [{:id :yes :label "Yes"} {:id :no :label "No"}])

(def ^:private first-file
  {:title "Cache & co"
   :intro "<p>Two choices.</p>"
   :derive {:shared? [:is :store :redis]}
   :questions [{:id :store :type :single-choice :text "Where?" :wakes true :evidence "<p>e</p>"
                :options [{:id :redis :label "Redis" :recommended true :detail "<p>d</p>"} {:id :inproc :label "In-process"}]}
               {:id :ttl :type :range :min 1 :max 60 :when [:value :shared?] :text "How long does {{store}} keep it?"}]})

(defn- asked [id & {:as more}]
  (merge {:id id :type :single-choice :text "Sure?" :options yes-no} more))

(defn- send! [root sent] (send-questions/send! root "s1" "p" sent))

(defn- refusal
  "What `sent` is refused with; checks that the page's files stay as they were."
  [root sent]
  (let [files #(into {} (for [f (fs/glob root "**" {:hidden true}) :when (fs/regular-file? f)] [(str f) (slurp (fs/file f))]))
        before (files)
        problems (try (send! root sent) nil (catch clojure.lang.ExceptionInfo e (:problems (ex-data e))))]
    (is (= before (files)) "a refusal changes nothing")
    (str/join "\n" problems)))

(defn- started []
  (doto (temp-dir) (send! first-file)))

(defn- answer! [root id value & {:as context}]
  (store/append-entry! root "s1" (merge {:page "p" :id id :value value} context)))

(deftest the-first-call-writes-an-ordinary-page-and-its-questions
  (let [root (temp-dir)
        sent (send! root first-file)
        html (slurp (fs/file (store/page-file root "s1" "p")))]
    (is (= {:version 1 :added {:store {:number 1 :options {:redis "1A" :inproc "1B"}} :ttl {:number 2}}} sent))
    (is (= ["p.html" "p.questions.edn" "p@1.html"]
           (sort (remove #(str/starts-with? % ".") (map fs/file-name (fs/list-dir (fs/path root "s1")))))))
    (is (str/includes? html "<h1>Cache &amp; co</h1>"))
    (is (str/includes? html "<p>Two choices.</p>"))
    (is (not (compose/morph-safe? html)) "the kit fills the page, so a morph would empty it")))

(deftest an-addition-makes-no-revision-and-keeps-numbers
  (let [root (started)
        sent (send! root {:derive {:short? [:cmp :< [:answer :ttl] 5]}
                          :questions [(asked :why :after :store) (asked :really :when [:value :short?])]})]
    (is (= {:version 2 :added {:why {:number 3 :options {:yes "3A" :no "3B"}} :really {:number 4 :options {:yes "4A" :no "4B"}}}} sent))
    (is (= [:store :why :ttl :really] (map :id (:questions (questions/structure (questions/read-questions root "s1" "p"))))))
    (is (= 1 (store/current-rev! root "s1" "p")))
    (is (= 3 (:version (send! root {:questions [(asked :last)]}))))))

(deftest each-refusal-names-the-problem-and-its-question
  (let [root (started)]
    (testing "a name in use, sent before or twice in one file"
      (is (re-find #"question :ttl: the name is already in use" (refusal root {:questions [(asked :ttl)]})))
      (is (re-find #"question :new: the name is already in use" (refusal root {:questions [(asked :new) (asked :new)]}))))
    (testing "an unknown place"
      (is (re-find #"question :new: :after :nobody" (refusal root {:questions [(asked :new :after :nobody)]}))))
    (testing "a wrong condition"
      (is (re-find #"question :new :when: .*:memcached" (refusal root {:questions [(asked :new :when [:is :store :memcached])]})))
      (is (re-find #":new.*:later" (refusal root {:questions [(asked :new :when [:is :later :yes]) (asked :later)]}))))
    (testing "missing options, and options without a label"
      (is (re-find #":new \{:options" (refusal root {:questions [(dissoc (asked :new) :options)]})))
      (is (re-find #":new.*:label" (refusal root {:questions [(asked :new :options [{:id :yes}])]}))))
    (testing "a typo in a key"
      (is (re-find #"question :new: .*:evidance" (refusal root {:questions [(asked :new :evidance "<p>")]})))
      (is (re-find #"option :yes.*:lable" (refusal root {:questions [(asked :new :options [{:id :yes :label "y" :lable "x"}])]}))))
    (testing "ids the kit or the browser can't take"
      (doseq [id [:status :moot :x-note :x-confidence :constructor :a/b :Big "text" nil]]
        (is (re-find (re-pattern (str "\\Qquestion " (pr-str id) "\\E: ")) (refusal root {:questions [(asked id)]})))))
    (testing "a kind of question an ordinary page has"
      (is (re-find #"ordinary page" (refusal root {:questions [(asked :new :type :ranking)]}))))
    (testing "not a questions file"
      (doseq [sent [nil [] {} {:questions []} {:questions [5]} {:questions (list (asked :new))}]]
        (is (seq (refusal root sent)))))
    (testing "all of the problems at once"
      (is (= 2 (count (str/split-lines (refusal root {:questions [(asked :status) (asked :moot)]}))))))))

(deftest what-only-the-first-file-says
  (is (re-find #":title" (refusal (temp-dir) (dissoc first-file :title))))
  (is (re-find #"write the first questions in order" (refusal (temp-dir) (assoc-in first-file [:questions 1 :after] :store))))
  (is (re-find #"an addition has unknown keys :title" (refusal (started) {:title "x" :questions [(asked :new)]})))
  (testing "an ordinary page isn't overwritten"
    (let [root (temp-dir)]
      (write-page! root "s1" "p" "<p>mine</p>")
      (is (re-find #"isn't a questions page" (refusal root first-file))))))

(deftest nothing-is-added-after-done
  (let [root (started)]
    (answer! root "status" "done")
    (is (re-find #"clicked Done" (refusal root {:questions [(asked :new)]})))))

(deftest additions-sent-at-once-both-land
  (let [root (started)
        sent (doall (for [i (range 6)] (future (send! root {:questions [(asked (keyword (str "q" i)))]}))))]
    (is (= #{2 3 4 5 6 7} (set (map (comp :version deref) sent))))
    (is (= 8 (count (questions/all-questions root "s1" "p"))))
    (is (= (range 1 9) (map :number (questions/all-questions root "s1" "p"))))))

(deftest text-that-isnt-edn-is-refused
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"isn't EDN" (send-questions/read-sent "{:questions [" "edn")))
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"no such file" (send-questions/read-sent-file "/nope.edn"))))

(deftest what-the-browser-gets
  (let [root (started)]
    (send! root {:questions [(asked :new :when [:in :store #{:redis}])]})
    (let [{:keys [version confidence structure additions]} (questions/browser-questions root "s1" "p")]
      (is (= [2 false 1] [version confidence (count additions)]))
      (is (= "2" (get structure "structure/version")))
      (is (= ["in" "store" {"$set" ["redis"]}] (get-in structure ["questions" 2 "when"]))))))

;; ---- what wakes the agent ----------------------------------------------------------------------

(defn- wait-for [root seconds] (wait/await-reader root "s1" "p" {:poll-ms 20 :max-wait-s seconds}))

(deftest marked-answers-and-notes-wake-the-wait
  (let [root (started)
        wording {:text "Where?" :options []}]
    (testing "an unmarked answer, or how sure the reader is, doesn't"
      (answer! root "ttl" 5)
      (answer! root "store-confidence" "high")
      (is (= "waiting" (:status (wait-for root 3)))))
    (testing "a marked one does, with the wording it was given to"
      (answer! root "store" "redis" :wording wording :place 1)
      (let [r (wait-for root 5)]
        (is (= ["answer" ["store"]] ((juxt :status :changed) r)))
        (is (= {:value "redis" :wording wording :place 1} (select-keys (get-in r [:decisions "store"]) [:value :wording :place])))))
    (testing "so does a note, and a skip of a marked question"
      (answer! root "ttl-note" "it depends")
      (is (= ["ttl-note"] (:changed (wait-for root 5))))
      (answer! root "store" nil :skipped true :wording wording)
      (is (= ["store"] (:changed (wait-for root 5)))))
    (testing "an answer given while the agent worked, additions included, wakes its next wait (spec 4.3)"
      (answer! root "store" "inproc")
      (send! root {:questions [(asked :new :wakes true)]})
      (answer! root "new" "yes")
      (is (= ["store" "new"] (:changed (wait-for root 5)))))
    (testing "a question added while it waits is listened to as well"
      (let [waiting (future (wait-for root 8))]
        (Thread/sleep 300)
        (send! root {:questions [(asked :newer :wakes true)]})
        (answer! root "newer" "yes")
        (is (= ["answer" ["newer"]] ((juxt :status :changed) @waiting)))))))

(deftest the-page-knows-whether-the-agent-attends
  (let [root (started)
        state #(:state (attendance/attendance root "s1" "p"))]
    (is (= "away" (state)) "before the first wait")
    (let [waiting (future (wait-for root 8))]
      (Thread/sleep 400)
      (is (= "listening" (state)))
      (answer! root "store" "redis")
      @waiting
      (is (= "working" (state)))
      (is (<= 0 (:for_ms (attendance/attendance root "s1" "p")) 2000)))
    (testing "a wait that was stopped is noticed"
      (with-redefs [attendance/silent-ms 50]
        (wait-for root 0)
        (Thread/sleep 100)
        (is (= "away" (state)))))
    (testing "an ordinary page keeps no such file"
      (write-page! root "s1" "plain" "<p>x</p>")
      (wait/await-reader root "s1" "plain" {:max-wait-s 0})
      (is (empty? (fs/glob (fs/path root "s1") ".plain.*" {:hidden true}))))))

;; ---- the other commands ---------------------------------------------------------------------------

(deftest asks-on-a-questions-page-can-be-answered
  (let [root (started)
        ask (fn [id anchor] (answer! root "ask" {:ask id :anchor anchor :kind "more" :text ""}))
        answer (fn [id anchor] (asks/answer! root "s1" "p" [{:op "answer" :anchor anchor :body "<p>a</p>" :ask id}
                                                            {:op "resolve" :ask id :by [anchor]}]))]
    (ask "ask-1" "store")
    (is (= ["ask-1"] (:resolved (answer "ask-1" "store"))))
    (ask "ask-2" "store=redis")
    (is (= ["ask-2"] (:resolved (answer "ask-2" "store=redis"))))
    (ask "ask-3" "store")
    (is (thrown-with-msg? clojure.lang.ExceptionInfo #"no data-question" (answer "ask-3" "nobody")))
    (is (thrown-with-msg? clojure.lang.ExceptionInfo #"has no button or radio option" (answer "ask-3" "store=memcached")))))

(deftest a-questions-page-has-no-offline-copy
  (is (thrown-with-msg? clojure.lang.ExceptionInfo #"questions page.*no offline copy"
                        (export/export! (started) "s1" "p" nil))))

(deftest agents-send-questions-over-mcp
  (with-state-dir
    #(let [root (temp-dir) ctx {:root root :port 8788}
           send (fn [sent] (mcp/send-questions ctx {:session "s1" :page "p" :edn (pr-str sent)}))]
       (is (re-find #"/s1/p\.html$" (:url (send first-file))))
       (is (= 2 (:version (send {:questions [(asked :new)]}))))
       (is (thrown-with-msg? clojure.lang.ExceptionInfo #"already in use" (send {:questions [(asked :new)]}))))))

;; ---- the guide ----------------------------------------------------------------------------------------

(deftest every-snippet-in-the-guide-is-accepted
  ;; a page starts at each file with a :title; the additions after it go to that page
  (let [snippets (map (comp edn/read-string second) (re-seq #"(?s)```clojure\n(.*?)```" (slurp "QUESTIONS.md")))
        {files true fragments false} (group-by #(contains? % :questions) snippets)]
    (is (<= 2 (count files)))
    (is (:title (first files)))
    (reduce (fn [root sent]
              (let [root (if (:title sent) (temp-dir) root)]
                (is (pos? (:version (send! root sent))))
                root))
            nil files)
    (testing "a single question"
      (doseq [q fragments]
        (is (= 1 (:version (send! (temp-dir) {:title "x" :questions [q]}))))))))
