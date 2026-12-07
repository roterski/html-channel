(ns html-channel.version-test
  (:require [cheshire.core :as json]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [html-channel.version :as version]
            [org.httpkit.server :as http]))

(defn- free-port []
  (with-open [s (java.net.ServerSocket. 0)] (.getLocalPort s)))

(defn- with-owner
  "Runs (f port) while a server on port answers /_health with `health`."
  [health f]
  (let [port (free-port)
        stop (http/run-server (fn [_] {:status 200 :headers {"Content-Type" "application/json"}
                                       :body (json/generate-string health)})
                              {:ip "127.0.0.1" :port port})]
    (try (f port) (finally (stop)))))

(deftest older?
  (is (version/older? "0.10.0" "1.0.0"))
  (is (version/older? "1.0.0" "1.0.1"))
  (is (not (version/older? "1.0.0" "1.0.0")))
  (is (not (version/older? "1.10.0" "1.9.0")) "compared as numbers, not text"))

(deftest serving-report
  (testing "no server: nothing to report"
    (is (= {} (version/serving-report (free-port)))))
  (testing "the same version serves: no warning"
    (with-owner {:ok true :owner_pid 42 :version version/current}
      #(is (= {:served_version version/current} (version/serving-report %)))))
  (testing "a 0.9 server reports no version: older, with what to do"
    (with-owner {:ok true :owner_pid 42}
      (fn [port]
        (let [r (version/serving-report port)]
          (is (contains? r :served_version))
          (is (nil? (:served_version r)))
          (is (str/includes? (:warning r) "0.9 or older"))
          (is (str/includes? (:warning r) "kill 42"))))))
  (testing "an older version serves"
    (with-owner {:ok true :owner_pid 7 :version "0.10.0"}
      #(is (str/includes? (:warning (version/serving-report %)) "html-channel 0.10.0 (pid 7)"))))
  (testing "a newer version serves: no warning"
    (with-owner {:ok true :owner_pid 7 :version "9.0.0"}
      #(is (= {:served_version "9.0.0"} (version/serving-report %))))))
