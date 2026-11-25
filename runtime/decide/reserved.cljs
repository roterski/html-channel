(ns decide.reserved
  "Reports page controls that use an id the kit reserves (CONVENTION, Controls):
  the kit and the server give those ids their own meaning, so a control using
  one doesn't save an answer. `status` is reserved for the Done button
  (a button with data-choice); the others for no control at all.
  Reported once the page settles, as kind \"reserved-id\", one error per id."
  (:require [decide.core :as core]))

(def reserved
  "id -> what the kit uses it for."
  {"deeper" "Deeper requests"
   "ask" "asks (decide.asks)"
   "sources" "the code-link settings recorded on Done"
   "hunks" "the diff hunk map recorded on Done"
   "moot" "the links that held at Done"
   "asks" "the asks still open at Done"})

(def settle-ms 1500)

(defn misused-ids
  "{id count} of the controls that use a reserved id, and of the `status` controls
  that aren't buttons with data-choice."
  []
  (frequencies
   (for [el (js/Array.from (js/document.querySelectorAll "[data-decision]"))
         :let [id (.. el -dataset -decision)]
         :when (or (get reserved id)
                   (and (= "status" id) (not (and (= "BUTTON" (.-tagName el)) (.hasAttribute el "data-choice")))))]
     id)))

(defn report-misused! [report!]
  (doseq [[id n] (js/Object.entries (misused-ids))]
    (report! "reserved-id"
             (str n " control(s) use data-decision=\"" id "\", which the kit reserves for "
                  (or (get reserved id) "the Done button") ", so they save no answer: give them another ID")
             id)))

(defn start!
  "Pre: decide.core has started. `report!` is (fn [kind message source])."
  [report!]
  (let [later #(js/setTimeout (fn [] (report-misused! report!)) settle-ms)]
    (if (= "complete" js/document.readyState) (later) (.addEventListener js/window "load" later))))
