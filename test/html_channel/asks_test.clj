(ns html-channel.asks-test
  (:require [babashka.fs :as fs]
            [babashka.process :as p]
            [cheshire.core :as json]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing use-fixtures]]
            [html-channel.asks :as asks]
            [html-channel.cli]
            [html-channel.mcp :as mcp]
            [html-channel.store :as store]
            [html-channel.test-support :refer [temp-dir with-state-dir write-page!]]
            [html-channel.wait :as wait]))

(use-fixtures :each with-state-dir)

(def page-html
  "<section data-question=\"evict\"><h2>Eviction</h2>
   <p data-part=\"why\">LRU is simple.</p>
   <label><input type=\"radio\" name=\"evict\" data-decision=\"evict\" value=\"lru\"> LRU</label>
   <label><input type='radio' name='evict' value='lfu' data-decision='evict'> LFU</label>
 </section>
 <section data-question=\"cache\"><h2>Cache</h2>
   <button data-decision=\"cache\" data-choice=\"redis\">Redis</button>
 </section>
 <button data-decision=\"status\" data-choice=\"done\">Done</button>")

(defn- ask! [root id anchor & [text]]
  (store/append-entry! root "s1" {:page "p" :id "ask"
                                  :value {:ask id :anchor anchor :kind "ask" :text (or text "why?")
                                          :context {:question "Eviction"}}}))

(defn- fresh []
  (let [root (temp-dir)]
    (write-page! root "s1" "p" page-html)
    root))

(defn- refused [root patch]
  (try (asks/answer! root "s1" "p" patch) nil
       (catch clojure.lang.ExceptionInfo e (:problems (ex-data e)))))

(deftest an-ask-is-a-request-not-an-answer
  (let [root (fresh)]
    (ask! root "ask-1" "evict=lru")
    (let [{:keys [decisions asks]} (store/effective root "s1" "p")]
      (is (not (contains? decisions "ask")))
      (is (= [["ask-1" "evict=lru" "ask" "why?" 1]] (map (juxt :ask :anchor :kind :text :rev) asks)))
      (is (= {:question "Eviction"} (:context (first asks)))))
    (testing "an ask recorded twice counts once"
      (ask! root "ask-1" "evict=lru" "again")
      (is (= ["why?"] (map :text (:asks (store/effective root "s1" "p"))))))
    (testing "a malformed ask is refused at the boundary"
      (doseq [v [nil "x" {:ask "nope" :anchor "a" :kind "ask" :text "t"}
                 {:ask "ask-2" :anchor "=x" :kind "ask" :text "t"}
                 {:ask "ask-2" :anchor "a" :kind "other" :text "t"}
                 {:ask "ask-2" :anchor "a" :kind "ask" :text " "}]]
        (is (thrown? clojure.lang.ExceptionInfo
                     (store/append-entry! root "s1" {:page "p" :id "ask" :value v}))
            (pr-str v)))
      (is (store/append-entry! root "s1" {:page "p" :id "ask" :value {:ask "ask-3" :anchor "cache" :kind "more" :text ""}})
          "a More detail ask needs no text"))))

(deftest a-patch-applies-whole-and-bumps-the-version
  (let [root (fresh)]
    (ask! root "ask-1" "evict=lru")
    (ask! root "ask-2" "cache")
    (let [r (asks/answer! root "s1" "p" [{:op "answer" :ask "ask-1" :anchor "evict=lru" :body "<p>Because.</p>"}
                                         {:op "resolve" :ask "ask-1" :by ["evict=lru"]}])]
      (is (= {:version 1 :applied 2 :resolved ["ask-1"]} (dissoc r :asks)))
      (is (= ["ask-2"] (map :ask (:asks r)))))
    (let [r (asks/answer! root "s1" "p" [{:op "resolve" :ask "ask-2" :by [] :note "out of scope"}])]
      (is (= 2 (:version r)))
      (is (empty? (:asks r))))
    (let [{:keys [version ops resolved]} (store/read-answers root "s1" "p")]
      (is (= 2 version))
      (is (= [["answer" 1 1]] (map (juxt :op :version :rev) ops)) "each op carries its patch's version and the page rev")
      (is (= {:by ["evict=lru"] :version 1 :rev 1 :anchor "evict=lru" :kind "ask" :text "why?"} (dissoc (:ask-1 resolved) :at)))
      (is (= "out of scope" (:note (:ask-2 resolved)))))
    (is (empty? (:asks (store/effective root "s1" "p"))))))

(deftest asks-stay-open-across-revisions
  (let [root (fresh)]
    (ask! root "ask-1" "cache")
    (write-page! root "s1" "p" (str page-html "<p>v2</p>"))
    (is (= 2 (store/current-rev! root "s1" "p")))
    (is (= [["ask-1" 1]] (map (juxt :ask :rev) (:asks (store/effective root "s1" "p")))))))

(deftest a-refused-patch-changes-nothing-and-names-each-problem
  (let [root (fresh)
        file #(fs/path root "s1" "p.asks.json")]
    (ask! root "ask-1" "evict=lru")
    (asks/answer! root "s1" "p" [{:op "resolve" :ask "ask-1" :by ["evict"]}])
    (ask! root "ask-2" "cache")
    (let [before (slurp (fs/file (file)))
          ps (refused root [{:op "answer" :anchor "evict=lru" :body "<p>ok</p>"}
                            {:op "answer" :anchor "evict=arc" :body "<p>x</p>"}
                            {:op "answer" :ask "ask-2" :anchor "cache" :body "<p>x</p>"}
                            {:op "resolve" :ask "ask-1" :by ["evict"]}
                            {:op "nope"}
                            {:op "revise" :question "evict" :part "why" :body "<input data-decision=\"x\">"}
                            {:op "answer" :anchor "ghost" :body "<p>x</p>"}
                            {:op "resolve" :ask "ask-9" :by ["cache"]}])]
      (is (= 7 (count ps)) (str/join "\n" ps))
      (is (every? identity (map #(str/starts-with? %1 (str "op " %2 " ")) ps [2 3 4 5 6 7 8])) (str/join "\n" ps))
      (is (re-find #"no button or radio option arc" (nth ps 0)))
      (is (re-find #"ask-2 is open" (nth ps 1)))
      (is (re-find #"already resolved" (nth ps 2)))
      (is (re-find #"no data-question=\"ghost\"" (nth ps 5)))
      (is (re-find #"not an ask of this page" (nth ps 6)))
      (is (= before (slurp (fs/file (file)))) "the file is byte-identical"))
    (testing "the whole patch is refused, its good ops too"
      (is (= 1 (:version (store/read-answers root "s1" "p")))))
    (testing "a patch that isn't a list"
      (is (= ["a patch is a non-empty JSON list of operations"] (refused root [])))
      (is (= ["a patch is a non-empty JSON list of operations"] (refused root {:op "answer"}))))
    (testing "a missing page is the caller's bug"
      (is (thrown-with-msg? clojure.lang.ExceptionInfo #"no page at"
                            (asks/answer! root "s1" "nope" [{:op "answer"}]))))))

(deftest options-and-revisions
  (let [root (fresh)]
    (testing "addOption: one control of the question, with a new value"
      (is (= [] (or (refused root [{:op "addOption" :question "evict"
                                    :body "<label><input type=\"radio\" data-decision=\"evict\" value=\"arc\"> ARC</label>"}])
                    [])))
      (is (re-find #"already has an option arc"
                   (first (refused root [{:op "addOption" :question "evict"
                                          :body "<label><input type=\"radio\" data-decision=\"evict\" value=\"arc\"></label>"}]))))
      (is (re-find #"exactly one data-decision control"
                   (first (refused root [{:op "addOption" :question "cache" :body "<p>none</p>"}]))))
      (is (re-find #"answers \"evict\", not cache"
                   (first (refused root [{:op "addOption" :question "cache"
                                          :body "<button data-decision=\"evict\" data-choice=\"x\">X</button>"}]))))
      (testing "an added option is an anchor from then on"
        (is (= 2 (:version (asks/answer! root "s1" "p" [{:op "answer" :anchor "evict=arc" :body "<p>ARC adapts.</p>"}]))))))
    (testing "revise: a part of the question, never controls, option optional"
      (is (= 3 (:version (asks/answer! root "s1" "p" [{:op "revise" :question "evict" :part "why" :option "lru"
                                                       :body "<p>LRU is simple and good enough.</p>"}]))))
      (is (re-find #"appears 0 times" (first (refused root [{:op "revise" :question "evict" :part "nope" :body "<p>x</p>"}]))))
      (is (re-find #"has no option \"zzz\"" (first (refused root [{:op "revise" :question "evict" :part "why" :option "zzz" :body "<p>x</p>"}])))))))

(deftest concurrent-answers-from-two-processes-both-land
  (let [root (fresh)
        patch-file (str (fs/path root "patch.json"))]
    (spit patch-file (json/generate-string [{:op "answer" :anchor "cache" :body "<p>other</p>"}]))
    (let [other (p/process ["bb" "-cp" "src:resources" "-e"
                            (str "(require '[html-channel.asks :as a])"
                                 "(dotimes [_ 10] (a/answer! " (pr-str root) " \"s1\" \"p\" (a/read-patch " (pr-str patch-file) ")))")]
                           {:out :string :err :inherit})]
      (dotimes [_ 10] (asks/answer! root "s1" "p" [{:op "answer" :anchor "evict" :body "<p>here</p>"}]))
      (is (zero? (:exit @other))))
    (let [{:keys [version ops]} (store/read-answers root "s1" "p")]
      (is (= 20 version))
      (is (= (range 1 21) (map :version ops)) "versions are consecutive, one per patch"))))

(def ^:private fast {:poll-ms 20})

(deftest wait-reports-open-asks-after-the-others
  (testing "asks open before the wait end it at once"
    (let [root (fresh)]
      (ask! root "ask-1" "cache")
      (let [r (wait/await-reader root "s1" "p" fast)]
        (is (= "asks" (:status r)))
        (is (= ["ask-1"] (map :ask (:asks r)))))))
  (testing "an ask given during the wait ends it"
    (let [root (fresh)
          fut (future (wait/await-reader root "s1" "p" fast))]
      (Thread/sleep 100)
      (is (not (realized? fut)))
      (ask! root "ask-1" "cache")
      (is (= "asks" (:status (deref fut 3000 nil))))))
  (testing "once resolved, the next wait waits"
    (let [root (fresh)]
      (ask! root "ask-1" "cache")
      (asks/answer! root "s1" "p" [{:op "resolve" :ask "ask-1" :by ["cache"]}])
      (is (= "waiting" (:status (wait/await-reader root "s1" "p" (assoc fast :max-wait-s 0)))))))
  (testing "done and deeper come before asks"
    (let [root (fresh)]
      (ask! root "ask-1" "cache")
      (store/append-entry! root "s1" {:page "p" :id "status" :value "done"})
      (is (= "done" (:status (wait/await-reader root "s1" "p" fast)))))
    (let [root (fresh)
          fut (future (wait/await-reader root "s1" "p" fast))]
      (Thread/sleep 100)
      (ask! root "ask-1" "cache")
      (store/append-entry! root "s1" {:page "p" :id "deeper" :value "x"})
      (is (#{"asks" "deeper"} (:status (deref fut 3000 nil))) "whichever the wait sees first"))
    (let [root (fresh)]
      (ask! root "ask-1" "cache")
      (store/append-entry! root "s1" {:page "p" :id "deeper" :value "x"})
      (let [fut (future (wait/await-reader root "s1" "p" fast))]
        (is (= "asks" (:status (deref fut 3000 nil))) "a Deeper from before the wait doesn't count; the ask does"))))
  (testing "superseded comes before asks"
    (let [root (fresh)
          fut (future (wait/await-reader root "s1" "p" (assoc fast :max-wait-s 2)))]
      (Thread/sleep 100)
      (write-page! root "s1" "p" "<p>v2</p>")
      (store/current-rev! root "s1" "p")
      (ask! root "ask-1" "cache")
      (is (= "superseded" (:status (deref fut 3000 nil)))))))

(deftest mcp-answers-asks-and-ask-human-returns-on-them
  (let [root (str (fs/path (temp-dir) "proj" "ai" "html-channel"))
        _ (write-page! root "s1" "p" page-html)
        ctx {:root root :port 8788 :max-wait-s 2}]
    (ask! root "ask-1" "evict")
    (let [r (mcp/ask-human ctx {:session "s1" :page "p"} (fn [& _]))]
      (is (= "asks" (:status r)))
      (is (= ["ask-1"] (map :ask (:asks r))))
      (is (re-find #"answer_asks" (:hint r))))
    (let [r (mcp/answer-asks ctx {:session "s1" :page "p"
                                  :patch [{:op "answer" :ask "ask-1" :anchor "evict" :body "<p>x</p>"}
                                          {:op "resolve" :ask "ask-1" :by ["evict"]}]})]
      (is (= [1 []] [(:version r) (:asks r)])))
    (is (= "waiting" (:status (mcp/ask-human (assoc ctx :max-wait-s 0) {:session "s1" :page "p"} (fn [& _])))))
    (is (some #(= "answer_asks" (:name %)) mcp/tools))))

(deftest options-added-in-place-belong-to-their-revision
  (let [root (fresh)
        arc "<label><input type=\"radio\" data-decision=\"evict\" value=\"arc\"> ARC</label>"]
    (asks/answer! root "s1" "p" [{:op "addOption" :question "evict" :body arc}])
    (is (= 2 (:version (asks/answer! root "s1" "p" [{:op "answer" :anchor "evict=arc" :body "<p>x</p>"}])))
        "at the revision it was added in, the option is an anchor")
    (write-page! root "s1" "p" (str page-html "<p>rewritten without arc</p>"))
    (store/current-rev! root "s1" "p")
    (is (re-find #"no button or radio option arc"
                 (first (refused root [{:op "answer" :anchor "evict=arc" :body "<p>x</p>"}])))
        "after a rewrite the page no longer has it, and neither does the check")
    (is (= 3 (:version (asks/answer! root "s1" "p" [{:op "addOption" :question "evict" :body arc}])))
        "so it can be added again")))

(deftest a-broken-answers-file-reads-as-empty-for-readers-only
  (let [root (fresh)]
    (ask! root "ask-1" "cache")
    (spit (fs/file (store/asks-file root "s1" "p")) "{not json")
    (let [st (store/page-state root "s1" "p")]
      (is (= ["ask-1"] (map :ask (:asks st))) "decisions still work; the ask reads as open")
      (is (= [["ask" "answers-file"]] (map (juxt :kind :source) (:errors st))) "the bad file is reported, once"))
    (store/page-state root "s1" "p")
    (is (= 1 (count (store/errors root "s1" "p" 1))))
    (is (= "asks" (:status (wait/await-reader root "s1" "p" {:poll-ms 20 :max-wait-s 0})))
        "a wait doesn't throw, and still reports the open ask")
    (is (thrown-with-msg? clojure.lang.ExceptionInfo #"isn't JSON"
                          (asks/answer! root "s1" "p" [{:op "resolve" :ask "ask-1" :by ["cache"]}]))
        "answer refuses to write over it")))

(deftest setup-and-session-new-give-the-version
  (let [root (str (fs/path (temp-dir) "proj" "ai" "html-channel"))]
    (is (= mcp/version (:version (mcp/channel-setup {:root root :port 8788} {}))))
    (is (= mcp/version (:version (json/parse-string (with-out-str (#'html-channel.cli/session-new {:root root :port 8788})) true))))))
