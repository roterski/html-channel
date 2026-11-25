(ns html-channel.check-test
  (:require [babashka.process :as p]
            [clojure.test :refer [deftest is]]
            [html-channel.check :as check]))

(deftest kill-tree-stops-processes-that-ignore-sigterm
  ;; a Chrome stuck in a page outlived SIGTERM, and a check waited on it for minutes
  (let [proc (p/process ["sh" "-c" "trap '' TERM; sleep 60 & wait"] {:out :discard :err :discard})
        _ (Thread/sleep 300)
        h (.toHandle ^Process (:proc proc))
        tree (conj (vec (iterator-seq (.iterator (.descendants h)))) h)
        t0 (System/currentTimeMillis)]
    (is (= 2 (count tree)) "sh and its sleep")
    (check/kill-tree! proc 200)
    (Thread/sleep 300)
    (is (not-any? #(.isAlive %) tree))
    (is (< (- (System/currentTimeMillis) t0) 5000))))

(deftest explorable-page-in-any-attribute-order
  (is (check/explorable-page? "<meta name=\"hc-kind\" content=\"explorable\">"))
  (is (check/explorable-page? "<meta content=\"explorable\" name=\"hc-kind\">"))
  (is (check/explorable-page? "<META name='hc-kind'\n content='explorable' />"))
  (is (not (check/explorable-page? "<meta name=\"hc-kind\"><meta content=\"explorable\">")))
  (is (not (check/explorable-page? "<meta name=\"hc-libs\" content=\"katex\">"))))

(deftest settle-time-grows-with-instruments
  (is (= check/settle-ms (check/settle-for "<p data-instrument=\"a\">")))
  (is (= (+ check/settle-ms (* 2 check/probe-ms-per-instrument))
         (check/settle-for "<meta content=\"explorable\" name=\"hc-kind\"><div data-instrument=\"a\"></div><div data-instrument=\"b\"></div>"))))
