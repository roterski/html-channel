(ns html-channel.attendance
  "Whether an agent attends to a questions page, for the page to show: its `html-channel wait` says so in
  <session>/.<page>.attendance = {state at}, at being the server's clock in ms.
    listening  a wait is running; it repeats this every `beat-ms`
    working    a wait gave the agent something to act on, and it hasn't started the next one
  A listening that wasn't repeated for `silent-ms` means the wait was stopped: nobody listens."
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [html-channel.lock :as lock]
            [html-channel.store :as store]))

(def beat-ms 2000)
(def silent-ms 7000)

(defn- attendance-file [root session page]
  (store/page-file root session page) ; checks the names
  (fs/path (store/session-dir root session) (str "." page ".attendance")))

(defn record! [root session page state]
  (lock/write-atomically! (attendance-file root session page)
                          (json/generate-string {:state state :at (System/currentTimeMillis)})))

(defn attendance
  "{:state \"listening\"|\"working\"|\"away\" :for_ms n}: for_ms is how long the agent has been working."
  [root session page]
  (let [f (attendance-file root session page)
        {:keys [state at]} (when (fs/exists? f)
                             (try (json/parse-string (slurp (fs/file f)) true) (catch Exception _ nil)))
        age (when (integer? at) (max 0 (- (System/currentTimeMillis) at)))]
    (cond
      (nil? age)                                       {:state "away"}
      (= "working" state)                              {:state "working" :for_ms age}
      (and (= "listening" state) (<= age silent-ms))   {:state "listening"}
      :else                                            {:state "away"})))
