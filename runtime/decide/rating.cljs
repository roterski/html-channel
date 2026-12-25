(ns decide.rating
  "Ratings: several items on one scale (CONVENTION, Several answers).

    <table data-rate=\"findings\" data-scale=\"must should skip\">
      <tr data-item=\"f1\"><td>Crash on empty input</td></tr>
    </table>

  Each data-item gets one button per scale value, a Clear button and a note, saved
  as single choices of their own, ID.KEY and ID.KEY-note, as a diff's hunks are. A
  table row gets them in a cell of its own, and the table's other rows an empty
  one; any other element gets them at its end.

  The controls sit in a data-question=\"ID.KEY\" element, named after the item, so
  links (decide.moot) and folds (decide.asks) find each item as a question.
  They are kept over a morph (data-hc-kit), with what the reader was typing in a
  note; `render!` then rebuilds those that no longer fit their item.

  A rating that can't be answered as written renders without controls, and is an
  error of kind \"choice\"."
  (:require [decide.choice-controls :refer [choice-controls]]
            [decide.core :as core]))

(defn rating-el [id]
  (js/document.querySelector (str "[data-rate=\"" (js/CSS.escape id) "\"]")))

(defn rating-of
  "The rating whose item `id` answers for: \"findings\" for \"findings.f1\", when
  the page has that rating; else nil."
  [id]
  (let [i (.lastIndexOf id ".")]
    (when (pos? i)
      (let [rating (subs id 0 i)]
        (when (rating-el rating) rating)))))

(defn item-controls?
  "True for the element holding one item's controls."
  [el]
  (.contains (.-classList el) "hc-rate-controls"))

(defn words [s] (vec (.filter (.split (.trim (or s "")) #"\s+") #(pos? (.-length %)))))

(defn items [el]
  (vec (filter #(identical? el (.closest % "[data-rate]"))
               (js/Array.from (.querySelectorAll el "[data-item]")))))

(defn key-of [item] (.getAttribute item "data-item"))

(defn row? [el] (= "TR" (.-tagName el)))

(defn kit-node? [n] (and (= 1 (.-nodeType n)) (.hasAttribute n "data-hc-kit")))

(defn item-name
  "The item as the reader sees it: a row's first cell, else the element's own text."
  [item]
  (let [nodes (remove kit-node? (js/Array.from (.-childNodes (if (row? item) (or (aget (.-cells item) 0) item) item))))
        text (.join (into-array (map #(.-textContent %) nodes)) "")]
    (.join (into-array (words text)) " ")))

;; ---- mistakes --------------------------------------------------------------------

(defn repeated [xs] (distinct (filter (fn [x] (> (count (filter #(= x %) xs)) 1)) xs)))

(defn listed [xs] (str "\"" (.join (into-array xs) "\", \"") "\""))

(defn problem
  "Why rating `el` can't be answered as written, or nil."
  [el]
  (let [id (.trim (.getAttribute el "data-rate"))
        q (js/CSS.escape id)
        scale (words (.getAttribute el "data-scale"))
        ks (map key-of (items el))
        malformed (remove #(and (.test #"^[a-z0-9-]+$" %) (not (.test #"-note$" %))) ks)]
    (cond
      (empty? id) "a data-rate has no ID"
      (> (.-length (js/document.querySelectorAll (str "[data-rate=\"" q "\"], [data-diff=\"" q "\"], [data-decision=\"" q "\"]"))) 1)
      "its ID is also used by another rating, diff or control"
      (nil? (.closest el (str "[data-question=\"" q "\"]")))
      (str "it sits in no data-question=\"" id "\" container, so its answers couldn't be kept over a revision")
      (< (count scale) 2) "data-scale needs two or more values, separated by spaces"
      (seq (repeated scale)) (str "data-scale repeats " (listed (repeated scale)))
      (empty? ks) "nothing in it has a data-item"
      (seq malformed) (str "data-item " (listed malformed) " must match [a-z0-9-]+ and not end in -note")
      (seq (repeated ks)) (str "data-item repeats " (listed (repeated ks))))))

;; ---- rendering -------------------------------------------------------------------

(defn drop-controls!
  "Removes what the kit added in rating `el`, except the nodes in `keep` (a js/Set)."
  [el keep]
  (doseq [n (js/Array.from (.querySelectorAll el "[data-hc-kit]"))
          :when (not (.has keep n))]
    (.remove n)))

(defn holder-of
  "The kit's node directly inside `item`, or nil."
  [item]
  (some #(when (kit-node? %) %) (js/Array.from (.-children item))))

(defn fits?
  "True when `holder`, kept over a morph, holds the controls of item `id` on `scale`."
  [holder id scale]
  (let [c (when holder (.querySelector holder ".hc-rate-controls"))]
    (and (some? c)
         (= id (.. c -dataset -question))
         (= (.join scale " ") (.join (.map (js/Array.from (.querySelectorAll c "[data-choice]")) #(.. % -dataset -choice)) " ")))))

(defn new-holder
  "The node holding item `id`'s controls: a cell for a row, else a div."
  [item id scale]
  (let [holder (js/document.createElement (if (row? item) "td" "div"))
        controls (choice-controls id scale)]
    (.setAttribute holder "data-hc-kit" "")
    (.add (.-classList holder) "hc-rate-cell")
    (.add (.-classList controls) "hc-rate-controls")
    (.setAttribute controls "data-question" id)
    (.setAttribute controls "role" "group")
    (.append holder controls)
    holder))

(defn add-empty-cells!
  "Gives the rows of table `el` that aren't items an empty last cell, so columns line up."
  [el]
  (when (= "TABLE" (.-tagName el))
    (doseq [r (js/Array.from (.-rows el))
            :when (and (not (.hasAttribute r "data-item")) (nil? (holder-of r)))]
      (let [c (js/document.createElement "td")]
        (.setAttribute c "data-hc-kit" "")
        (.append r c)))))

(defn render-rating!
  "Gives every item of rating `el` its controls, keeping those that still fit it.
  Pre: `el` has no problem."
  [el]
  (let [rating (.trim (.getAttribute el "data-rate"))
        scale (words (.getAttribute el "data-scale"))
        kept (js/Set.)]
    (doseq [item (items el)
            :let [id (str rating "." (key-of item))
                  holder (holder-of item)]
            :when (fits? holder id scale)]
      (.add kept holder))
    (drop-controls! el kept)
    (doseq [item (items el)
            :let [id (str rating "." (key-of item))]]
      (when-not (holder-of item)
        (let [holder (new-holder item id scale)]
          (.append item holder)
          (core/restore-within! holder)))
      (.append item (holder-of item))           ; last again, after what a morph added
      (let [controls (.querySelector item ".hc-rate-controls")]
        (.setAttribute controls "aria-label" (item-name item))
        ;; a morph keeps the controls with their fold, which decide.asks then makes anew
        (doseq [n (js/Array.from (.querySelectorAll controls ".hc-ask-bar, .hc-ask"))] (.remove n))))
    (add-empty-cells! el)))

(defn render!
  "Renders the page's ratings, and again after a morph, keeping the controls that
  still fit. `report!` is (fn [kind message source]). Pre: decide.core has started."
  [report!]
  (doseq [el (js/Array.from (js/document.querySelectorAll "[data-rate]"))]
    (if-let [p (problem el)]
      (let [id (.getAttribute el "data-rate")]
        (drop-controls! el (js/Set.))
        (report! "choice" (str "rating \"" id "\": " p) id))
      (render-rating! el))))
