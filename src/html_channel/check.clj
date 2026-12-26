(ns html-channel.check
  "Loads a page in headless Chrome, once light and once dark, and returns what
  the load reported: the errors /_kit/boot.js sent, tagged with this check's
  id, and a screenshot per color scheme.

  Pre: an html-channel server is serving `url`.
  Post: when boot.js never reported in during the check (the page lacks it,
  or its reports can't reach this root), :errors starts with a `no-reporter`
  entry; when an explorable's interaction probe started but didn't finish, with
  a `probe-cut-off` entry. So an empty :errors means the reporter ran and saw nothing.
  Without Chrome, returns the errors readers' own page loads reported instead."
  (:require [babashka.fs :as fs]
            [babashka.process :as p]
            [clojure.string :as str]
            [html-channel.store :as store]))

(def mac-apps
  ["/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
   "/Applications/Chromium.app/Contents/MacOS/Chromium"])

(def path-names ["google-chrome" "google-chrome-stable" "chromium" "chromium-browser"])

(defn find-chrome
  "$HTML_CHANNEL_CHROME, else a standard macOS app, else a Chrome on PATH; nil when none."
  ([] (find-chrome (System/getenv "HTML_CHANNEL_CHROME")))
  ([env]
   (or (not-empty env)
       (first (filter fs/executable? mac-apps))
       (some #(some-> (fs/which %) str) path-names))))

(def schemes
  "Chrome flags per color scheme. Both are explicit: headless Chrome otherwise
  follows the system's appearance."
  (array-map "light" ["--blink-settings=preferredColorScheme=1"]
             "dark" ["--force-dark-mode" "--blink-settings=preferredColorScheme=0"]))

(def settle-ms
  "Virtual time the page gets before the screenshot: the runtime, adapters and
  CDN libraries run within it."
  3000)

(def probe-ms-per-instrument
  "Extra virtual time per [data-instrument] on an explorable page: the probe
  drives each one's controls before the screenshot."
  1500)

(defn explorable-page?
  "`html` has a <meta> with name=\"hc-kind\" and content=\"explorable\", in either order."
  [html]
  (boolean (some #(and (re-find #"\bname\s*=\s*[\"']?hc-kind\b" %)
                       (re-find #"\bcontent\s*=\s*[\"']?explorable\b" %))
                 (re-seq #"(?i)<meta\b[^>]*>" html))))

(defn settle-for
  "Virtual time for the page `html`: settle-ms, plus time for the probe on an explorable."
  [html]
  (if (explorable-page? html)
    (+ settle-ms (* probe-ms-per-instrument (count (re-seq #"\bdata-instrument\s*=" html))))
    settle-ms))

(defn probe-cut-off-error [url]
  {:kind "probe-cut-off"
   :message (str "the interaction probe started on " url " but didn't finish within the check's time, "
                 "so instruments after the last one reported went unchecked. Fewer controls per instrument, "
                 "or a page that renders faster, lets it finish.")
   :source url})

(def timeout-ms 45000)

(defn- delete-profile!
  "Deletes Chrome's temporary profile. Chrome's helper processes can still be
  writing to it just after Chrome exits, so this retries for a few seconds,
  then leaves it in the temp dir and logs that, rather than failing a check
  whose screenshot already exists."
  [profile]
  (loop [tries 20]
    (when-let [e (try (fs/delete-tree profile) nil (catch java.io.IOException e e))]
      (if (pos? tries)
        (do (Thread/sleep 200) (recur (dec tries)))
        (binding [*out* *err*]
          (println "html-channel: couldn't delete Chrome profile" profile "-" (ex-message e)))))))

(defn kill-tree!
  "Stops `proc` and every process under it: SIGTERM, then SIGKILL for whatever
  is still alive after `grace-ms`. Chrome stuck in a page has been seen to
  outlive SIGTERM for many minutes. The tree is collected before SIGTERM, since
  a child whose parent dies leaves it."
  ([proc] (kill-tree! proc 2000))
  ([proc grace-ms]
   (let [h (.toHandle ^Process (:proc proc))
         tree (conj (vec (iterator-seq (.iterator (.descendants h)))) h)]
     (doseq [x tree] (.destroy x))
     (let [deadline (+ (System/currentTimeMillis) grace-ms)]
       (while (and (some #(.isAlive %) tree) (< (System/currentTimeMillis) deadline))
         (Thread/sleep 50)))
     (doseq [x tree :when (.isAlive x)] (.destroyForcibly x)))))

(defn- screenshot!
  "Runs Chrome once; throws when it writes no screenshot.
  The screenshot alone decides success: Chrome has been seen to stall in
  teardown and exit non-zero after writing it.
  Chrome's stderr goes to a file and its stdout nowhere: no thread of this
  process reads from Chrome, so nothing here waits on a Chrome that won't die."
  [chrome url png flags settle]
  (let [profile (str (fs/create-temp-dir {:prefix "html-channel-chrome-"}))
        err-file (fs/file (fs/create-temp-file {:prefix "html-channel-chrome-" :suffix ".err"}))]
    (fs/delete-if-exists png)
    (try
      (let [proc (p/process (concat [chrome "--headless" "--disable-gpu" "--hide-scrollbars"
                                     "--no-first-run" "--no-default-browser-check"
                                     ;; a sandboxed frame otherwise gets a process of its own, where
                                     ;; virtual time doesn't run and its scripts never finish. The
                                     ;; sandbox itself still applies
                                     "--disable-features=IsolateSandboxedIframes"
                                     (str "--user-data-dir=" profile)
                                     (str "--virtual-time-budget=" settle)
                                     "--window-size=900,1600" (str "--screenshot=" png)]
                                    flags [url])
                            {:in "" :out :discard :err :write :err-file err-file})
            r (deref proc timeout-ms ::timeout)]
        (when (= ::timeout r) (kill-tree! proc))
        (when-not (fs/exists? png)
          (throw (ex-info (str "Chrome wrote no screenshot of " url
                               (if (= ::timeout r)
                                 (str " within " (/ timeout-ms 1000) " s. The page never finished loading: "
                                      "it may loop forever, wait on a request that never completes (the check's "
                                      "virtual time stands still while one is pending), or open alert(), confirm() "
                                      "or prompt() where /_kit/boot.js doesn't answer them: in an iframe, or on a "
                                      "page without it")
                                 (str ": " (str/join "\n" (take-last 5 (str/split-lines (slurp err-file)))))))
                          {}))))
      (finally
        (delete-profile! profile)
        (fs/delete-if-exists err-file)))))

(defn- check-dir!
  "Creates <session>/.check/, ignored by git."
  [root session]
  (let [d (store/check-dir root session)]
    (fs/create-dirs d)
    (spit (fs/file d ".gitignore") "*\n")
    d))

(defn no-reporter-error [url]
  {:kind "no-reporter"
   :message (str "/_kit/boot.js didn't report in while " url " loaded, so errors there went unseen. "
                 "Put <script src=\"/_kit/boot.js\"></script> in <head> before any other script "
                 "(see the convention's required markup).")
   :source url})

(defn check-page
  "{:page :rev :chrome :errors :screenshots {scheme path}} for the page's current revision.
  `url` is the page's served URL. `probe-ms` is virtual time on top of
  `settle-for`, for a page whose script probes interactives in frames of its own."
  ([root session page url] (check-page root session page url (find-chrome)))
  ([root session page url chrome] (check-page root session page url chrome 0))
  ([root session page url chrome probe-ms]
   (let [f (store/page-file root session page)]
     (when-not (fs/regular-file? f)
       (throw (ex-info (str "no page at " f "; write it first") {})))
     (let [rev (store/current-rev! root session page)]
       (if-not chrome
         {:page page :rev rev :chrome false
          :errors (store/errors root session page rev)
          :hint (str "No Chrome found (set HTML_CHANNEL_CHROME). These errors come only from "
                     "readers' own page loads, and there are no screenshots.")}
         (let [id (subs (str (random-uuid)) 0 8)
               dir (check-dir! root session)
               settle (+ probe-ms (settle-for (slurp (fs/file f))))]
           (try
             (let [shots (into (array-map)
                               (for [[scheme flags] schemes
                                     :let [png (str (fs/absolutize (fs/path dir (str page "@" rev "-" scheme ".png"))))]]
                                 (do (screenshot! chrome (str url "?_check=" id) png flags settle)
                                     [scheme png])))]
               {:page page :rev rev :chrome true
                :errors (cond->> (store/errors root session page rev id)
                          (= "started" (store/probe-stage root session id)) (into [(probe-cut-off-error url)])
                          (not (store/check-ran? root session page id)) (into [(no-reporter-error url)]))
                :screenshots shots})
             (finally (store/discard-check! root session id)))))))))
