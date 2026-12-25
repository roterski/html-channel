(ns decide.picks
  "Multi-choice questions (CONVENTION, Several answers): two or more checkboxes
  that share an ID, each with its own value, are one question. Its answer is the
  list of the ticked values, or nil when none is ticked; never an empty list.
  A checkbox alone on its ID isn't one: it answers true or false.

  On the question's data-question container:
    data-max=\"N\"   at N picks the unticked boxes stop taking ticks
    data-rank      the list is in the order the reader ticked, and each ticked
                   box shows its place; without it the list is in page order
  On a box:
    data-none      it and the other boxes clear each other; never counted or
                   blocked by data-max

  A box whose value is missing or repeated can't be told apart in the answer: it
  is disabled, and reported.

  Needs no other kit module, so decide.core can ask it what a tick means:
  `start!` is handed what it reads.")

;; ---- the question ----------------------------------------------------------------

(def box-sel "input[type=checkbox][data-decision]")

(defn boxes [id]
  (js/Array.from (js/document.querySelectorAll
                  (str "input[type=checkbox][data-decision=\"" (js/CSS.escape id) "\"]"))))

(defn multi?
  "True when question `id` is a multi-choice."
  [id]
  (> (count (boxes id)) 1))

(defn pick-box?
  "True when control `el` is a box of a multi-choice, not a yes/no checkbox."
  [el]
  (and (= "checkbox" (.-type el)) (multi? (.. el -dataset -decision))))

(defn value-of
  "The box's value attribute, or nil when it is missing or empty."
  [box]
  (not-empty (.getAttribute box "value")))

(defn none-box? [box] (.hasAttribute box "data-none"))

(defn unusable?
  "True for a box whose value is missing, or shared with another box of `bs`."
  [bs box]
  (let [v (value-of box)]
    (or (nil? v) (> (count (filter #(= v (value-of %)) bs)) 1))))

(defn container [id]
  (some #(.closest % (str "[data-question=\"" (js/CSS.escape id) "\"]")) (boxes id)))

(defn max-picks
  "The question's data-max as a number; nil without one, or when it isn't a whole number above 0."
  [id]
  (when-let [c (container id)]
    (let [s (.trim (or (.getAttribute c "data-max") ""))]
      (when (.test #"^[1-9][0-9]*$" s) (js/Number s)))))

(defn ranking? [id]
  (boolean (some-> (container id) (.hasAttribute "data-rank"))))

;; ---- the answer ------------------------------------------------------------------

(defn as-list
  "Answer `v` as a list of picks. A single choice's text counts as one pick, so
  an answer given before a revision made the question a multi-choice still shows."
  [v]
  (cond
    (array? v) v
    (and (string? v) (seq v)) [v]
    :else []))

(defn picked?
  "True when answer `v` picks `box`."
  [box v]
  (.includes (as-list v) (value-of box)))

(defn shown
  "The values of question `id`'s ticked boxes, in page order."
  [id]
  (vec (keep #(when (.-checked %) (value-of %)) (boxes id))))

(defn in-order
  "The ticked values as question `id`'s answer orders them: a ranking keeps the
  order of `held`, its answer so far, and puts new ticks last."
  [id held]
  (let [now (shown id)
        before (as-list held)]
    (if (ranking? id)
      (vec (concat (filter #(.includes now %) before)
                   (remove #(.includes before %) now)))
      now)))

(defn counted
  "How many ticked boxes count towards data-max: all but the none box."
  [id]
  (count (filter #(and (.-checked %) (not (none-box? %))) (boxes id))))

(defn take-change!
  "Takes the reader's change of `box`, whose question's answer was `held`:
  unticks what the change rules out, and returns {:answer list-or-nil}. nil, with
  the box unticked again, when it can't be ticked: it is unusable, or over the limit.
  Pre: `box` is a pick-box?, and already shows the change.
  Post: the boxes show exactly the returned answer."
  [box held]
  (let [id (.. box -dataset -decision)
        bs (boxes id)
        limit (max-picks id)]
    (if (and (.-checked box)
             (or (unusable? bs box)
                 (and limit (not (none-box? box)) (> (counted id) limit))))
      (do (set! (.-checked box) false) nil)
      (do (when (.-checked box)
            (doseq [b bs :when (and (not (identical? b box)) (or (none-box? box) (none-box? b)))]
              (set! (.-checked b) false)))
          (let [answer (in-order id held)]
            {:answer (when (seq answer) answer)})))))

;; ---- what the ticks alone don't show ---------------------------------------------

;; :answer-of   (fn [id]) -> the answer the page holds for `id`
;; :option-name (fn [id value]) -> the option as the reader sees it
(def state (atom nil))

(defn set-blocked!
  "Disables `box`, or enables it again if the kit disabled it."
  [box blocked?]
  (cond
    blocked? (when-not (.-disabled box)
               (set! (.-disabled box) true)
               (.setAttribute box "data-hc-blocked" ""))
    (.hasAttribute box "data-hc-blocked") (do (set! (.-disabled box) false)
                                              (.removeAttribute box "data-hc-blocked"))))

(defn show-place!
  "Shows `place` (1 for first) on a ranked box, and says it to screen readers; nil removes it.
  On the box, never in its label: the label's text is the option's name."
  [box place]
  (if place
    (do (.setAttribute box "data-hc-place" (str place))
        (.setAttribute box "aria-description" (str "ranked " place)))
    (when (.hasAttribute box "data-hc-place")
      (.removeAttribute box "data-hc-place")
      (.removeAttribute box "aria-description"))))

(defn limit-text [n limit]
  (cond
    (> n limit) (str n " picked, at most " limit)
    (= n limit) (str n " of " limit " picked. Untick one to pick another.")
    :else (str n " of " limit " picked")))

(defn ranking-text [id ranked]
  (if (empty? ranked)
    "Tick in order, first place first"
    (.join (into-array (map-indexed (fn [i v] (str (inc i) ". " ((:option-name @state) id v))) ranked)) ", ")))

(defn line-for
  "The line under question `id`'s options that says its count and ranking, made when missing."
  [id]
  (let [c (container id)]
    (or (.querySelector c (str ".hc-picks-line[data-hc-picks=\"" (js/CSS.escape id) "\"]"))
        (let [line (js/document.createElement "div")
              clear (.querySelector c (str "[data-clear=\"" (js/CSS.escape id) "\"]"))]
          (set! (.-className line) "hc-picks-line")
          (.setAttribute line "data-hc-picks" id)
          (.setAttribute line "role" "status")
          (if clear (.before clear line) (.append c line))
          line))))

(defn update-question! [id]
  (let [bs (boxes id)
        limit (max-picks id)
        ranking (ranking? id)
        n (counted id)
        none? (some #(and (.-checked %) (none-box? %)) bs)
        ranked (if (and ranking (not none?)) (in-order id ((:answer-of @state) id)) [])]
    (doseq [b bs]
      (set-blocked! b (or (unusable? bs b)
                          (and (some? limit) (>= n limit) (not (.-checked b)) (not (none-box? b)))))
      (let [i (if (.-checked b) (.indexOf ranked (value-of b)) -1)]
        (show-place! b (when (>= i 0) (inc i)))))
    (when (or limit ranking)
      (let [line (line-for id)
            text (if none? "" (.join (into-array (keep identity [(when ranking (ranking-text id ranked))
                                                                 (when limit (limit-text n limit))]))
                                     ". "))]
        (when (not= text (.-textContent line)) (set! (.-textContent line) text))))))

(defn ids
  "The IDs of the page's multi-choice questions."
  []
  (filter multi? (distinct (map #(.. % -dataset -decision)
                                (js/Array.from (js/document.querySelectorAll box-sel))))))

(defn update!
  "Shows every multi-choice's places, count and blocked boxes as its ticks are now."
  []
  (doseq [id (ids)] (update-question! id)))

;; ---- mistakes --------------------------------------------------------------------

(def settle-ms 1500)

(defn question-problems
  "[message] for multi-choice `id`."
  [id]
  (let [bs (boxes id)
        q (str "multi-choice \"" id "\"")
        valueless (count (remove value-of bs))
        repeated (distinct (keep #(when (and (value-of %) (unusable? bs %)) (value-of %)) bs))
        others (remove #(= "checkbox" (.-type %))
                       (js/Array.from (js/document.querySelectorAll (str "[data-decision=\"" (js/CSS.escape id) "\"]"))))
        c (container id)]
    (cond-> []
      (pos? valueless) (conj (str q ": " valueless " of its boxes have no value, so they're disabled: give every checkbox that shares an ID its own value"))
      (seq repeated) (conj (str q ": more than one box has the value \"" (.join (into-array repeated) "\", \"") "\", so they're disabled"))
      (seq others) (conj (str q ": another kind of control uses its ID too; give it an ID of its own"))
      (> (count (filter none-box? bs)) 1) (conj (str q ": more than one box is marked data-none"))
      (and c (.hasAttribute c "data-max") (nil? (max-picks id)))
      (conj (str q ": data-max=\"" (.getAttribute c "data-max") "\" isn't a whole number above 0, so there's no limit")))))

(defn stray-problems
  "[[id message]] for data-max, data-rank and data-none where no multi-choice reads them."
  []
  (concat
   (for [c (js/Array.from (js/document.querySelectorAll "[data-question][data-max], [data-question][data-rank]"))
         :let [id (.. c -dataset -question)]
         :when (not (multi? id))]
     [id (str "question \"" id "\" has data-max or data-rank, which only work on two or more checkboxes sharing the ID \"" id "\"")])
   (for [b (js/Array.from (js/document.querySelectorAll (str box-sel "[data-none]")))
         :let [id (.. b -dataset -decision)]
         :when (not (multi? id))]
     [id (str "checkbox \"" id "\" has data-none, which only works on two or more checkboxes sharing an ID")])))

(defn report-problems! [report!]
  (doseq [id (ids)
          message (question-problems id)]
    (report! "choice" message id))
  (doseq [[id message] (stray-problems)]
    (report! "choice" message id)))

(defn report-later!
  "Reports each mistake once the page settles, as kind \"choice\"."
  [report!]
  (let [later #(js/setTimeout (fn [] (report-problems! report!)) settle-ms)]
    (if (= "complete" js/document.readyState) (later) (.addEventListener js/window "load" later {:once true}))))

(defn start!
  "Shows the questions' state now and after every answer, and reports mistakes.
  `on-answers-shown!` is (fn [f]); `report!` is (fn [kind message source]).
  Pre: decide.core has started, so the boxes show any early answers."
  [{:keys [answer-of option-name on-answers-shown! report!]}]
  (reset! state {:answer-of answer-of :option-name option-name})
  (on-answers-shown! update!)
  (update!)
  (report-later! report!))
