(ns html-channel.lock
  "Writing a file that several processes write: one writer at a time, and readers never see half of it."
  (:require [babashka.fs :as fs])
  (:import [java.nio.file FileAlreadyExistsException]))

(def ^:private in-process-lock (Object.))

(def lock-stale-ms
  "A lock file older than this was left by a writer that died: no write takes this long."
  30000)

(defn with-file-lock
  "Runs `f` holding `lock-path`, a lock file other processes honour: creating a
  file fails when it exists, so one writer at a time holds it."
  [lock-path f]
  (locking in-process-lock
    (loop []
      (if (try (fs/create-file lock-path) true (catch FileAlreadyExistsException _ false))
        (try (f) (finally (fs/delete-if-exists lock-path)))
        (do (when (some-> (try (fs/last-modified-time lock-path) (catch Exception _ nil))
                          fs/file-time->millis
                          (< (- (System/currentTimeMillis) lock-stale-ms)))
              (fs/delete-if-exists lock-path))
            (Thread/sleep 10)
            (recur))))))

(defn write-atomically! [path text]
  (let [tmp (fs/create-temp-file {:dir (fs/parent path) :prefix ".writing-"})]
    (try
      (spit (fs/file tmp) text)
      (fs/move tmp path {:replace-existing true :atomic-move true})
      (finally (fs/delete-if-exists tmp)))))
