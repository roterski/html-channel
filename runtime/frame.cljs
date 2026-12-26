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

(def pending (atom nil))

(defn state-changed!
  "Tells the host the reader's settings, once per 150 ms at most."
  []
  (when-not @pending
    (reset! pending
            (js/setTimeout
             (fn []
               (reset! pending nil)
               (tell! "state" {:state {:controls (.map (controls) value-of) :own (or (.-ownState hc) nil)}}))
             150))))

(defn restore!
  "Sets every control to its saved value. A state from a document with other
  controls is left alone."
  [{saved :controls own :own}]
  (let [cs (controls)]
    (when (and (js/Array.isArray saved) (= (count saved) (count cs)))
      (doseq [[i c] (map-indexed vector cs)] (set-value! c (get saved i)))
      (when (some? own)
        (set! (.-ownState hc) own)
        (explore/emit! js/document "hc-restore" {:state own})))))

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
    (do (reset! paused-before (boolean (.-paused hc))) (explore/set-paused! true))
    (and (not hidden) (some? @paused-before))
    (do (explore/set-paused! @paused-before) (reset! paused-before nil))))

(defn on-message! [e]
  (when (and (identical? js/window.parent (.-source e)) (= "host" (some-> (.-data e) .-hcFrame)))
    (let [{:keys [hidden state]} (.-data e)]
      (when-not @greeted
        (reset! greeted true)
        (when state (restore! state))
        (follow-settings!))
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
