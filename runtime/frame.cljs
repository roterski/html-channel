(ns frame
  "The kit inside a sandboxed frame: the visualization adapters, statecharts and
  explorable controls, without answers, revisions or asks. /_kit/frame.js runs
  first and holds the message contract with the host.

  Keeps what the reader set: the value of every control, plus what the document
  passes to htmlChannel.saveState. The host gets it on each change and gives it
  back when it shows the document again in a new frame.

  Pre: loaded as a module, so the document's own inline scripts have run and
  their listeners get the controls' start values."
  (:require [decide.explore :as explore]
            [decide.probe :as probe]
            [decide.statechart :as statechart]
            [decide.viz :as viz]))

(def hc js/window.htmlChannel)
(def report! (.-reportError hc))
(def tell! (.-tell hc))

;; ---- the reader's settings ------------------------------------------------------

(defn controls
  "The controls whose value is kept, in document order. A timeline's own
  controls aren't: where it stood in time isn't a setting."
  []
  (.filter (js/Array.from (js/document.querySelectorAll "[data-scrub], input, select, textarea"))
           #(not (.closest % ".hc-timeline"))))

(defn checkable? [c] (contains? #{"checkbox" "radio"} (.-type c)))

(defn value-of [c]
  (cond (.hasAttribute c "data-scrub") (js/Number (.getAttribute c "aria-valuenow"))
        (checkable? c) (.-checked c)
        :else (.-value c)))

(defn set-value!
  "Gives the control the value `v`; nil, a value that was left out, changes nothing."
  [c v]
  (when (and (some? v) (not= v (value-of c)))
    (if (.hasAttribute c "data-scrub")
      ;; a scrub follows an hc-state on its demo that names it
      (when-let [target (explore/target-of report! c "data-target" (.. c -dataset -target))]
        (explore/emit! target "hc-state" {(.. c -dataset -scrub) v}))
      (do (if (checkable? c) (set! (.-checked c) v) (set! (.-value c) v))
          (doseq [type ["input" "change"]]
            (.dispatchEvent c (js/Event. type {:bubbles true})))))))

(def max-name-length 80)
(def max-own-length 200)
(def max-settings-length 1000)

;; "…" marks every place where something was left out: the agent reads these words

(defn- cut
  "The first `limit` characters of `s`, never ending in half of one (an emoji is two)."
  [s limit]
  (.replace (.slice s 0 limit) (js/RegExp. "[\\uD800-\\uDBFF]$") ""))

(defn- shortened
  "`s` in at most `limit` characters, cut after the last whole part that fits.
  A part ends before `separator`."
  [s separator limit]
  (if (<= (count s) limit)
    s
    (let [end (.lastIndexOf s separator (- limit (count separator) 1))]
      (if (pos? end)
        (str (.slice s 0 end) separator "…")
        (str (cut s (dec limit)) "…")))))

(defn- squeezed [s limit]
  (let [words (.trim (.replaceAll (str s) (js/RegExp. "\\s+" "g") " "))]
    (if (<= (count words) limit) words (str (cut words (dec limit)) "…"))))

(defn- label-text
  "The control's label without the values shown inside it, or nil."
  [c]
  (when-let [label (first (or (.-labels c) []))]
    (let [words (.cloneNode label true)]
      (doseq [v (.querySelectorAll words "output, input, select, textarea")] (.remove v))
      (squeezed (.-textContent words) max-name-length))))

(defn- name-of [c]
  (or (.getAttribute c "data-scrub") (.getAttribute c "aria-label") (not-empty (label-text c))
      (not-empty (.-name c)) (not-empty (.-id c)) "setting"))

(defn- setting-text
  "One control in words, or nil for a radio button that isn't chosen."
  [c]
  (cond (= "radio" (.-type c)) (when (.-checked c) (str (if (.-name c) (str (.-name c) ": ") "") (or (not-empty (label-text c)) (.-value c))))
        (= "checkbox" (.-type c)) (str (name-of c) ": " (if (.-checked c) "on" "off"))
        :else (str (name-of c) " = " (squeezed (value-of c) max-name-length))))

(defn- accepted-state
  "The document's own state as saveState last accepted it, or nil. Not
  htmlChannel.ownState: the document may have changed that copy since."
  []
  (some-> (.acceptedJson hc) (js/JSON.parse)))

(defn settings-text
  "What the reader set, in words, or nil when the document has no settings."
  []
  (let [own (accepted-state)
        parts (.concat (.filter (.map (controls) setting-text) some?)
                       (if (some? own) [(shortened (js/JSON.stringify own) "," max-own-length)] []))]
    (when (seq parts) (shortened (.join parts ", ") ", " max-settings-length))))

(defn reader-state
  "What the host keeps: every control's value, the document's own state or nil,
  and whether the document saved one, since nil can be what it saved."
  []
  (let [own (accepted-state)]
    {:controls (.map (controls) value-of)
     :own (if (some? own) own nil)   ; false is a state too
     :ownSaved (some? (.acceptedJson hc))}))

;; a host ignores a longer message (concept-atlas does), counted as JSON
(def max-message-length 16384)

(defn- long-text? [v] (and (string? v) (> (count v) max-name-length)))

(defn- fitted!
  "The `state` message in a length the host takes. While it is too long, the
  longest text of a control is left out (nil in its place) and reported. When
  the values are too many even without their long texts, all are left out, and
  that is reported. The document's own state and the settings in words always
  stay: both are limited, so they fit."
  [{:keys [state settings]}]
  (let [message (fn [values] {:state (assoc state :controls values) :settings settings})
        fits? (fn [values] (<= (count (js/JSON.stringify (assoc (message values) :hcFrame "state"))) max-message-length))
        all (:controls state)]
    (if-not (fits? (.map all #(if (long-text? %) nil %)))
      (do (report! "js" (str "the values of " (count all) " controls are too many to keep, so they are lost when the reader leaves: "
                             "use fewer controls, or keep what they set with saveState"))
          (message []))
      (loop [values all]
        (if (fits? values)
          (message values)
          (let [sizes (.map values #(if (long-text? %) (count %) 0))
                i (.indexOf sizes (apply max sizes))]
            (report! "js" (str "the text in \"" (name-of (get (controls) i)) "\" is too long to keep, so it is lost when the reader "
                               "leaves; the other settings are kept"))
            (recur (.map values (fn [v j] (if (= i j) nil v))))))))))

;; the timer that spaces the reports out, and whether a change is waiting for it
(def report-timer (atom nil))
(def unreported? (atom false))
(defn report-state! []
  (reset! unreported? false)
  (tell! "state" (fitted! {:state (reader-state) :settings (or (settings-text) nil)})))

(defn state-changed!
  "Tells the host the reader's settings: the first change at once, since the
  host may drop the frame at any moment, and further ones every 150 ms at most."
  []
  (if @report-timer
    (reset! unreported? true)
    (do (report-state!)
        (reset! report-timer
                (js/setTimeout (fn []
                                 (reset! report-timer nil)
                                 (when @unreported? (state-changed!)))
                               150)))))

(defn restore!
  "Sets every control to its saved value, then gives the document its own state.
  That may draw the controls the saved values belong to, so they get a second try."
  [{saved :controls own :own own-saved :ownSaved}]
  (let [set-controls! (fn []
                        (let [cs (controls)
                              same? (and (js/Array.isArray saved) (= (count saved) (count cs)))]
                          (when same?
                            (doseq [[i c] (map-indexed vector cs)] (set-value! c (get saved i))))
                          same?))
        set? (set-controls!)]
    ;; a state stored by an older kit has no mark: its nil means nothing saved
    (when (or own-saved (some? own))
      (.saveState hc own)
      (explore/emit! js/document "hc-restore" {:state own}))
    (when-not set? (set-controls!))))

(defn follow-settings! []
  (set! (.-stateChanged hc) state-changed!)
  (doseq [type ["input" "change"]] (js/document.addEventListener type state-changed!))
  ;; capture: hc-param is sent on the demo and doesn't bubble
  (js/document.addEventListener "hc-param" state-changed! true))

;; ---- the host ---------------------------------------------------------------------

(def greeted (atom false))

;; whether the reader had animations paused when the host hid the frame; nil while it is shown
(def paused-before (atom nil))

(defn set-hidden!
  "A hidden frame's animations stop; shown again, they are as the reader left them."
  [hidden]
  (cond
    (and hidden (nil? @paused-before))
    (do (when @unreported? (report-state!))   ; a hidden frame's timers may be slowed down
        (reset! paused-before (boolean (.-paused hc)))
        (explore/set-paused! true))
    (and (not hidden) (some? @paused-before))
    (do (explore/set-paused! @paused-before) (reset! paused-before nil))))

(defn on-message! [e]
  (when (and (identical? js/window.parent (.-source e)) (= "host" (some-> (.-data e) .-hcFrame)))
    (let [{:keys [hidden state]} (.-data e)]
      (when-not @greeted
        (reset! greeted true)
        (when state (restore! state))
        (follow-settings!)
        (when state (report-state!)))   ; what is on screen now, not what was asked for
      (set-hidden! (boolean hidden)))))

(defn tell-height! []
  (tell! "height" {:height (js/Math.ceil (.-height (.getBoundingClientRect js/document.documentElement)))}))

(defn start! []
  (.add (.-classList js/document.documentElement) "hc-frame")
  (.observe (js/ResizeObserver. tell-height!) js/document.documentElement)
  (js/document.addEventListener "keydown" (fn [e] (when (and (= "Escape" (.-key e)) (not (.-defaultPrevented e)))
                                                    (tell! "leave" {}))))
  (viz/start! report!)
  (statechart/start! report!)
  (explore/start! report!)
  (js/window.addEventListener "message" on-message!)
  (tell! "ready" {})
  (when (.-checking hc)
    (js/setTimeout (fn [] (.then (probe/probe! (fn [kind message source] (report! kind (or message source))))
                                 #(tell! "probed" {})))
                   500)))

(start!)
