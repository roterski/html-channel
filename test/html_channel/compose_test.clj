(ns html-channel.compose-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [html-channel.compose :as compose]))

(def page
  (str "<head><script src=\"/_kit/boot.js\"></script></head><body>"
       "<label><input type=radio name=e data-decision=\"evict\" value=\"lfu\"> LFU</label>"
       "<button data-decision=\"size\" data-choice=\"x large\">XL</button>"
       "<button id=\"mine\" data-decision=\"size\" data-choice=\"s\">S</button>"
       "<textarea data-decision=\"evict-note\"><input data-decision=\"inside\"></textarea>"
       "<input data-decision=\"ttl\"><input data-decision=\"ttl\">"
       "<div id=\"q\"></div><input type=\"checkbox\" data-decision=\"q\">"
       "<script>var s = \"<button data-decision=\\\"js\\\">\";</script>"
       "<button data-clear=\"evict\">Clear</button></body>"))

(deftest stamp-ids
  (let [out (compose/stamp-ids page)]
    (testing "choices get ID--VALUE, whitespace in VALUE as _; fields get ID"
      (is (str/includes? out "<input id=\"evict--lfu\" type=radio"))
      (is (str/includes? out "<button id=\"size--x_large\""))
      (is (str/includes? out "<textarea id=\"evict-note\"")))
    (testing "an author's id is kept"
      (is (str/includes? out "<button id=\"mine\" data-decision=\"size\"")))
    (testing "no id twice, and none the page already uses"
      (is (= 1 (count (re-seq #"id=\"ttl\"" out))))
      (is (= 1 (count (re-seq #"id=\"q\"" out)))))
    (testing "text inside textarea and script is not markup"
      (is (str/includes? out "<input data-decision=\"inside\">"))
      (is (str/includes? out "<button data-decision=\\\"js\\\">")))
    (testing "non-controls are left alone"
      (is (str/includes? out "<button data-clear=\"evict\">")))
    (testing "only ids are added, and a second pass adds none"
      (is (= page (str/replace out #" id=\"(evict--lfu|size--x_large|evict-note|ttl)\"" "")))
      (is (= out (compose/stamp-ids out))))))

(deftest morph-safe
  (is (compose/morph-safe? (str/replace page #"<script>.*?</script>" "")) "kit scripts only")
  (is (not (compose/morph-safe? page)) "its inline script is the page's own")
  (is (not (compose/morph-safe? "<script>draw()</script>")) "an inline page script")
  (is (not (compose/morph-safe? "<script src=\"https://cdn.example/d3.js\"></script>")) "a library the page loads")
  (is (not (compose/morph-safe? "<script type=\"module\">x()</script>")))
  (is (compose/morph-safe? "<script type=\"application/json\" id=\"hc-moot\">{}</script>") "a data block")
  (is (not (compose/morph-safe? "<figure data-statechart>")))
  (is (not (compose/morph-safe? "<input data-scrub=\"x\">")))
  (is (not (compose/morph-safe? "<meta name=\"hc-kind\" content=\"explorable\">")))
  (is (compose/morph-safe? "<a data-settings=\"1\">") "only data-set itself counts"))

(deftest stamp-revision
  (testing "first in <head>, else after <html> or the doctype, else first"
    (is (= "<!doctype html><html><head lang=\"en\"><meta name=\"hc-rev\" content=\"3\"><title>t</title></head>"
           (compose/stamp-revision "<!doctype html><html><head lang=\"en\"><title>t</title></head>" 3)))
    (is (= "<html><meta name=\"hc-rev\" content=\"3\"><body>" (compose/stamp-revision "<html><body>" 3)))
    (is (= "<!DOCTYPE html><meta name=\"hc-rev\" content=\"3\"><p>x</p>" (compose/stamp-revision "<!DOCTYPE html><p>x</p>" 3)))
    (is (= "<meta name=\"hc-rev\" content=\"3\"><p>x</p>" (compose/stamp-revision "<p>x</p>" 3))))
  (testing "served-page: ids and the revision"
    (is (= "<meta name=\"hc-rev\" content=\"2\"><input id=\"a\" data-decision=\"a\">"
           (compose/served-page "<input data-decision=\"a\">" 2)))))

(def several
  (str "<section data-question=\"s\"><input type=\"checkbox\" data-decision=\"s\" value=\"a\">"
       "<INPUT data-decision=s TYPE=checkbox value='b c'><input type=checkbox data-decision=s></section>"
       "<input type=\"checkbox\" data-decision=\"lone\" value=\"yes\">"
       "<section data-question=\"r\"><ul data-rate=\"r\" data-scale=\"x y\"><li data-item=\"i1\">1<ul><li>in</li></ul></li><li data-item=i2>2</ul></section>"
       "<p data-item=\"outside\"></p><script>\"<ul data-rate='js'><li data-item='k'>\"</script>"))

(deftest several-answers
  (testing "checkboxes sharing an id are a multi-choice; a lone one isn't, whatever its value"
    (is (= {"s" ["a" "b c"]} (compose/multi-choice-values several))))
  (testing "each box of a multi-choice gets an id of its own; a lone box keeps its question's"
    (let [out (compose/stamp-ids several)]
      (is (str/includes? out "id=\"s--a\""))
      (is (str/includes? out "id=\"s--b_c\""))
      (is (str/includes? out "id=\"s\""))
      (is (str/includes? out "id=\"lone\""))))
  (testing "a rating's items, and the question that holds their answers"
    (is (= #{"r.i1" "r.i2"} (compose/rating-items several)))
    (is (= "r" (compose/question-of (compose/questions several) "r.i1")))
    (is (= "r" (compose/question-of (compose/questions several) "r.i1-note")))
    (is (nil? (compose/question-of (compose/questions several) "lone")))))
