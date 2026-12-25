(ns html-channel.version
  "This html-channel's version, and the version of the process serving pages.

  Whichever process binds the port serves every page (html-channel.server), so
  after an upgrade an older process can go on serving its kit while newer ones
  stand by. channel_setup and `session new` report the serving version next to
  their own, and warn when it is older, so the agent can tell the user."
  (:require [babashka.http-client :as hc]
            [cheshire.core :as json]))

(def current "1.1.0")

(defn parse
  "[major minor patch] of version string `s`; nil when it has no three numbers."
  [s]
  (when-let [[_ a b c] (and (string? s) (re-find #"^(\d+)\.(\d+)\.(\d+)" s))]
    (mapv parse-long [a b c])))

(defn older?
  "True when version `a` is below version `b`. Pre: both parse."
  [a b]
  (neg? (compare (parse a) (parse b))))

(defn- health
  "The serving process's /_health on `port`, or nil when none answers."
  [port]
  (try (let [r (hc/get (str "http://127.0.0.1:" port "/_health") {:timeout 1000 :throw false :as :string})]
         (when (= 200 (:status r))
           (let [h (json/parse-string (:body r) true)]
             {:owner-pid (:owner_pid h) :version (:version h)})))
       (catch Exception _ nil)))

(defn serving-report
  "{:served_version v} for the process serving pages on `port`, plus :warning
  when it is older than this one; {} when none answers. A process that reports
  no version (before 1.0.0) reads as older, with served_version nil.
  Post: :warning is present exactly when the server is older or versionless."
  [port]
  (if-let [{:keys [owner-pid version]} (health port)]
    (let [old? (or (nil? (parse version)) (older? version current))]
      (cond-> {:served_version version}
        old? (assoc :warning
                    (str "pages on port " port " are served by html-channel "
                         (or version "0.9 or older") " (pid " owner-pid "), not " current
                         ": readers get its kit, without this version's features. Stop that process"
                         " (kill " owner-pid ") and this one takes the port within a second."))))
    {}))
