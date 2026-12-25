(ns decide.bindings
  "Kit attributes that show answers and follow them, without page script
  (CONVENTION, Kit attributes). TERMS is moot's grammar: ID=VALUE, ID=V1|V2,
  ID= for unanswered, separated by spaces, holding when any term holds.
    data-show-when=\"TERMS\"            the element shows while TERMS hold, else is hidden by
                                      the kit class hc-hidden-by-answer, not the hidden
                                      attribute, which the depth switch (decide.tiers) uses
    data-class-when=\"TERMS : CLASS…\"  the classes are on the element while TERMS hold
    data-text-of=\"ID\"                 the element's text is the answer as the reader sees
                                      it: a chosen option's label, a multi-choice's labels,
                                      a field's text, a ticked checkbox's label; empty while unanswered or unticked
    data-sum=\"ID …\"                   the element's text is the sum of the chosen options'
                                      data-value and the fields' numbers; others count 0
  They are evaluated in the browser, offline copies included, after every
  recorded or restored answer (decide.core/on-answers-shown!), so also after a
  morph, which puts their elements back as the agent wrote them.

  Also checks data-live=\"ID …\" (CONVENTION, Live regions): its IDs must be
  answered by a control.
  Problems, once the page settles: a malformed attribute is an error of kind
  attr, a binding or a live region naming an ID no control answers one of kind
  attr or live; each once per element and cause."
  (:require [decide.core :as core]
            [decide.moot :as moot]
            [decide.picks :as picks]))

(def selector "[data-show-when], [data-class-when], [data-text-of], [data-sum]")

(def settle-ms
  "How long after load (or a morph) page markup gets before problems are reported."
  1500)

(defn words [s] (vec (.filter (.split (.trim (or s "")) #"\s+") #(pos? (.-length %)))))

(defn parse-class-when
  "{:terms :classes} for a data-class-when value, or {:error message}."
  [v]
  (let [i (.search v #"\s:\s")]
    (if (neg? i)
      {:error "has no \" : \" between its terms and its classes"}
      (let [{:keys [terms error]} (moot/parse-terms (subs v 0 i))
            classes (words (subs v (+ i 3)))]
        (cond
          error {:error error}
          (empty? classes) {:error "names no class after its \":\""}
          :else {:terms terms :classes classes})))))

(defn holds? [terms] (some #(moot/term-holds? % (moot/answer-values (:id %))) terms))

(defn option-value
  "The number a chosen option or a field adds to a sum: data-value on a chosen
  button, a checked radio or checkbox (on the control or its label), the number
  in a field; nil when it adds nothing."
  [el]
  (let [chosen? (cond
                  (= "BUTTON" (.-tagName el)) (.contains (.-classList el) "chosen")
                  (or (= "radio" (.-type el)) (= "checkbox" (.-type el))) (.-checked el)
                  :else nil)
        raw (if (some? chosen?)
              (when chosen? (or (.getAttribute el "data-value")
                                (some-> (.closest el "label") (.getAttribute "data-value"))))
              (.-value el))
        n (when (and raw (seq (.trim raw))) (js/Number raw))]
    (when (and (some? n) (js/Number.isFinite n)) n)))

(defn sum-of [ids]
  (let [n (reduce + 0 (keep option-value (mapcat moot/controls ids)))]
    (str (/ (js/Math.round (* n 100)) 100))))

(def hidden-class "hc-hidden-by-answer")

(defn text-of-answer
  "Answer `id` as the reader sees it: a ticked checkbox's label (empty unticked,
  or with no label), a multi-choice's labels, numbered for a ranking, an option's
  label, a field's text; empty while unanswered."
  [id]
  (if (picks/multi? id)
    (let [labels (map #(moot/answer-label id %) (picks/in-order id (:value (get @core/answers id))))]
      (.join (into-array (if (picks/ranking? id)
                           (map-indexed (fn [i l] (str (inc i) ". " l)) labels)
                           labels))
             ", "))
    (if-let [box (some #(when (= "checkbox" (.-type %)) %) (moot/controls id))]
      (let [label (moot/radio-label box)]
        (if (and (.-checked box) (not= label box)) (moot/text-of label) ""))
      (let [v (moot/answer-of id)]
        (if (= "" v) "" (moot/answer-label id v))))))

(defn update!
  "Shows every binding's answer now."
  []
  (doseq [el (js/Array.from (js/document.querySelectorAll selector))]
    (when-let [w (.getAttribute el "data-show-when")]
      (let [{:keys [terms]} (moot/parse-terms w)]
        (when terms (.toggle (.-classList el) hidden-class (not (holds? terms))))))
    (when-let [w (.getAttribute el "data-class-when")]
      (let [{:keys [terms classes]} (parse-class-when w)]
        (when terms
          (let [on? (boolean (holds? terms))]
            (doseq [c classes] (.toggle (.-classList el) c on?))))))
    (when-let [id (some-> (.getAttribute el "data-text-of") .trim not-empty)]
      (let [t (text-of-answer id)]
        (when (not= t (.-textContent el)) (set! (.-textContent el) t))))
    (when-let [ids (not-empty (words (.getAttribute el "data-sum")))]
      (let [t (sum-of ids)]
        (when (not= t (.-textContent el)) (set! (.-textContent el) t))))))

;; ---- problems -------------------------------------------------------------------------

(defn answered? [id] (pos? (.-length (core/els-for id))))

(defn unanswered-ids [ids] (vec (remove answered? ids)))

(defn problems
  "[[kind message]] for element `el`'s attributes."
  [el]
  (let [where (fn [attr] (str attr "=\"" (.getAttribute el attr) "\""))
        missing (fn [kind attr ids]
                  (for [id (unanswered-ids ids)]
                    [kind (str (where attr) " names \"" id "\", which no data-decision control answers")]))]
    (concat
     (when (.hasAttribute el "data-show-when")
       (let [{:keys [terms error]} (moot/parse-terms (.getAttribute el "data-show-when"))]
         (if error [["attr" (str (where "data-show-when") ": " error)]] (missing "attr" "data-show-when" (map :id terms)))))
     (when (.hasAttribute el "data-class-when")
       (let [{:keys [terms error]} (parse-class-when (.getAttribute el "data-class-when"))]
         (if error [["attr" (str (where "data-class-when") " " error)]] (missing "attr" "data-class-when" (map :id terms)))))
     (when (.hasAttribute el "data-text-of")
       (let [id (.trim (.getAttribute el "data-text-of"))]
         (if (empty? id) [["attr" "data-text-of names no ID"]] (missing "attr" "data-text-of" [id]))))
     (when (.hasAttribute el "data-sum")
       (let [ids (words (.getAttribute el "data-sum"))]
         (if (empty? ids) [["attr" "data-sum names no ID"]] (missing "attr" "data-sum" ids))))
     (when (.hasAttribute el "data-live")
       (let [ids (words (.getAttribute el "data-live"))]
         (if (empty? ids) [["live" "data-live names no ID"]] (missing "live" "data-live" ids)))))))

(defn report-problems!
  "Reports every binding's and live region's problems. `report!` is (fn [kind message source])."
  [report!]
  (doseq [el (js/Array.from (js/document.querySelectorAll (str selector ", [data-live]")))
          [kind message] (problems el)]
    (report! kind message kind)))

(defn report-later! [report!]
  (let [later #(js/setTimeout (fn [] (report-problems! report!)) settle-ms)]
    (if (= "complete" js/document.readyState) (later) (.addEventListener js/window "load" later {:once true}))))

(defn after-morph!
  "Reports the morphed page's problems once it settles: its markup is new. The
  bindings themselves follow the restore that comes with the morph."
  [report!]
  (report-later! report!))

(defn start!
  "Shows the bindings now and after every answer, and reports problems once the
  page settles. `report!` is (fn [kind message source]).
  Pre: decide.core has started."
  [report!]
  (core/on-answers-shown! update!)
  (update!)
  (report-later! report!))
