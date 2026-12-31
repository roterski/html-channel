(ns decide.core
  "Transport-independent runtime for html-channel pages. See CONVENTION.md.

  Pages carry only markup:
    <button data-decision=\"x\" data-choice=\"a\">     one choice per decision id
    <input|textarea|select data-decision=\"y\">       free-form value, saved on change
    <input type=checkbox data-decision=\"z\">         saved as true/false; two or more
                                                    sharing an ID are a multi-choice,
                                                    saved as a list (decide.picks)
    <button data-deeper=\"target\">                  a request to go deeper, saved as id \"deeper\"
  The kit's asks (decide.asks) are requests too, saved as id \"ask\".
    <div id=\"decide-offline\">…</div>                visible until the server answers

  Page JS records an answer with window.htmlChannel.record(id, value), or by
  setting a control's value and dispatching a bubbling `change` event. Both
  work before this module starts: /_kit/boot.js keeps them until `start!`.

  A transport is {:page id
                  :session id
                  :mode  \"served\" | \"share\"   ; share: an offline copy, answers kept in the browser
                  :page-rev n | nil   ; served only: the revision the page's markup is
                                      ; (its hc-rev meta, stamped by the server)
                  :events (fn [rev handlers]) -> close fn   ; served only: the page's newer
                                                       ; revisions (decide.morph); handlers
                                                       ; {:page (fn [event]) :open (fn []) :error (fn [])}
                  :send! (fn [entry]) -> Promise<{outcome \"saved\"|\"rejected\"|\"unreachable\", reason}>
                  :load  (fn [])      -> Promise<{rev done deeper asks decisions} | nil>
                  :poll  (fn [])      -> Promise<{rev asks} | nil>   ; nil = unreachable;
                                                                     ; asks: the answers file's version
                  :answers (fn [])    -> Promise<{:answers file} | {:missing true} | {:error text} | nil>
                  :questions (fn [])  -> Promise<questions | nil>}   ; served questions pages only (decide.interview)

  Kit modules that follow the server (decide.asks) register with on-poll!: they
  run after every poll that reached it, once the page has loaded its answers.
  Kit modules that start once the answers are loaded (decide.morph) register
  with on-loaded!.

  Online: the page is online while polls reach the server. A newer revision
  arrives by the event stream (decide.morph); only when the stream isn't open
  does a poll that sees one reload the page. The stream never sets the online
  state: it opens only after the page has loaded, and a proxy may hold it up.

  Kit modules that follow answers (decide.moot) register with on-answers-shown!:
  they run after every recorded answer and every restore, once the controls show it.
  Kit modules that report to the agent on Done (code links, diffs, moot) register
  a read with report-on-done!: Done records each read before `status`, and
  done-reports gives the same values without recording them (decide.download).

  Element states: data-state=\"pending\" until the transport confirms, then
  \"saved\"; \"rejected\" when the server refused the answer itself (reported
  as a page error); \"carried\" for an answer restored from an earlier revision."
  (:require [decide.picks :as picks]))

(def transport (atom nil))

;; :rev      revision the page shows (nil until first load); a morph raises it
;; :stream-open  true while the transport's event stream is open (decide.morph)
;; :stream-paused true while a hidden tab has closed its stream (decide.morph)
;; :carried  ids whose shown value comes from an earlier revision
;; :flushing the promise of the send in progress, else nil
(def state (atom {:online nil :queue [] :flushing nil :rev nil :carried []}))

;; the keys a questions page saves with an answer besides its value (decide.interview; html-channel.store)
(def answer-context-keys [:wording :place :skipped :outcomes])

(def kept-keys (into [:value :rev :at] answer-context-keys))

;; id -> {:value :rev :at}, and any of answer-context-keys: every answer the page shows, restored or recorded,
;; whether or not the transport has confirmed it. Read by decide.download.
;; Invariant: no "deeper" key. A Deeper click is a request to the agent, not an
;; answer; the server reports it apart from the answers, under `deeper`.
(def answers (atom {}))

(def request-ids
  "Ids that carry requests to the agent, not answers: Deeper clicks and asks.
  They are sent like answers, but never shown on controls or kept in `answers`."
  #{"deeper" "ask"})

(defn els-for [id]
  (js/document.querySelectorAll (str "[data-decision=\"" (js/CSS.escape id) "\"]")))

(defn mark! [id s]
  (doseq [el (els-for id)] (set! (.. el -dataset -state) s)))

(defn show-online!
  "Shows the online state on the banner: hidden while online. A morph puts the
  banner's markup back as the agent wrote it, visible, so it is shown again then."
  []
  (when-let [b (js/document.getElementById "decide-offline")]
    (set! (.-hidden b) (true? (:online @state)))))

(defn set-online! [online?]
  (when (not= online? (:online @state))
    (swap! state assoc :online online?)
    (show-online!)
    (.toggle (.-classList js/document.documentElement) "decide-is-offline" (not online?))))

;; ---- queue -----------------------------------------------------------------

;; The unsent queue is mirrored to localStorage, one key per tab, so answers given
;; while the server is away outlive a closed tab: another tab of the page claims
;; them (claim-orphaned-queues!). Each tab refreshes its key's :beat on every poll;
;; a key not refreshed for orphan-after-ms belongs to a closed tab.

(def tab-id (str (js/Date.now) "-" (.slice (str (js/Math.random)) 2 10)))

(def orphan-after-ms 10000)

(defn queue-key-prefix [] (str "html-channel:queue:" js/location.pathname "#"))

(defn queue-key [] (str (queue-key-prefix) tab-id))

(defn mirror-queue!
  "Writes this tab's queue, stamped now, or removes its key when the queue is empty.
  Storage that throws (blocked, full) leaves the queue in memory only."
  []
  (try
    (if (seq (:queue @state))
      (.setItem js/localStorage (queue-key)
                (js/JSON.stringify {:beat (js/Date.now) :queue (:queue @state)}))
      (.removeItem js/localStorage (queue-key)))
    (catch :default _ nil)))

(defn orphaned-entries!
  "Removes the mirrored queues of this page's closed tabs and returns their entries,
  oldest first. A key that doesn't parse counts as orphaned."
  []
  (try
    (let [prefix (queue-key-prefix)
          own (queue-key)
          now (js/Date.now)]
      (->> (js/Object.keys js/localStorage)
           (filter #(and (.startsWith % prefix) (not= % own)))
           (mapcat (fn [k]
                     (let [m (try (js/JSON.parse (.getItem js/localStorage k)) (catch :default _ nil))]
                       (if (and m (< (- now (:beat m)) orphan-after-ms))
                         []
                         (do (.removeItem js/localStorage k) (or (:queue m) []))))))
           (sort-by :at)
           vec))
    (catch :default _ [])))

(defn report-error!
  "Reports a page error through /_kit/boot.js; the console when the page lacks it."
  [kind message source]
  (if-let [f (some-> js/window .-htmlChannel .-reportError)]
    (f kind message source)
    (js/console.error "html-channel:" kind message source)))

(defn ^:async send-queue!
  "Sends queued entries in order, entries queued meanwhile included, until the
  queue is empty or the server is unreachable. Resolves true when the queue is empty.
  An entry the server rejects is dropped and reported: it would fail again on
  every retry, and keep every answer behind it from being saved."
  []
  (loop []
    (when-let [entry (first (:queue @state))]
      (let [{:keys [outcome reason]} (js-await ((:send! @transport) entry))
            id (:id entry)
            settled! (fn [s]
                       (swap! state update :queue #(vec (rest %)))
                       (mirror-queue!)
                       (when-not (some #(= (:id %) id) (:queue @state))
                         (mark! id s)))]
        (case outcome
          "saved" (do (settled! "saved") (recur))
          "rejected" (do (settled! "rejected")
                         (report-error! "js" (str "answer " (js/JSON.stringify id) " rejected by "
                                                  (if (= "share" (:mode @transport)) "this browser" "the server")
                                                  ": " reason)
                                        nil)
                         (recur))
          (set-online! false)))))
  (empty? (:queue @state)))

(defn flush!
  "Sends the queue. Resolves true when it is empty.
  A call while a send is in progress joins it rather than returning early, so
  whoever awaits flush! knows the server has every entry queued so far."
  []
  (or (:flushing @state)
      (let [p (.finally (send-queue!) #(swap! state assoc :flushing nil))]
        (swap! state assoc :flushing p)
        p)))

(defn remove-clear-button! []
  (some-> (js/document.getElementById "decide-clear-carried") .remove))

(defn uncarry! [id]
  (swap! state update :carried (fn [ids] (vec (remove #(= % id) ids))))
  (when (empty? (:carried @state)) (remove-clear-button!)))

;; fns of no arguments, called once the controls show a changed or restored answer
(def answer-listeners (atom []))

(defn on-answers-shown!
  "Calls `f` after every recorded answer and every restore, once the controls show it."
  [f]
  (swap! answer-listeners conj f))

(defn call-listener!
  "Runs a kit module's listener `f` on `args`. A throw becomes a js page error,
  so a module's bug can't stop an answer being sent, skip the listeners after
  it, or reach the page script that recorded the answer."
  [f & args]
  (try (apply f args)
       (catch :default e
         (report-error! "js" (str "a kit listener failed: " (or (.-message e) e)) nil))))

(defn answers-shown! []
  (doseq [f @answer-listeners] (call-listener! f)))

;; fns of [id value], called on every recorded answer (not on restores)
(def record-listeners (atom []))

(defn on-record!
  "Calls `(f id value)` each time an answer is recorded: a choice, an edit, a
  Clear, htmlChannel.record, or Done's reports and status. Restores don't call it."
  [f]
  (swap! record-listeners conj f))

(defn record!
  "Records `value` for `id`, with `context`, any of answer-context-keys.
  Pre: the id's controls already show `value` (every caller sets them first)."
  [id value context]
  (uncarry! id)
  (let [entry (merge {:page (:page @transport) :id id :value value :rev (:rev @state)
                      :at (.toISOString (js/Date.))}
                     context)]
    (swap! state update :queue conj entry)
    (when-not (.has request-ids id)
      (swap! answers assoc id (select-keys entry kept-keys))))
  (mirror-queue!)
  (mark! id "pending")
  (doseq [f @record-listeners] (call-listener! f id value))
  (answers-shown!)
  (flush!))

;; ---- reports on Done ---------------------------------------------------------

;; [[id read] …] in registration order; read returns the value to report, or nil
(def done-report-reads (atom []))

(defn report-on-done!
  "Registers `read`, a fn of no arguments, as the value of report-only `id`:
  recorded on Done, before `status`, and read by Download. nil reports nothing."
  [id read]
  (swap! done-report-reads conj [id read]))

(defn done-reports
  "{id value} for every registered read that has something to report now."
  []
  (reduce (fn [m [id read]]
            (let [v (read)]
              (if (nil? v) m (assoc m id v))))
          {} @done-report-reads))

(defn record-done-reports! []
  (doseq [[id v] (js/Object.entries (done-reports))]
    (record! id v)))

;; a fn of no arguments to the context Done's status is recorded with, or nil
(def done-context (atom nil))

(defn add-to-done!
  "Records Done with what `context-of`, a fn of no arguments, returns then (any of answer-context-keys)."
  [context-of]
  (reset! done-context context-of))

;; ---- element values ----------------------------------------------------------

(defn el-value
  "The answer control `el` alone gives. Pre: `el` isn't a box of a multi-choice,
  whose answer takes all its boxes (record-control!)."
  [el]
  (if (= "checkbox" (.-type el)) (.-checked el) (.-value el)))

(defn checked-by?
  "Whether answer `v` ticks checkbox `el`: a multi-choice's box when it is among
  the picks; a yes/no box when true. A list on a yes/no box is from before a
  revision left it alone on its ID: it ticks the box it picks."
  [el v]
  (if (or (array? v) (picks/pick-box? el)) (picks/picked? el v) (boolean v)))

(defn show-value!
  "Shows `v` on `el`; nil empties it."
  [el v]
  (cond
    (= "BUTTON" (.-tagName el)) (.toggle (.-classList el) "chosen" (= v (.. el -dataset -choice)))
    (= "checkbox" (.-type el)) (set! (.-checked el) (checked-by? el v))
    (= "radio" (.-type el)) (set! (.-checked el) (= v (.-value el)))
    :else (set! (.-value el) (if (nil? v) "" v))))

(defn clear-carried! []
  (let [ids (:carried @state)]
    (doseq [id ids]
      (doseq [el (els-for id)] (show-value! el nil))
      (record! id nil))))

(defn insert-clear-button! []
  (when-not (js/document.getElementById "decide-clear-carried")
    (let [b (js/document.createElement "button")]
      (set! (.-id b) "decide-clear-carried")
      (.setAttribute b "data-hc-kit" "")
      (set! (.-type b) "button")
      (set! (.-textContent b) "Clear carried answers")
      (.addEventListener b "click" (fn [_] (clear-carried!)))
      (.prepend js/document.body b))))

(defn show-deeper!
  "Marks the Deeper buttons whose target is in `targets` as chosen."
  [targets]
  (doseq [b (js/document.querySelectorAll "button[data-deeper]")]
    (.toggle (.-classList b) "chosen" (.includes (or targets []) (.. b -dataset -deeper)))))

(def report-only-ids
  "Ids the runtime records for the agent but never shows back on the page:
  the code-link settings live in the reader's browser (decide.code-links), the
  hunk map describes the page's diffs (decide.diff), the moot map what the
  page's links made moot at Done (decide.moot), and the asks those still open
  at Done (decide.asks)."
  #{"sources" "hunks" "moot" "asks"})

(def typed-input-types
  "Input types whose value the reader types, saved only on change (leaving the field)."
  #{"text" "search" "email" "url" "tel" "number" "password" "date" "time" "datetime-local" "month" "week"})

(defn being-typed-in?
  "True for the text field the reader is in: its value may hold text not sent
  yet, since fields save on change, so nothing restores over it."
  [el]
  (and (identical? el js/document.activeElement)
       (or (= "TEXTAREA" (.-tagName el))
           (and (= "INPUT" (.-tagName el)) (contains? typed-input-types (.-type el))))))

(defn show-entry!
  "Shows saved `entry` on `els`, except the field the reader is typing in
  (being-typed-in?). True when it is carried from an earlier revision.
  Pre: `rev` is the page's current revision."
  [els entry rev]
  (let [v (:value entry)
        carried? (and (< (:rev entry) rev) (some? v) (pos? (.-length els)))]
    (doseq [el els
            :when (not (being-typed-in? el))]
      (show-value! el v)
      (set! (.. el -dataset -state) (if carried? "carried" "saved")))
    carried?))

(defn restore!
  "Shows the effective answers, and keeps them for controls added later
  (restore-within!). Pre: `rev` is the page's current revision."
  [decisions rev]
  (swap! state assoc :loaded {:decisions decisions :rev rev})
  (doseq [[id entry] (js/Object.entries decisions)]
    (swap! answers assoc id (select-keys entry kept-keys)))
  (let [carried (atom [])]
    (doseq [[id entry] (js/Object.entries decisions)
            :when (not (contains? report-only-ids id))]
      (when (show-entry! (els-for id) entry rev) (swap! carried conj id)))
    (swap! state assoc :carried @carried)
    (if (seq @carried) (insert-clear-button!) (remove-clear-button!)))
  (answers-shown!))

(defn show-answers!
  "Shows every answer the page holds (`answers`, unsent ones included) on its
  controls, for when a morph has put them back blank, except the field the reader
  is typing in, which the morph leaves alone (decide.morph). An unsent answer is marked
  pending again; the others get no state until the server says which are saved
  and which carried (reload-answers!), since an answer stays current where its
  question didn't change, so none shows a state it doesn't keep. Sends nothing."
  []
  (let [queued (js/Set. (map :id (:queue @state)))]
    (doseq [[id entry] (js/Object.entries @answers)
            :when (not (contains? report-only-ids id))]
      (doseq [el (els-for id)
              :when (not (being-typed-in? el))]
        (show-value! el (:value entry)))
      (when (.has queued id) (mark! id "pending"))))
  (answers-shown!))

(defn shown-mismatches
  "The ids whose controls don't show the answer the page holds for them, after a
  morph and its restore: each would be an answer the reader sees wrong."
  []
  (vec (for [[id entry] (js/Object.entries @answers)
             :when (not (contains? report-only-ids id))
             :let [v (:value entry)
                   wrong (some (fn [el]
                                 (cond
                                   (= "BUTTON" (.-tagName el)) (not= (.contains (.-classList el) "chosen")
                                                                     (= v (.. el -dataset -choice)))
                                   (= "checkbox" (.-type el)) (not= (.-checked el) (checked-by? el v))
                                   (= "radio" (.-type el)) (not= (.-checked el) (= v (.-value el)))
                                   :else (not= (.-value el) (if (nil? v) "" (str v)))))
                               (remove being-typed-in? (js/Array.from (els-for id))))]
             :when wrong]
         id)))

(defn restore-within!
  "Shows the loaded answers on the controls under `root`, for controls page code
  or the kit added after the first load. A no-op before it: restore! covers them.
  Pre: no control under `root` was answered since it was added."
  [root]
  (when-let [{:keys [decisions rev]} (:loaded @state)]
    (let [ids (distinct (map #(.. % -dataset -decision)
                             (js/Array.from (.querySelectorAll root "[data-decision]"))))]
      (doseq [id ids
              :let [entry (aget decisions id)]
              :when (and entry (not (contains? report-only-ids id)))]
        (let [els (.querySelectorAll root (str "[data-decision=\"" (js/CSS.escape id) "\"]"))]
          (when (and (show-entry! els entry rev) (not (.includes (:carried @state) id)))
            (swap! state update :carried conj id)
            (insert-clear-button!))))
      (answers-shown!))))

;; ---- events ------------------------------------------------------------------

(defn clear! [id]
  (doseq [el (els-for id)] (show-value! el nil))
  (record! id nil))

(defn on-click
  "A choice records its value; clicking the chosen one again clears it, except
  Done, which first records the registered reports (report-on-done!).
  <button data-clear=\"ID\"> clears ID, leaving its note."
  [e]
  (let [t (.-target e)]
    (if-let [btn (.closest t "button[data-decision][data-choice]")]
      (let [id (.. btn -dataset -decision)]
        (if (and (.contains (.-classList btn) "chosen") (not= "status" id))
          (clear! id)
          (do (doseq [b (els-for id)] (.remove (.-classList b) "chosen"))
              (.add (.-classList btn) "chosen")
              (when (and (= "status" id) (= "done" (.. btn -dataset -choice)))
                (record-done-reports!))
              (record! id (.. btn -dataset -choice)
                       (when (and (= "status" id) @done-context) (@done-context))))))
      (if-let [btn (.closest t "button[data-clear]")]
        (clear! (.. btn -dataset -clear))
        (when-let [btn (.closest t "button[data-deeper]")]
          (.add (.-classList btn) "chosen")
          (record! "deeper" (.. btn -dataset -deeper)))))))

(defn record-control!
  "Records the answer control `el` now gives. A box of a multi-choice gives its
  question's whole list; one that can't be ticked records nothing."
  [el]
  (let [id (.. el -dataset -decision)]
    (if (picks/pick-box? el)
      (when-let [taken (picks/take-change! el (:value (get @answers id)))]
        (record! id (:answer taken)))
      (record! id (el-value el)))))

(defn on-change [e]
  (let [el (.-target e)]
    (when (and (.. el -dataset -decision) (not= "BUTTON" (.-tagName el)))
      (record-control! el))))

;; ---- closed tabs' queues -------------------------------------------------

(defn claim-orphaned-queues!
  "Queues the unsent answers of this page's closed tabs (orphaned-entries!) and
  shows them as pending, skipping any entry older than the answer the page already
  shows for its id, so a claim never overrides a newer answer.
  Pre: the page has loaded its saved answers (:rev is set), so the comparison sees
  them; called before check! flushes, so claimed entries are sent with this tab's own."
  []
  (let [claimed (filter (fn [entry]
                          (let [shown (:at (get @answers (:id entry)))]
                            (not (and shown (> shown (:at entry))))))
                        (orphaned-entries!))]
    (when (seq claimed)
      (doseq [entry claimed
              :let [id (:id entry)]]
        (doseq [el (els-for id)] (show-value! el (:value entry)))
        (swap! state update :queue conj entry)
        (when-not (.has request-ids id)
          (swap! answers assoc id (select-keys entry kept-keys)))
        (mark! id "pending"))
      (mirror-queue!)
      (answers-shown!))))

(def claim-lock-hold-ms
  "How long a tab keeps the claim lock after claiming: one tab's localStorage
  change reaches other tabs shortly after, not at once."
  250)

(defn ^:async claim-orphaned-queues-once!
  "claim-orphaned-queues! under a Web Lock all tabs of the page share, so two tabs
  never claim the same queue. A tab that finds the lock taken skips this poll; the
  next one retries. Without Web Locks, claims unguarded.
  Pre: as claim-orphaned-queues!."
  []
  (if-let [locks (some-> js/navigator .-locks)]
    (js-await (.request locks (str "html-channel:claim:" js/location.pathname) {:ifAvailable true}
                        (fn [lock]
                          (when lock
                            (claim-orphaned-queues!)
                            (js/Promise. (fn [resolve] (js/setTimeout resolve claim-lock-hold-ms)))))))
    (claim-orphaned-queues!)))

;; ---- polling -----------------------------------------------------------------

(def poll-ms
  "How often the page asks the server for its revision and its answers file's
  version: an answer to an ask shows within about this long."
  1000)

;; fns of [poll], called after each poll that reached the server, once loaded
(def poll-listeners (atom []))

(defn on-poll!
  "Calls `(f {:rev :asks})` after every poll that reached the server, once the
  page has loaded its answers; first right after that load."
  [f]
  (swap! poll-listeners conj f))

;; fns of no arguments, called once, after the page first loads its answers
(def loaded-listeners (atom []))

(defn on-loaded!
  "Calls `f` once the page has loaded its answers for the first time."
  [f]
  (swap! loaded-listeners conj f))

;; a fn of the loaded answers to a promise: it puts in the page what its markup doesn't hold
(def page-filler (atom nil))

(defn fill-page-with!
  "The page's answers are shown only once `fill`, a fn of what the transport's :load gave, has resolved.
  Runs it once. Pre: called before start!."
  [fill]
  (reset! page-filler fill))

(defn ^:async filled?
  "Runs the page's filler, if any. False when another load already runs it, and shows the answers after it."
  [eff]
  (cond
    (nil? @page-filler) true
    (:filling @state) false
    :else (do (swap! state assoc :filling true)
              (js-await (@page-filler eff))
              true)))

(defn ^:async load!
  "Loads the page's answers and shows them. The page shows the revision its
  markup is (the transport's :page-rev), which the server may already have
  passed: the event stream then brings the newer one."
  []
  (when-let [eff (js-await ((:load @transport)))]
    (when (js-await (filled? eff))
      (let [rev (or (:page-rev @transport) (:rev eff))]
        (swap! state assoc :rev rev :done (true? (:done eff)) :open-asks (or (:asks eff) []))
        (restore! (:decisions eff) rev))
      (show-deeper! (:deeper eff))
      (doseq [f @loaded-listeners] (call-listener! f)))))

(defn set-revision!
  "The page now shows revision `rev`, taken by morph: nothing is Done at it yet,
  and the answers it holds are shown against it (show-answers!).
  Pre: `rev` is above :rev."
  [rev]
  (swap! answers dissoc "status")
  (swap! state assoc :rev rev :done false :carried []))

(defn ^:async reload-answers!
  "After a morph: once the queue is sent, loads the page's answers at the
  revision it shows and shows them, as a load does, carried ones marked. Does
  nothing when the queue can't be sent (the answers stay as show-answers! put
  them) or the server is already at a newer revision (its event follows).
  Resolves true when it showed the server's answers."
  []
  (when (js-await (flush!))
    (when-let [eff (js-await ((:load @transport)))]
      (when (= (:rev eff) (:rev @state))
        (swap! state assoc :done (true? (:done eff)) :open-asks (or (:asks eff) []))
        (restore! (:decisions eff) (:rev eff))
        (show-deeper! (:deeper eff))
        true))))

(defn ^:async check!
  "Health and revision poll: once the page has loaded its answers, claims closed
  tabs' unsent answers; refreshes this tab's mirror, toggles the banner, flushes
  the queue, loads the page's answers once, and reloads
  when the page has a newer revision that no open event stream brings."
  []
  (when (some? (:rev @state)) (js-await (claim-orphaned-queues-once!)))
  (when (seq (:queue @state)) (mirror-queue!))
  (let [poll (js-await ((:poll @transport)))
        rev (:rev poll)]
    (set-online! (some? rev))
    (when (some? rev)
      (let [drained (if (seq (:queue @state)) (js-await (flush!)) true)
            loaded (:rev @state)]
        (cond
          (nil? loaded) (js-await (load!))
          (and drained (> rev loaded) (not (:stream-open @state)) (not (:stream-paused @state)))
          (js/location.reload))
        (when (and (some? (:rev @state)) (<= rev (:rev @state)))
          (doseq [f @poll-listeners] (call-listener! f poll)))))))

;; ---- page API ------------------------------------------------------------------

(defn record-from-page!
  "window.htmlChannel.record: shows `value` on the id's controls and saves it."
  [id value]
  (doseq [el (els-for id)] (show-value! el value))
  (record! id value))

(defn save-early-answers!
  "Saves what page JS answered before this runtime started (kept by /_kit/boot.js),
  then stops boot.js from keeping more. A changed control is read now, so it
  saves its latest value."
  []
  (when-let [early (.-early js/window.htmlChannel)]
    (set! (.-early js/window.htmlChannel) nil)
    (doseq [a early]
      (if-let [el (.-el a)]
        (record-control! el)
        (record-from-page! (.-id a) (.-value a))))))

(defn start! [t]
  (reset! transport t)
  (.toggle (.-classList js/document.documentElement) "decide-share" (= "share" (:mode t)))
  (set! js/window.htmlChannel (or js/window.htmlChannel {}))
  (set! (.-record js/window.htmlChannel) record-from-page!)
  (save-early-answers!)
  (.addEventListener js/document "click" on-click)
  (.addEventListener js/document "change" on-change)
  (check!)
  (js/setInterval check! poll-ms))
