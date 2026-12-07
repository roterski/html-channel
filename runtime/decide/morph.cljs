(ns decide.morph
  "Revisions without a reload (CONVENTION, Revising a page): the server sends
  each newer revision of the page down its event stream (html-channel.events),
  and the page takes it in place.

  A revision comes as {rev mode html}. mode \"reload\" (the page runs script of
  its own, or has statecharts or explorable controls, which a morph would break)
  reloads once the queue is sent. mode \"morph\":
    0. the kit keeps what the reader made that the morph would take (`before-morph!`:
       what they were typing in an ask's fold, and which folds were open);
    1. idiomorph morphs <head> and <body> to the new markup, keeping the nodes
       the kit marks data-hc-kit (the code-links bar, Download, the depth switch,
       Clear carried answers), the answer states it set (data-state), the
       <details> the reader opened, and the field the reader is typing in, value
       and caret; every other kit addition goes, as on a reload;
    2. in the same task, so nothing paints in between: the page shows revision
       `rev`, the answers it holds show (decide.core/show-answers!), since a
       morph empties every control, and the banner shows the online state again;
    3. the kit renders the page again (`after-morph!`, from decide);
    4. the answers are loaded at the new revision (decide.core/reload-answers!),
       carried ones marked;
    5. the first element that started inside the viewport is scrolled back to
       where it was, so the reader keeps their place however the content above
       it changed;
    6. a control that still doesn't show its answer is reported as a `morph` error.
  Revisions apply one at a time, in order; one that arrives during another waits,
  and only the newest waiting one applies.

  A hidden tab closes its stream, and opens it again when shown: a browser keeps
  at most six connections to the server, and every open stream holds one, so a
  reader's background tabs would otherwise keep new pages from loading. Shown
  again, the tab gets the revision it missed. While hidden it doesn't reload
  (decide.core/check!)."
  (:require [decide.core :as core]))

;; :before-morph! (fn []), from start!
;; :after-morph!  (fn []) -> Promise, from start!
;; :applying      true while a revision is being applied
;; :waiting       the newest event that arrived meanwhile, else nil
;; :close         closes the open stream, else nil
(def state (atom {:before-morph! nil :after-morph! nil :applying false :waiting nil :close nil}))

(def idiomorph-promise (atom nil))

(defn idiomorph!
  "Promise of the Idiomorph object, vendored in the kit (runtime/vendor/idiomorph.mjs)."
  []
  (or @idiomorph-promise
      (reset! idiomorph-promise (.then (js/import "../vendor/idiomorph.mjs") #(.-Idiomorph %)))))

(defn kit-node? [n]
  (and (= 1 (.-nodeType n)) (.hasAttribute n "data-hc-kit")))

(def kit-attributes
  "Attributes the kit sets on the page's own elements: a morph to the agent's
  markup, which never has them, keeps them, so an answer's state changes only
  when the kit changes it."
  #{"data-state"})

(defn readers-attribute?
  "True for an attribute the kit or the reader set on the page's own element,
  which a morph must not remove: the kit's (kit-attributes), and `open` on a
  <details> the reader opened. The agent can still add them."
  [attr node]
  (or (contains? kit-attributes attr)
      (and (= "open" attr) (= "DETAILS" (.-tagName node)))))

(def morph-options
  ;; ignoreActiveValue: the focused field keeps its value, which may hold text not sent yet
  {:morphStyle "innerHTML"
   :ignoreActiveValue true
   :callbacks {:beforeNodeRemoved (fn [n] (not (kit-node? n)))
               :beforeAttributeUpdated (fn [attr node mutation]
                                         (not (and (= "remove" mutation) (readers-attribute? attr node))))}})

(defn morph!
  "Morphs the page's head and body to `html`, keeping the kit's own nodes."
  [Idiomorph html]
  (let [doc (.parseFromString (js/DOMParser.) html "text/html")]
    (.morph Idiomorph js/document.head (.. doc -head -innerHTML) morph-options)
    (.morph Idiomorph js/document.body (.. doc -body -innerHTML) morph-options)))

(defn place
  "The reader's place: the elements that start inside the viewport, in document
  order, each with its distance from the viewport's top. The first is what the
  reader sees at the top; the others stand in when a morph replaces it. The
  kit's furniture isn't the reader's place."
  []
  (let [walker (js/document.createTreeWalker js/document.body js/NodeFilter.SHOW_ELEMENT)
        h js/innerHeight]
    (loop [out []]
      (let [el (.nextNode walker)]
        (if (or (nil? el) (>= (count out) 20))
          out
          (let [r (.getBoundingClientRect el)]
            (recur (if (and (>= (.-top r) 0) (< (.-top r) h) (pos? (.-height r))
                            (nil? (.closest el "[data-hc-kit]")))
                     (conj out [el (.-top r)])
                     out))))))))

(defn keep-place!
  "Scrolls so the innermost element of `p` still on the page is as far from the
  viewport's top as it was."
  [p]
  (when-let [[el top] (first (filter #(.-isConnected (first %)) p))]
    (let [moved (- (.-top (.getBoundingClientRect el)) top)]
      (when-not (zero? moved) (js/window.scrollBy 0 moved)))))

(defn report-mismatches! []
  (doseq [id (core/shown-mismatches)]
    (core/report-error! "morph" (str "after a morph, the controls of " (js/JSON.stringify id)
                                     " don't show the answer the page holds for it")
                        id)))

(defn ^:async apply-event!
  "Brings the page to the event's revision. Pre: (:rev ev) is above the page's."
  [ev]
  (if (= "morph" (:mode ev))
    (do (js-await (core/flush!))
        (let [Idiomorph (js-await (idiomorph!))
              p (place)]
          ((:before-morph! @state))
          (morph! Idiomorph (:html ev))
          (core/set-revision! (:rev ev))
          (core/show-answers!)
          (core/show-online!)
          (js-await ((:after-morph! @state)))
          (js-await (core/reload-answers!))
          (keep-place! p)
          (report-mismatches!)))
    (do (js-await (core/flush!))
        (js/location.reload))))

(defn ^:async on-page!
  "Applies `ev` unless the page already shows its revision; one at a time."
  [ev]
  (if (:applying @state)
    (swap! state assoc :waiting ev)
    (when (> (:rev ev) (or (:rev @core/state) 0))
      (swap! state assoc :applying true)
      (try
        (js-await (apply-event! ev))
        (catch :default e
          (core/report-error! "morph" (str "revision " (:rev ev) " didn't apply: " (or (.-message e) e)) nil))
        (finally (swap! state assoc :applying false)))
      (when-let [next (:waiting @state)]
        (swap! state assoc :waiting nil)
        (js-await (on-page! next))))))

(defn subscribe!
  "Opens the stream from the revision the page shows. Pre: none is open."
  []
  (when-let [events (:events @core/transport)]
    (swap! state assoc :close
           (events (:rev @core/state)
                   {:page on-page!
                    :open (fn [] (swap! core/state assoc :stream-open true))
                    :error (fn [] (swap! core/state assoc :stream-open false))}))))

(defn on-visibility!
  "Closes the stream while the tab is hidden; opens it again when shown."
  [_]
  (if (= "hidden" js/document.visibilityState)
    (when-let [close (:close @state)]
      (close)
      (swap! state assoc :close nil)
      (swap! core/state assoc :stream-open false :stream-paused true))
    (when-not (:close @state)
      (swap! core/state assoc :stream-paused false)
      (subscribe!))))

(defn follow!
  "Opens the stream, and pauses it whenever the tab is hidden."
  []
  (.addEventListener js/document "visibilitychange" on-visibility!)
  (when-not (= "hidden" js/document.visibilityState) (subscribe!)))

(defn checking?
  "True during a headless check (?_check=…), which renders one revision: an open
  stream is a request that never completes, and would keep the check's virtual
  time from moving on."
  []
  (some? (.get (js/URLSearchParams. js/location.search) "_check")))

(defn subscribe-after-load!
  "Opens the stream once the page has loaded: a stream opened before the load
  event would keep the page loading for as long as it is open."
  []
  (if (= "complete" js/document.readyState)
    (follow!)
    (.addEventListener js/window "load" follow! {:once true})))

(defn start!
  "Follows the page's revisions once its answers are loaded and the page has
  loaded; never during a headless check. `before-morph!` is (fn []): the kit
  keeps what a morph would take that the reader made; `after-morph!` is
  (fn []) -> Promise: the kit renders the morphed page again.
  Pre: decide.core has started."
  [{:keys [before-morph! after-morph!]}]
  (swap! state assoc :before-morph! before-morph! :after-morph! after-morph!)
  (when-not (checking?)
    (core/on-loaded! subscribe-after-load!)))
