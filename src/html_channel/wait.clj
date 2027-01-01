(ns html-channel.wait
  "`html-channel wait`: wait for the reader without holding an MCP call open.
  An agent runs it as a background command; its exit is what wakes the agent,
  so the chat stays free while the page is open."
  (:require [babashka.fs :as fs]
            [html-channel.attendance :as attendance]
            [html-channel.compose :as compose]
            [html-channel.questions :as questions]
            [html-channel.store :as store]))

(def default-poll-ms 500)

(def live-quiet-ms
  "How long changes to a live region's answers must have stopped before the wait
  exits with them: a reader trying options wakes the agent once, not per click."
  2000)

(defn await-reader
  "Blocks until the reader acts on `page` at revision R, the revision current
  when the call starts.
  Pre: the page file exists; otherwise throws (caller bug).
  Post: `store/page-state` plus :status, one of
    \"done\"        Done at R, given before or during the call
    \"deeper\"      Deeper requested at R during the call; :deeper holds only those targets
    \"superseded\"  the page has a revision after R, so answers to R no longer count
    \"asks\"        the reader has asks the answers file hasn't resolved, given before
                  or during the call, at any revision; :asks holds them. Answer them
                  with `html-channel answer`, which resolves them, then wait again
    \"answer\"      answers that a data-live region of R lists changed at R, and then
                  none changed for `live-quiet-ms`; :changed lists their ids. Each
                  change is reported by one answer exit only (store/live-changes,
                  the page's live cursor), including changes made before the call.
                  On a questions page the listed ids are questions/waking-ids, read
                  anew on every pass, as questions are added while it waits
    \"waiting\"     `max-wait-s` passed; only when it is given
  Precedence: superseded, done, deeper, asks, answer, waiting.
  With no `max-wait-s` it waits until one of the others happens.
  On a questions page it also says on the page that the agent listens, and, once it
  exits with something to act on, that the agent works (html-channel.attendance)."
  [root session page {:keys [max-wait-s poll-ms] :or {poll-ms default-poll-ms}}]
  (let [f (store/page-file root session page)]
    (when-not (fs/regular-file? f)
      (throw (ex-info (str "no page at " f "; write it first") {})))
    (let [rev (store/current-rev! root session page)
          from (count (store/entries root session))
          questions? (questions/questions-page? root session page)
          live-ids (compose/live-ids (slurp (fs/file (store/snapshot-file root session page rev))))
          leave (fn [{:keys [status] :as result}]
                  (when (and questions? (#{"deeper" "asks" "answer"} status))
                    (attendance/record! root session page "working"))
                  result)
          live-from (store/live-cursor root session page rev)
          deadline (some->> max-wait-s (* 1000) (+ (System/currentTimeMillis)))]
      ;; seen: how many live changes the last pass saw; since: when that count last grew
      (loop [seen 0 since (System/currentTimeMillis) beat 0]
        ;; read the page state first: the Deeper read below then covers every entry it saw
        (let [listed (if questions? (into live-ids (questions/waking-ids root session page)) live-ids)
              st (store/page-state root session page)
              {:keys [targets]} (store/deeper-requests root session page rev from)
              live (when (seq listed) (store/live-changes root session page rev listed live-from))
              now (System/currentTimeMillis)
              since (if (> (or (:count live) 0) seen) now since)
              beat? (and questions? (not (:done st)) (>= (- now beat) attendance/beat-ms))]
          (when beat? (attendance/record! root session page "listening"))
          (cond
            (> (:rev st) rev) (assoc st :status "superseded")
            (:done st) (assoc st :status "done")
            (seq targets) (leave (assoc st :status "deeper" :deeper targets))
            (seq (:asks st)) (leave (assoc st :status "asks"))
            (and (seq (:changed live)) (>= (- now since) live-quiet-ms))
            (do (store/advance-live-cursor! root session page rev (:upto live))
                (leave (assoc st :status "answer" :changed (:changed live))))
            (and deadline (>= now deadline)) (assoc st :status "waiting")
            :else (do (Thread/sleep poll-ms) (recur (or (:count live) 0) since (if beat? now beat)))))))))
