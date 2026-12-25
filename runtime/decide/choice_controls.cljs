(ns decide.choice-controls
  "The controls the kit writes for one item of a block that asks the same choice
  about each of its items: a diff's hunks (decide.diff), a rating's items (decide.rating).")

(defn choice-label [choice] (str (.toUpperCase (subs choice 0 1)) (subs choice 1)))

(defn button [attrs text]
  (let [b (js/document.createElement "button")]
    (set! (.-type b) "button")
    (doseq [[k v] (js/Object.entries attrs)] (.setAttribute b k v))
    (set! (.-textContent b) text)
    b))

(defn choice-controls
  "One button per choice, a Clear button and a note field, for answers `id` and `id`-note."
  [id choices]
  (let [d (js/document.createElement "div")
        note (js/document.createElement "textarea")]
    (set! (.-className d) "hc-item-choice")
    (doseq [c choices]
      (.append d (button {"data-decision" id "data-choice" c} (choice-label c))))
    (.append d (button {"data-clear" id "class" "hc-item-clear"} "Clear"))
    (.setAttribute note "rows" "2")
    (.setAttribute note "data-decision" (str id "-note"))
    (.setAttribute note "placeholder" "Another answer, or a comment")
    (.append d note)
    d))
