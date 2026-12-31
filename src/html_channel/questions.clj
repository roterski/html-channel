(ns html-channel.questions
  "Questions pages (QUESTIONS.md): questions that depend on each other, written as data.
  `html-channel questions` starts such a page, and adds questions to it while the reader answers.

  The page file is an ordinary page whose body the kit fills (runtime/decide/interview.cljs).
  Its questions live next to it, in <session>/<page>.questions.edn, written only by html-channel.send-questions:
    :questionnaire  what the page started with, a path-dependent structure at version \"1\"
    :additions      [addition …] in the order they were made, each as path-dependent.growth takes it,
                    from version n to n+1
    :confidence     whether the page asks how sure the reader is of each answer
  Each question carries its :number, the order it was sent in, which never changes,
  so option labels (2A) stay the same however the questions are placed.
  Adding questions never touches the page file, so it makes no revision:
  a running wait goes on, and answers keep counting.

  This namespace reads them. Every command loads it, so it stays small, and path-dependent
  loads only when a questions page is read: other pages and commands work, and start as fast, without it."
  (:require [babashka.fs :as fs]
            [clojure.edn :as edn]
            [clojure.walk :as walk]
            [html-channel.store :as store]))

(defn grow
  "path-dependent.growth/add, loaded on first use."
  [structure addition]
  ((requiring-resolve 'path-dependent.growth/add) structure addition))

(defn questions-file [root session page]
  (store/page-file root session page) ; checks the names
  (fs/path (store/session-dir root session) (str page ".questions.edn")))

(defn questions-page? [root session page]
  (fs/regular-file? (questions-file root session page)))

(defn read-questions
  "What the page's questions file holds (see the namespace doc). Pre: it is a questions page."
  [root session page]
  (edn/read-string (slurp (fs/file (questions-file root session page)))))

(defn version [{:keys [additions]}] (inc (count additions)))

(defn structure
  "The questionnaire with every addition in place."
  [{:keys [questionnaire additions]}]
  (reduce (fn [s addition] (:structure (grow s addition))) questionnaire additions))

(defn all-questions
  "Every question on the page, by :number."
  [root session page]
  (let [{:keys [questionnaire additions]} (read-questions root session page)]
    (into (vec (:questions questionnaire)) (mapcat :questions) additions)))

(defn waking-ids
  "The answer ids that wake the agent's wait: the questions marked :wakes, and every question's note."
  [root session page]
  (into #{} (mapcat (fn [{:keys [id wakes]}] (cond-> [(str (name id) "-note")] wakes (conj (name id)))))
        (all-questions root session page)))

(defn- for-browser
  "`x` as JSON the kit reads back into the lib's data (decide.interview/from-json):
  a keyword as its name, a set as {\"$set\": […]}, a ratio as a double."
  [x]
  (walk/postwalk (fn [x]
                   (cond (keyword? x) (subs (str x) 1)
                         (set? x)     {"$set" (vec x)}
                         (ratio? x)   (double x)
                         :else        x))
                 x))

(defn browser-questions
  "What the kit fetches: {:version :confidence :structure :additions}."
  [root session page]
  (let [{:keys [additions confidence] :as qs} (read-questions root session page)]
    {:version (version qs)
     :confidence (boolean confidence)
     :structure (for-browser (structure qs))
     :additions (for-browser additions)}))
