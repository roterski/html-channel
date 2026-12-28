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

(defn set-value! [c v]
  (when (not= v (value-of c))
    (if (.hasAttribute c "data-scrub")
      ;; a scrub follows an hc-state on its demo that names it
      (when-let [target (explore/target-of report! c "data-target" (.. c -dataset -target))]
        (explore/emit! target "hc-state" {(.. c -dataset -scrub) v}))
      (do (if (checkable? c) (set! (.-checked c) v) (set! (.-value c) v))
          (doseq [type ["input" "change"]]
            (.dispatchEvent c (js/Event. type {:bubbles true})))))))

(def max-name-length 80)
(def max-own-length 200)

(defn- squeezed [s limit] (.slice (.trim (.replaceAll (str s) (js/RegExp. "\\s+" "g") " ")) 0 limit))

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

(defn settings-text
  "What the reader set, in words, or nil when the document has no settings."
  []
  (let [own (.-ownState hc)
        parts (.concat (.filter (.map (controls) setting-text) some?)
                       (if (some? own) [(.slice (js/JSON.stringify own) 0 max-own-length)] []))]
    (when (seq parts) (.join parts ", "))))

;; the timer that spaces the reports out, and whether a change is waiting for it
(def report-timer (atom nil))
(def unreported? (atom false))

(defn report-state! []
  (reset! unreported? false)
  (tell! "state" {:state {:controls (.map (controls) value-of) :own (or (.-ownState hc) nil)}
                  :settings (or (settings-text) nil)}))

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
  [{saved :controls own :own}]
  (let [set-controls! (fn []
                        (let [cs (controls)
                              same? (and (js/Array.isArray saved) (= (count saved) (count cs)))]
                          (when same?
                            (doseq [[i c] (map-indexed vector cs)] (set-value! c (get saved i))))
                          same?))
        set? (set-controls!)]
    (when (some? own)
      (set! (.-ownState hc) own)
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
