(ns html-channel.events-test
  (:require [babashka.fs :as fs]
            [babashka.http-client :as hc]
            [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing use-fixtures]]
            [html-channel.events :as events]
            [html-channel.registry :as registry]
            [html-channel.server :as server]
            [html-channel.store :as store]
            [html-channel.test-support :refer [temp-dir with-state-dir write-page!]]
            [org.httpkit.server :as http]))

(use-fixtures :each with-state-dir)

(defn- free-port []
  (with-open [s (java.net.ServerSocket. 0)] (.getLocalPort s)))

(defn- open-stream
  "Opens `url` as an event stream; returns {:events (promise-queue) :close fn}.
  Events arrive on a LinkedBlockingQueue as parsed data maps."
  [url headers]
  (let [q (java.util.concurrent.LinkedBlockingQueue.)
        ;; a client of its own, on HTTP/1.1 as a browser's EventSource: the shared
        ;; default client asks for an HTTP/2 upgrade and pools connections, and a
        ;; stream closed mid-read can hold up the next request on it
        resp (hc/get url {:as :stream :headers headers :throw false
                          :client (hc/client {:version :http1.1})})
        rdr (io/reader (:body resp))
        reader (future
                 (try
                   (loop [data nil]
                     (when-let [line (.readLine rdr)]
                       (cond
                         (str/starts-with? line "data: ") (recur (subs line 6))
                         (and (= "" line) data) (do (.put q (json/parse-string data true)) (recur nil))
                         :else (recur data))))
                   (catch Exception _ nil)))]
    {:status (:status resp) :queue q :close #(do (.close rdr) (future-cancel reader))}))

(defn- next-event [{:keys [queue]} ms]
  (.poll queue ms java.util.concurrent.TimeUnit/MILLISECONDS))

(defn- with-server [f]
  (let [port (free-port)
        stop (http/run-server #'server/handler {:ip "127.0.0.1" :port port})]
    (events/start-watching!)
    (try (f port) (finally (stop) (reset! events/streams {})))))

(def kit-page "<head><script src=\"/_kit/boot.js\"></script></head><body><input data-decision=\"a\"><p>v1</p></body>")

(deftest pushes-new-revisions
  (with-server
    (fn [port]
      (let [root (str (fs/path (temp-dir) "proj" "ai" "html-channel"))
            mount (registry/register! root)
            base (str "http://127.0.0.1:" port "/" mount "/s1/")]
        (write-page! root "s1" "p" kit-page)
        (is (= 1 (store/current-rev! root "s1" "p")))
        (let [s (open-stream (str base "_events?page=p&rev=1") {})]
          (try
            (is (= 200 (:status s)))
            (testing "a tab at the current revision gets nothing"
              (is (nil? (next-event s 600))))
            (testing "a rewrite reaches the open tab within a second, as a morph with stamped ids"
              (write-page! root "s1" "p" (str/replace kit-page "v1" "v2"))
              (let [t0 (System/currentTimeMillis)
                    ev (next-event s 2000)]
                (is (= 2 (:rev ev)))
                (is (< (- (System/currentTimeMillis) t0) 1000))
                (is (= "morph" (:mode ev)))
                (is (str/includes? (:html ev) "<input id=\"a\" data-decision=\"a\">"))
                (is (str/includes? (:html ev) "v2"))))
            (testing "a file written in two parts 100 ms apart is sent once, whole"
              (let [f (store/page-file root "s1" "p")]
                (spit (fs/file f) "<body><p>half")
                (Thread/sleep 100)
                (spit (fs/file f) (str/replace kit-page "v1" "v3"))
                (let [ev (next-event s 2000)]
                  (is (= 3 (:rev ev)))
                  (is (str/includes? (:html ev) "v3")))
                (is (nil? (next-event s 800)) "no second event")))
            (testing "a page that runs script of its own is sent as a reload"
              (write-page! root "s1" "p" (str/replace kit-page "<p>v1</p>" "<script>draw()</script>"))
              (is (= "reload" (:mode (next-event s 2000)))))
            (finally ((:close s)))))
        (testing "a tab opening behind the current revision is brought up to it at once"
          (let [s (open-stream (str base "_events?page=p&rev=1") {})]
            (try (is (= 4 (:rev (next-event s 1000))))
                 (finally ((:close s))))))
        (testing "Last-Event-ID stands in for an older rev parameter on a reconnect"
          (let [s (open-stream (str base "_events?page=p&rev=1") {"Last-Event-ID" "4"})]
            (try (is (nil? (next-event s 600)))
                 (finally ((:close s))))))
        (testing "a bad page name is refused"
          (is (= 400 (:status (hc/get (str base "_events?page=Bad!") {:throw false})))))))))

(deftest pages-are-served-with-ids
  (let [root (str (fs/path (temp-dir) "proj" "ai" "html-channel"))
        mount (registry/register! root)]
    (write-page! root "s1" "p" kit-page)
    (let [r (server/handler {:request-method :get :uri (str "/" mount "/s1/p.html")})]
      (is (str/includes? (:body r) "<input id=\"a\" data-decision=\"a\">"))
      (is (= kit-page (slurp (fs/file (store/page-file root "s1" "p")))) "the file on disk is untouched"))))
