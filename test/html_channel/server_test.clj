(ns html-channel.server-test
  (:require [babashka.fs :as fs]
            [babashka.http-client :as hc]
            [babashka.process :as p]
            [cheshire.core :as json]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing use-fixtures]]
            [html-channel.registry :as registry]
            [html-channel.server :as server]
            [html-channel.store :as store]
            [html-channel.test-support :refer [temp-dir with-state-dir write-page!]]
            [html-channel.version :as version]))

(use-fixtures :each with-state-dir)

(defn- req
  ([method uri] (req method uri nil nil))
  ([method uri query body]
   (let [r (server/handler {:request-method method :uri uri :query-string query
                            :body (some-> body java.io.StringReader.)})]
     (cond-> r (instance? java.io.File (:body r)) (update :body slurp)))))

(defn- body-json [r] (json/parse-string (:body r) true))

(defn- setup []
  (let [root (str (fs/path (temp-dir) "proj" "ai" "html-channel"))
        mount (registry/register! root)]
    (write-page! root "s1" "p" "<p>v1</p>")
    {:root root :base (str "/" mount "/s1/")}))

(deftest other-websites-are-refused
  (let [{:keys [root base]} (setup)
        call (fn [method uri headers body]
               (server/handler {:request-method method :uri uri :headers headers
                                :body (some-> body java.io.StringReader.)}))
        answer "{\"page\":\"p\",\"id\":\"a\",\"value\":\"x\"}"]
    (testing "no response tells a browser that other sites may read it"
      (doseq [uri ["/_health" "/" (str base "p.html") (str base "_decisions") "/_kit/no-such-file.js"]]
        (is (not-any? #(str/starts-with? % "Access-Control") (keys (:headers (req :get uri "page=p" nil)))) uri)))
    (testing "but the kit's files, which hold no data, load in a sandboxed frame"
      (is (= "*" (get-in (req :get "/_kit/frame.mjs") [:headers "Access-Control-Allow-Origin"]))))
    (testing "pages stay frameable: editor browsers show them in an iframe"
      (let [headers (:headers (req :get (str base "p.html")))]
        (is (nil? (headers "X-Frame-Options")))
        (is (nil? (headers "Content-Security-Policy")))))
    (testing "a DNS-rebinding Host is refused, for reads too"
      (is (= 403 (:status (call :get "/" {"host" "evil.example:8787"} nil))))
      (is (= 403 (:status (call :get (str base "_decisions") {"host" "evil.example"} nil)))))
    (testing "a POST from another site is refused and writes nothing"
      (doseq [origin ["https://evil.example" "null" "http://127.0.0.1.evil.example:8787"]]
        (is (= 403 (:status (call :post (str base "_decisions") {"host" "127.0.0.1:8787" "origin" origin} answer)))
            origin))
      (is (empty? (store/entries root "s1"))))
    (testing "this machine's pages and local programs are served"
      (doseq [origin ["http://127.0.0.1:8787" "http://localhost:8787"]]
        (is (= 200 (:status (call :post (str base "_decisions") {"host" "127.0.0.1:8787" "origin" origin} answer)))))
      (is (= 200 (:status (call :post (str base "_decisions") {"host" "localhost:8787"} answer))))
      (is (= 200 (:status (call :get "/_health" {} nil)))))))

(deftest a-remote-base-host-counts-as-this-machine
  (let [{:keys [root base]} (setup)
        call (fn [method uri headers body]
               (:status (server/handler {:request-method method :uri uri :headers headers
                                         :body (some-> body java.io.StringReader.)})))
        answer "{\"page\":\"p\",\"id\":\"a\",\"value\":\"x\"}"]
    (testing "unset: only 127.0.0.1 and localhost, as before"
      (is (nil? (server/remote-base)))
      (is (= 403 (call :get "/_health" {"host" "devbox:8788"} nil)))
      (is (= 403 (call :post (str base "_decisions") {"host" "127.0.0.1:8788" "origin" "http://devbox:8788"} answer)))
      (is (= 403 (call :post (str base "_decisions") {"host" "127.0.0.1:8787" "origin" "https://127.0.0.1:8787"} answer))))
    (with-redefs [server/remote-base (constantly "http://devbox:8788")]
      (testing "its host is served, any port"
        (is (= 200 (call :get "/_health" {"host" "devbox:8788"} nil)))
        (is (= 200 (call :get "/_health" {"host" "devbox"} nil))))
      (testing "a POST from a page on it is accepted, http or https"
        (doseq [origin ["http://devbox:8788" "https://devbox"]]
          (is (= 200 (call :post (str base "_decisions") {"host" "devbox:8788" "origin" origin} answer)) origin)))
      (testing "every other name is still refused"
        (doseq [host ["devbox.evil.example" "evil.example" "evil.devbox:8788"]]
          (is (= 403 (call :get "/_health" {"host" host} nil)) host))
        (doseq [origin ["http://evil.example" "http://devbox.evil.example:8788" "null"]]
          (is (= 403 (call :post (str base "_decisions") {"host" "devbox:8788" "origin" origin} answer)) origin)))
      (testing "local pages work as before"
        (is (= 200 (call :post (str base "_decisions") {"host" "127.0.0.1:8788" "origin" "http://127.0.0.1:8788"} answer)))))
    (is (= 3 (count (store/entries root "s1"))))))

(deftest remote-base-from-trims
  (doseq [[raw want] [["http://devbox:8788" "http://devbox:8788"]
                      ["http://devbox:8788/" "http://devbox:8788"]
                      ["  http://devbox:8788//  " "http://devbox:8788"]
                      ["  " nil]
                      [nil nil]]]
    (is (= want (server/remote-base-from raw)) (pr-str raw))))

(deftest routes
  (let [{:keys [root base]} (setup)]
    (is (= true (:ok (body-json (req :get "/_health")))))
    (let [r (req :get "/_kit/decide.mjs")]
      (is (= 200 (:status r)))
      (is (= "text/javascript" (get-in r [:headers "Content-Type"]))))
    (is (= 200 (:status (req :get "/_kit/decide/core.mjs"))))
    (is (= 200 (:status (req :get "/_kit/boot.js"))))
    (is (= 200 (:status (req :get "/_kit/viz/mermaid.mjs"))))
    (is (re-find #"/s1/p\.html" (:body (req :get "/"))))
    (testing "POST _errors stores a page error at the current rev"
      (is (= 200 (:status (req :post (str base "_errors") nil
                               "{\"page\":\"p\",\"kind\":\"js\",\"message\":\"boom\"}"))))
      (is (= 400 (:status (req :post (str base "_errors") nil
                               "{\"page\":\"p\",\"kind\":\"nope\",\"message\":\"boom\"}"))))
      (is (= [["js" "boom"]] (map (juxt :kind :message) (store/errors root "s1" "p" 1)))))
    (testing "POST _check records that boot.js ran during a check"
      (is (= 200 (:status (req :post (str base "_check") nil "{\"page\":\"p\",\"check\":\"c1\"}"))))
      (is (= 400 (:status (req :post (str base "_check") nil "{\"page\":\"p\"}"))))
      (is (store/check-ran? root "s1" "p" "c1")))
    (testing "the page GET checks the rev, so it snapshots"
      (let [r (req :get (str base "p.html"))]
        (is (= 200 (:status r)))
        (is (= "<meta name=\"hc-rev\" content=\"1\"><p>v1</p>" (:body r)))
        (is (fs/exists? (fs/path root "s1" "p@1.html")))))
    (is (= {:rev 1 :asks 0} (body-json (req :get (str base "_rev") "page=p" nil))))
    (is (= 200 (:status (req :post (str base "_decisions") nil "{\"page\":\"p\",\"id\":\"a\",\"value\":\"x\"}"))))
    (testing "an ask that isn't one is refused"
      (is (= 400 (:status (req :post (str base "_decisions") nil "{\"page\":\"p\",\"id\":\"ask\",\"value\":\"x\"}")))))
    (is (= {:rev 1 :done false :deeper [] :asks [] :decisions {:a {:value "x" :rev 1}}}
           (update-in (body-json (req :get (str base "_decisions") "page=p" nil)) [:decisions :a] dissoc :at)))
    (is (= 404 (:status (req :get "/nope-000000/s1/p.html"))))
    (is (= 404 (:status (req :get (str base "missing.html")))))
    (is (= 400 (:status (req :get (str base "_rev") "page=Bad" nil))))))

(deftest page-without-extension-redirects
  (let [{:keys [root base]} (setup)]
    (testing "an existing page redirects to its .html URL, without snapshotting"
      (let [r (req :get (str base "p"))]
        (is (= 302 (:status r)))
        (is (= (str base "p.html") (get-in r [:headers "Location"])))
        (is (= "no-store" (get-in r [:headers "Cache-Control"])))
        (is (not (fs/exists? (fs/path root "s1" "p@1.html"))))))
    (testing "the query string is kept"
      (is (= (str base "p.html?_check=c1")
             (get-in (req :get (str base "p") "_check=c1" nil) [:headers "Location"]))))
    (testing "the followed redirect snapshots as before"
      (is (= 200 (:status (req :get (str base "p.html")))))
      (is (fs/exists? (fs/path root "s1" "p@1.html"))))
    (testing "a missing page is still a 404"
      (is (= 404 (:status (req :get (str base "missing"))))))
    (testing "snapshots and routes don't match a page name"
      (is (= 404 (:status (req :get (str base "p@1")))))
      (is (= 200 (:status (req :get (str base "_rev") "page=p" nil)))))
    (testing "a file with exactly that name is served instead"
      (spit (fs/file root "s1" "p") "plain")
      (let [r (req :get (str base "p"))]
        (is (= 200 (:status r)))
        (is (= "plain" (:body r)))))))

(deftest post-rules
  (let [{:keys [root base]} (setup)
        post #(req :post (str base "_decisions") nil (json/generate-string %))]
    (testing "session from the path"
      (is (= 200 (:status (post {:page "p" :id "a" :value 1 :session "evil"}))))
      (is (= "s1" (:session (json/parse-string (last (fs/read-all-lines (fs/path root "s1" "decisions.jsonl"))) true)))))
    (testing "missing rev means current"
      (is (= 1 (:rev (body-json (post {:page "p" :id "a" :value 2}))))))
    (testing "future rev is a 400"
      (is (= 400 (:status (post {:page "p" :id "a" :value 3 :rev 5})))))))

(deftest traversal-is-404
  (let [{:keys [base]} (setup)]
    (doseq [uri ["/_kit/../html_channel/server.clj" "/_kit/%2e%2e/html_channel/server.clj"
                 (str base "../../../bb.edn") (str base "%2e%2e/%2e%2e/%2e%2e/bb.edn")]]
      (is (= 404 (:status (req :get uri))) uri))))

(defn- http-kit-stop [s] (org.httpkit.server/server-stop! s))

(deftest mount-registered-after-start-is-served
  (let [port 18731
        stop (server/try-bind port)]
    (try
      (let [{:keys [base]} (setup)]
        (is (= 200 (:status (hc/get (str "http://127.0.0.1:" port base "p.html") {:throw false}))))
        (testing "a page URL without .html follows the redirect to the page"
          (let [r (hc/get (str "http://127.0.0.1:" port base "p") {:throw false})]
            (is (= 200 (:status r)))
            (is (= "<meta name=\"hc-rev\" content=\"1\"><p>v1</p>" (:body r))))))
      (testing "a second bind on the same port fails, so only one owner"
        (is (nil? (server/try-bind port))))
      (finally (http-kit-stop stop)))))

(defn- open-descriptor-count
  "Descriptors this process holds: /proc on Linux, lsof elsewhere."
  []
  (if (fs/exists? "/proc/self/fd")
    (count (fs/list-dir "/proc/self/fd"))
    (->> (p/shell {:out :string} "lsof" "-p" (str (.pid (java.lang.ProcessHandle/current))))
         :out str/split-lines count)))

(deftest failed-binds-hold-no-descriptors
  (let [port 18733
        owner (server/try-bind port)]
    (try
      (server/try-bind port)
      (let [before (open-descriptor-count)]
        (dotimes [_ 200] (server/try-bind port))
        (is (<= (- (open-descriptor-count) before) 5)
            "standby retries the bind every second, so any per-attempt leak exhausts descriptors"))
      (finally (http-kit-stop owner)))))

(deftest bb-version-gate
  (is (= [false false true true true]
         (map server/bb-version-ok? ["1.12.217" "1.13.219" "1.13.220" "1.13.220-SNAPSHOT" "2.0.0"])))
  (testing "missing or unparseable counts as old"
    (is (= [false false false] (map server/bb-version-ok? [nil "" "1.13"])))))

(deftest health-is-fast-with-1000-roots
  (let [d (temp-dir)]
    (dotimes [i 1000] (registry/register! (str (fs/path d (str "p" i) "ai" "html-channel"))))
    (let [port 18732
          s (server/try-bind port)]
      (try
        (dotimes [_ 20] (hc/get (str "http://127.0.0.1:" port "/_health")))
        (let [ms (sort (for [_ (range 101)]
                         (let [t (System/nanoTime)]
                           (hc/get (str "http://127.0.0.1:" port "/_health"))
                           (/ (- (System/nanoTime) t) 1e6))))]
          (is (< (nth ms 50) 5.0) (str "p50 " (nth ms 50) " ms")))
        (finally (http-kit-stop s))))))

(deftest health-reports-the-serving-version
  (is (= version/current (:version (body-json (req :get "/_health"))))))
