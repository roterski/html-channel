(ns html-channel.events
  "Server-sent events: an open tab learns of its page's new revisions as they
  happen, without reloading or polling for them.

    GET /<mount>/<session>/_events?page=P&rev=R
      R is the revision the tab shows; on a reconnect the browser's Last-Event-ID
      header, when higher, stands in for it.
      Each event is
        id: <rev>
        event: page
        data: {\"rev\": n, \"mode\": \"morph\"|\"reload\", \"html\": \"…\"}
      sent whenever the page has a revision newer than the tab's. html is the
      page as served (html-channel.compose/served-page); mode is reload unless both
      the tab's revision and the new one are compose/morph-safe?.

  Watching: the process that owns the port polls, every `poll-ms`, the page file
  of every page with an open stream. A change counts once two polls in a row see
  the same size and modification time, so a file caught mid-write is never sent;
  the change is snapshotted with store/current-rev! and pushed to the page's tabs.

  Invariants: a tab is never sent a revision at or below the one it shows; every
  stream of a page gets each newer revision until it closes."
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [html-channel.compose :as compose]
            [html-channel.store :as store]
            [org.httpkit.server :as http]))

(def poll-ms 250)

(def ping-ms
  "How often an idle stream gets a comment line, so a closed tab's stream is
  noticed (its send fails) and dropped."
  20000)

;; channel -> {:page-key [root session page] :rev n}: every open stream and the
;; revision its tab shows
(def streams (atom {}))

;; [root session page] -> {:last stat :acted stat}: the page file's [size mtime]
;; at the last poll, and the one last pushed (or seen when watching began)
(def watched (atom {}))

(defn- log [& xs] (binding [*out* *err*] (apply println "html-channel:" xs)))

(defn- file-stat
  "[size mtime-ms] of the page file, or nil when it doesn't exist."
  [[root session page]]
  (let [f (store/page-file root session page)]
    (when (fs/regular-file? f)
      [(fs/size f) (fs/file-time->millis (fs/last-modified-time f))])))

(defn- snapshot-html [[root session page] n]
  (let [f (store/snapshot-file root session page n)]
    (when (fs/regular-file? f) (slurp (fs/file f)))))

(defn page-event
  "The event that brings a tab showing revision `from` to revision `rev`, as
  {:rev :mode :html}. Pre: snapshot `rev` exists."
  [page-key from rev]
  (let [html (snapshot-html page-key rev)
        old (when (pos? from) (snapshot-html page-key from))]
    {:rev rev
     :mode (if (and old (compose/morph-safe? old) (compose/morph-safe? html)) "morph" "reload")
     :html (compose/served-page html rev)}))

(defn- send-event!
  "Sends `ev` on `ch` and records the tab's new revision. False when the stream is closed."
  [ch {:keys [rev] :as ev}]
  (let [sent (http/send! ch (str "id: " rev "\nevent: page\ndata: " (json/generate-string ev) "\n\n") false)]
    (if sent
      (swap! streams update ch #(some-> % (assoc :rev rev)))
      (swap! streams dissoc ch))
    sent))

(defn push!
  "Sends the page's current revision to each of its streams whose tab shows an older one."
  [[root session page :as page-key]]
  (let [rev (store/current-rev! root session page)]
    (doseq [[ch {k :page-key from :rev}] @streams
            :when (and (= k page-key) (< from rev))]
      (send-event! ch (page-event page-key from rev)))))

(defn poll-once!
  "One watcher pass: pushes each watched page whose file changed and then held
  still for a poll."
  []
  (let [keys (into #{} (map :page-key) (vals @streams))]
    (swap! watched select-keys keys)
    (doseq [k keys]
      (let [stat (file-stat k)
            {:keys [last acted]} (get @watched k)]
        (when (and stat (= stat last) (not= stat acted))
          (push! k)
          (swap! watched assoc-in [k :acted] stat))
        (swap! watched assoc-in [k :last] stat)))))

(defn- ping-all! []
  (doseq [ch (keys @streams)]
    (when-not (http/send! ch ": ping\n\n" false)
      (swap! streams dissoc ch))))

(defonce ^:private watching (atom false))

(defn start-watching!
  "Starts the watcher in this process, once: called by the process that binds the port."
  []
  (when (compare-and-set! watching false true)
    (future
      (loop [since-ping 0]
        (try (poll-once!)
             (when (>= since-ping ping-ms) (ping-all!))
             (catch Exception e (log "watcher:" (ex-message e))))
        (Thread/sleep poll-ms)
        (recur (if (>= since-ping ping-ms) 0 (+ since-ping poll-ms)))))))

(defn stream
  "The ring response that opens a stream of `page`'s revisions for a tab showing
  revision `rev` (the larger of the rev query parameter and Last-Event-ID).
  Pre: `req` came through http-kit, so it carries an async channel."
  [req root session page rev]
  (let [page-key [root session page]]
    (http/as-channel req
                     {:on-open (fn [ch]
                                 (http/send! ch {:status 200
                                                 :headers {"Content-Type" "text/event-stream"
                                                           "Cache-Control" "no-store"}
                                                 :body ": open\n\n"}
                                             false)
                                 (swap! streams assoc ch {:page-key page-key :rev rev})
                                 (swap! watched update page-key #(or % (let [s (file-stat page-key)] {:last s :acted s})))
                                 (push! page-key))
                      :on-close (fn [ch _] (swap! streams dissoc ch))})))
