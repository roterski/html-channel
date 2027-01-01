(ns decide.interview
  "A questions page (QUESTIONS.md): asks questions that depend on each other, one after another.

  The questions are data next to the page (html-channel.questions). path-dependent decides which one comes next,
  so nothing here waits for the server or the agent. The page grows downwards: an answered or skipped
  question shrinks to a line where it stood, and the next one opens at the bottom.
  Change on a line opens that question again in its place.

  One truth: decide.core/answers. An answer there carries the wording it was given to, and a skip is a null
  answer marked :skipped; the visit is always the one those give (`sync-visit!`), so a reload, or answers
  claimed from a closed tab, show the same page. Drafts, what was typed and not yet answered, are kept
  while the page is open.

  Contract
    Pre:  the page's body has one [data-interview] element, empty.
    Invariants:
    - at most one question is open, the visit's :shown;
    - an addition never redraws the open question, moves it, or takes the focus;
    - a question's :place is fixed when it opens; one that is asked again opens at the bottom;
    - a question that has opened has a \"more…\" fold (decide.asks) for itself and for each of its options,
      also while its options aren't drawn. Drawing it again moves an option's fold, and never makes it anew,
      so its thread and what is being typed in it stay.

  During a headless check (?_check) every question is drawn open, with its evidence, whatever its condition."
  (:require [clojure.string :as str]
            [decide.asks :as asks]
            [decide.core :as core]
            [path-dependent.engine :as engine]
            [path-dependent.types :as types]
            [path-dependent.visit :as visit]))

;; :visit       path-dependent's visit
;; :version     how many times questions were sent, this page's count
;; :confidence  whether to ask how sure the reader is of each answer
;; :places      question id -> its place among the opened ones, from 1
;; :drafts      question id -> an entry typed and not yet answered
;; :attendance  what the last poll said of the agent (html-channel.attendance)
(def state (atom {:visit nil :version 0 :confidence false :places {} :drafts {} :attendance nil}))

(def rescan-block! (atom nil))

;; question id -> {:section el :body el :undrawn el :evidence el :drawn what the body shows now}
;; :undrawn holds the folds of the question's options while its card isn't drawn
(def sections (js/Map.))

(defn host [] (js/document.querySelector "[data-interview]"))

(defn checking? [] (some? (.get (js/URLSearchParams. js/location.search) "_check")))

;; ---- questions as data ------------------------------------------------------------------

(defn from-json
  "The lib's data from html-channel.questions/for-browser's JSON: {$set […]} is a set."
  [x]
  (cond
    (array? x) (mapv from-json x)
    (and (some? x) (= "object" (js/typeof x)))
    (if (js/Array.isArray (aget x "$set"))
      (set (aget x "$set"))
      (reduce (fn [m [k v]] (assoc m k (from-json v))) {} (js/Object.entries x)))
    :else x))

(defn questions [] (get-in @state [:visit :structure :questions]))

(defn question-by-id [id] (some #(when (= id (:id %)) %) (questions)))

(defn option-mark
  "As html-channel.send-questions/option-mark, which tells the agent the same marks."
  [i]
  (if (< i 26)
    (js/String.fromCharCode (+ 65 i))
    (str (option-mark (dec (js/Math.floor (/ i 26)))) (js/String.fromCharCode (+ 65 (mod i 26))))))

(defn option-name
  "\"2A, Redis\": how option `id` of `question` reads, with `wording`, the question's now."
  [question wording id]
  (let [i (.findIndex (:options question) #(= id (:id %)))]
    (str (:number question) (option-mark i) ", " (:label (nth (:options wording) i)))))

;; ---- the options' folds -------------------------------------------------------------------

(defn option-anchor [question option-id] (str (:id question) "=" option-id))

(defn place-option-fold!
  "Puts the fold of an option in its `choice`: the toggle after its `control`, the panel last. Opens it when it
  holds an answer the reader hasn't seen."
  [choice control question wording option-id]
  (let [anchor (option-anchor question option-id)
        {:keys [toggle panel]} (asks/named-fold! anchor (option-name question wording option-id))]
    (.after control toggle)
    (.append choice panel)
    (when (:unseen? (asks/answers-in anchor)) (asks/set-open! anchor true))))

(defn put-option-folds-away!
  "Takes the folds of the question's options out of its body, before the body is drawn anew."
  [question wording]
  (let [{:keys [undrawn]} (.get sections (:id question))]
    (doseq [{option-id :id} (:options question)]
      (let [{:keys [toggle panel]} (asks/named-fold! (option-anchor question option-id)
                                                     (option-name question wording option-id))]
        (.append undrawn toggle panel)))))

(defn draw-option-replies!
  "Says on the line of question `id`, if it has one, which of its options have replies, and whether any is new."
  [id]
  (when-let [said (some-> (.get sections id) :body (.querySelector ".hc-iv-replies"))]
    (let [question (question-by-id id)
          replied (filter #(pos? (:answers (asks/answers-in (option-anchor question (:id %))))) (:options question))]
      (set! (.-textContent said)
            (if (seq replied)
              (str "Reply about " (str/join "; " (map #(.get asks/labels (option-anchor question (:id %))) replied)))
              ""))
      (.toggle (.-classList said) "hc-ask-unseen"
               (boolean (some #(:unseen? (asks/answers-in (option-anchor question (:id %)))) replied))))))

;; ---- the visit --------------------------------------------------------------------------------

(defn saved-answers
  "What a visit to `structure` holds, from `kept`, entries by id as decide.core/answers has them."
  [structure kept]
  (reduce (fn [saved {:keys [id]}]
            (let [{:keys [value wording skipped]} (or (get kept id) {})]
              (cond
                (nil? wording) saved
                skipped        (assoc-in saved [:skipped id] wording)
                (nil? value)   saved
                :else          (-> saved (assoc-in [:answers id] value) (assoc-in [:wordings id] wording)))))
          {:answers {} :wordings {} :skipped {}}
          (:questions structure)))

(defn held [visit] (select-keys visit [:answers :wordings :skipped]))

(defn standing
  "\"answered\", \"skipped\", or nil when the reader isn't done with question `id`. Pre: it applies."
  [id]
  (let [{:keys [skipped structure] :as v} (:visit @state)
        answers (visit/standing-answers v)]
    (cond
      (contains? answers id) "answered"
      (and (contains? skipped id) (= (get skipped id) (engine/wording structure answers id))) "skipped")))

(defn applicable []
  (let [v (:visit @state)]
    (:applicable (engine/path (:structure v) (visit/standing-answers v)))))

(defn next-place [] (inc (reduce max 0 (js/Object.values (:places @state)))))

(defn show-visit!
  "Makes `v` the page's visit: a question that opens unanswered gets the next place, and its draft back."
  [v]
  (let [shown (:shown v)
        before (get-in @state [:visit :shown])]
    (swap! state assoc :visit v)
    (when (and (not= :end shown) (not= before shown) (nil? (standing shown)))
      (swap! state assoc-in [:places shown] (next-place))
      (let [draft (get (:drafts @state) shown)]
        (when (some? draft)
          (swap! state update :visit visit/enter draft)
          (swap! state update :drafts dissoc shown))))))

(defn sync-visit!
  "Brings the visit in line with decide.core/answers, when they changed other than by this page's own steps."
  []
  (let [{v :visit places :places} @state
        saved (saved-answers (:structure v) @core/answers)]
    (when-not (= saved (held v))
      (doseq [{:keys [id]} (:questions (:structure v))
              :let [place (:place (get @core/answers id))]
              :when (and place (nil? (get places id)))]
        (swap! state assoc-in [:places id] place))
      (show-visit! (visit/resume (:structure v) saved)))))

;; ---- outcomes, for the agent at Done --------------------------------------------------------------

(defn outcomes
  "{question-id \"answered\"|\"skipped\"|\"not-reached\"|\"not-asked\"}.
  not-asked: its condition doesn't hold, or can't once every question that applies was answered or skipped."
  []
  (let [v (:visit @state)
        {:keys [structure]} v
        {:keys [effective]} (engine/path structure (visit/standing-answers v))
        applies (set (applicable))
        end? (every? standing applies)]
    (reduce (fn [m {guard :when id :id}]
              (assoc m id (cond
                            (contains? applies id) (or (standing id) "not-reached")
                            (or end? (and (some? guard) (false? (engine/evaluate structure effective guard)))) "not-asked"
                            :else "not-reached")))
            {} (:questions structure))))

(defn moot-report
  "The questions not asked, as decide.moot reports what a link made moot."
  []
  (let [not-asked (filter #(= "not-asked" (second %)) (js/Object.entries (outcomes)))]
    (when (seq not-asked)
      (reduce (fn [m [id]] (assoc m id {:when "" :reason "its condition didn't hold"})) {} not-asked))))

;; ---- drawing ------------------------------------------------------------------------------------

(def el! asks/el!)

(defn button! [cls text on-click]
  (let [b (el! "button" {"type" "button" "class" cls} text)]
    (.addEventListener b "click" on-click)
    b))

(defn html-block! [cls html]
  (el! "div" {"class" cls} (asks/parse-html html)))

(defn kept-value [id] (:value (get @core/answers id)))

(defn note-id [id] (str id "-note"))

(defn note-of [id]
  (let [note (kept-value (note-id id))]
    (when (and (string? note) (seq (.trim note))) note)))

(defn raw-wording
  "For a check, where no answer completes a text: the first variant, its placeholders as written."
  [question]
  (let [raw #(if (string? %) % (nth % 2))]
    {:text (raw (:text question))
     :options (mapv (fn [o] {:id (:id o) :label (raw (:label o))}) (or (:options question) []))}))

(defn wording-of [question]
  (let [v (:visit @state)]
    (or (engine/wording (:structure v) (visit/standing-answers v) (:id question))
        (raw-wording question))))

(defn number! [question] (el! "span" {"class" "hc-iv-number"} (str (:number question) ".")))

(defn answer-text
  "How the reader's answer to `question` reads on its line."
  [question wording value]
  (case (:type question)
    "single-choice" (option-name question wording value)
    "multi-choice"  (if (empty? value) "None of them" (str/join "; " (map #(option-name question wording %) value)))
    "range"         (types/plain-decimal value)
    value))

(declare draw! settle! change! answer-now!)

(defn confidence-row!
  "Asks how sure the reader is of the answer, as ordinary kit buttons on ID-confidence."
  [id]
  (let [decision (str id "-confidence")
        row (el! "span" {"class" "hc-iv-confidence" "data-ask" "off" "role" "group" "aria-label" "How sure are you?"}
                 "How sure? ")]
    (doseq [level ["high" "medium" "low"]]
      (let [b (el! "button" {"type" "button" "data-decision" decision "data-choice" level} level)]
        (.toggle (.-classList b) "chosen" (= level (kept-value decision)))
        (.append row b)))
    row))

(defn line!
  "An answered or skipped question, as one line."
  [{:keys [id] :as question} wording outcome]
  (let [note (note-of id)
        skipped? (= "skipped" outcome)]
    (el! "div" {"class" "hc-iv-line"}
         (el! "span" {"class" "hc-iv-asked"} (number! question) " " (:text wording))
         (el! "span" {"class" (str "hc-iv-answer" (when skipped? " hc-iv-skipped"))}
              (cond
                (not skipped?) (answer-text question wording (get-in @state [:visit :answers id]))
                note           "Answered in a note"
                :else          "Skipped"))
         (when note (el! "span" {"class" "hc-iv-said"} (str "“" note "”")))
         (el! "span" {"class" "hc-iv-replies"})
         (when (and (:confidence @state) (not skipped?)) (confidence-row! id))
         (button! "hc-iv-change" "Change" (fn [_] (change! id))))))

(defn option-buttons! [question wording entry]
  (let [group (el! "div" {"class" "hc-iv-options" "role" "group" "aria-label" (:text wording)})]
    (doseq [[i {:keys [id detail recommended]}] (map-indexed vector (:options question))]
      (let [b (button! "hc-iv-option" (option-name question wording id) (fn [_] (answer-now! id)))]
        (.setAttribute b "aria-pressed" (str (= id entry)))
        (when recommended (.append b (el! "span" {"class" "hc-iv-recommended"} " (recommended)")))
        (let [choice (el! "div" {"class" "hc-iv-choice"} b (when detail (html-block! "hc-iv-detail" detail)))]
          (place-option-fold! choice b question wording id)
          (.append group choice))))
    group))

(defn tick-boxes! [question wording entry]
  (let [group (el! "div" {"class" "hc-iv-options" "role" "group" "aria-label" (:text wording)})
        most (or (:max question) (count (:options question)))
        boxes []
        limit! (fn []
                 (let [full? (>= (count (filter #(.-checked %) boxes)) most)]
                   (doseq [b boxes] (set! (.-disabled b) (and full? (not (.-checked b)))))))]
    (doseq [{:keys [id detail recommended]} (:options question)]
      (let [box (el! "input" {"type" "checkbox" "value" id})
            label (el! "label" {} box " " (option-name question wording id)
                       (when recommended (el! "span" {"class" "hc-iv-recommended"} " (recommended)")))
            choice (el! "div" {"class" "hc-iv-choice"} label (when detail (html-block! "hc-iv-detail" detail)))]
        (set! (.-checked box) (contains? (or entry (set [])) id))
        (.addEventListener box "change"
                           (fn [_]
                             (let [ticked (set (map #(.-value %) (filter #(.-checked %) boxes)))]
                               (swap! state update :visit visit/enter ticked)
                               (limit!))))
        (.push boxes box)
        (place-option-fold! choice label question wording id)
        (.append group choice)))
    (limit!)
    group))

(defn typed-field! [question wording entry]
  (let [number? (= "range" (:type question))
        field (el! (if number? "input" "textarea")
                   (merge {"class" "hc-iv-field" "aria-label" (:text wording)}
                          (if number? {"type" "text" "inputmode" "decimal" "autocomplete" "off"} {"rows" "3"})))]
    (set! (.-value field) (or entry ""))
    (.addEventListener field "input" (fn [_] (swap! state update :visit visit/enter (.-value field))))
    (when number?
      (.addEventListener field "keydown" (fn [e] (when (= "Enter" (.-key e)) (settle! "answer")))))
    field))

(defn card!
  "The open question."
  [{:keys [id type evidence] :as question} wording]
  (let [entry (get-in @state [:visit :entry])
        outcome (when-not (checking?) (standing id))
        choice? (= "single-choice" type)
        note (el! "textarea" {"class" "hc-iv-note" "rows" "2" "data-decision" (note-id id)
                              "placeholder" "Note, or an answer in your own words"
                              "aria-label" "Note, or an answer in your own words"})
        skip (button! "hc-iv-skip" "Skip" (fn [_] (settle! "skip")))
        name-skip! (fn [] (set! (.-textContent skip) (if (seq (.trim (.-value note))) "Answer with the note only" "Skip")))
        section (.get sections id)
        hint (when-not choice? (visit/hint {:shown id :structure {:questions [question]}
                                            :inputs (get-in @state [:visit :inputs])}))]
    (set! (.-value note) (or (kept-value (note-id id)) ""))
    (name-skip!)
    (.addEventListener note "input" name-skip!)
    ;; kept once drawn: a diagram or a diff isn't drawn again each time its question opens
    (when (and evidence (nil? (:evidence section)))
      (set! (.-evidence section) (html-block! "hc-iv-evidence" evidence)))
    (el! "div" {"class" "hc-iv-card"}
         (el! "h2" {"tabindex" "-1"} (number! question) " " (:text wording))
         (:evidence section)
         (case type
           "single-choice" (option-buttons! question wording entry)
           "multi-choice"  (tick-boxes! question wording entry)
           (typed-field! question wording entry))
         (when hint (el! "p" {"class" "hc-iv-hint"} hint))
         (el! "p" {"class" "hc-iv-problem" "role" "alert"})
         note
         (el! "div" {"class" "hc-iv-actions"}
              (when-not choice? (button! "hc-iv-next" (if outcome "Save" "Next") (fn [_] (settle! "answer"))))
              skip
              (button! "hc-iv-clear" "Clear" (fn [_] (settle! "clear")))
              (when outcome (button! "hc-iv-keep" "Leave it as it was" (fn [_] (settle! "keep"))))))))

(defn section-for!
  "The section of question `id`, made and put in its place on first use."
  [id]
  (or (.get sections id)
      (let [body (el! "div" {"class" "hc-iv-body"})
            undrawn (el! "div" {"hidden" ""})
            section (el! "section" {"data-question" id "class" "hc-iv-question"} body undrawn)]
        (.append (host) section)
        (.set sections id {:section section :body body :undrawn undrawn :evidence nil :drawn nil})
        (asks/add-folds-within! section)
        (.get sections id))))

(defn arrange!
  "Puts the sections in the order of their places, moving none that stands right already."
  []
  (let [places (:places @state)
        ordered (.sort (js/Array.from (.keys sections)) (fn [a b] (- (or (get places a) 0) (or (get places b) 0))))]
    (reduce (fn [before id]
              (let [{:keys [section]} (.get sections id)]
                (when-not (identical? before (.-previousElementSibling section))
                  (if before (.after before section) (.prepend (host) section)))
                section))
            nil ordered)))

(defn draw-section!
  "Shows question `id` as its card, its line or not at all (`form`), redrawing only what changed.
  True when its card opened now."
  [id form]
  (let [question (question-by-id id)
        {:keys [section body drawn]} (section-for! id)
        wording (wording-of question)
        ;; what the body depends on; an open card also changes under the reader's hands, which isn't a redraw
        depends (js/JSON.stringify
                 (case form
                   "hidden" [form]
                   "card"   [form wording]
                   [form wording (get-in @state [:visit :answers id]) (note-of id)]))]
    (set! (.-hidden section) (= "hidden" form))
    (when (not= depends drawn)
      (set! (.-drawn (.get sections id)) depends)
      (asks/named-fold! id (str (:number question) ". " (:text wording)))
      (put-option-folds-away! question wording)
      (.replaceChildren body)
      (case form
        "hidden" nil
        "card"   (do (.append body (card! question wording))
                     (.catch (@rescan-block! body)
                             (fn [e] (core/report-error! "questions" (str "question " id ": its evidence didn't draw: " (.-message e)) nil))))
        (do (.append body (line! question wording form))
            (draw-option-replies! id)))
      (= "card" form))))

;; an answer usually reaches the server at once: a mark for every one of them would only flicker
(def pending-after-ms 1000)

(defn show-pending!
  "Marks the lines whose answer the server hasn't confirmed for `pending-after-ms`. Called on a timer."
  []
  (let [late? (fn [{:keys [at]}] (> (- (js/Date.now) (js/Date.parse at)) pending-after-ms))
        queued (set (map :id (filter late? (:queue @core/state))))]
    (doseq [[id {:keys [section]}] (js/Array.from (.entries sections))]
      (.toggle (.-classList section) "hc-iv-pending" (contains? queued id)))))

(defn duration [ms]
  (let [s (js/Math.round (/ ms 1000))]
    (if (< s 60) (str s " s") (str (js/Math.floor (/ s 60)) " min " (mod s 60) " s"))))

(defn status-parts
  "[what is said once, what counts up]: how far the reader is, and what the agent does."
  []
  (let [{:keys [attendance visit]} @state
        found (frequencies (keep standing (applicable)))
        answered (or (get found "answered") 0)
        skipped (or (get found "skipped") 0)
        end? (= :end (:shown visit))
        working? (= "working" (:state attendance))
        counted (str answered " answered" (when (pos? skipped) (str ", " skipped " skipped")) ". ")]
    (cond
      (= "done" (kept-value "status")) [(str counted "Done: the agent has your answers.") nil]
      working? [(str counted (if end?
                               "No more questions for now. The agent is working on your answers and may add some, which open here by themselves: wait, or click Done to finish."
                               "The agent is working on your answers."))
                (duration (:for_ms attendance))]
      (= "away" (:state attendance)) [(str counted (when end? "That was the last question: click Done to finish. ")
                                           "No agent is listening right now. Your answers are saved for it.") nil]
      end? [(str counted "That was the last question: click Done to finish.") nil]
      :else [counted nil])))

(defn status-line! []
  (or (js/document.querySelector ".hc-iv-status")
      (let [p (el! "p" {"class" "hc-iv-status"}
                   (el! "span" {"class" "hc-iv-status-text" "aria-live" "polite"})
                   (el! "span" {"class" "hc-iv-status-time"}))]
        (.after (host) p)
        p)))

(defn draw-status! []
  (let [[text time] (status-parts)
        line (status-line!)
        said (.querySelector line ".hc-iv-status-text")]
    ;; set only when it changes, so a screen reader says it once
    (when (not= text (.-textContent said)) (set! (.-textContent said) text))
    (set! (.-textContent (.querySelector line ".hc-iv-status-time")) (if time (str " " time) ""))))

(defn draw!
  "Brings the page in line with the state. `by-reader?`: the reader's own step opened what opens now,
  so it is brought into view and takes the focus."
  [by-reader?]
  (let [{v :visit places :places} @state
        applies (set (applicable))
        shown (:shown v)
        opened (atom false)]
    (doseq [{:keys [id]} (:questions (:structure v))
            :when (get places id)]
      (when (draw-section! id (cond
                                (= shown id) "card"
                                (contains? applies id) (or (standing id) "hidden")
                                :else "hidden"))
        (reset! opened id)))
    (arrange!)
    (draw-status!)
    (when by-reader?
      (if (= :end shown)
        (.scrollIntoView (status-line!) {:block "nearest"})
        (when @opened
          (let [{:keys [section body]} (.get sections @opened)]
            (.focus (.querySelector body "h2") {:preventScroll true})
            (.scrollIntoView section {:block "nearest"})))))))

;; ---- the reader's steps ------------------------------------------------------------------------------

(defn record-step!
  "Records what the visit now holds of question `id`, when that changed since `before`."
  [id before]
  (let [{v :visit places :places} @state
        now #(vector (get (:answers %) id) (get (:wordings %) id) (get (:skipped %) id))]
    (when-not (= (now before) (now v))
      (let [value (get (:answers v) id)
            skipped (get (:skipped v) id)
            sure (str id "-confidence")]
        (core/record! id (if (nil? value) nil value)
                      (cond-> {:place (get places id)}
                        (some? value) (assoc :wording (get (:wordings v) id))
                        (some? skipped) (assoc :wording skipped :skipped true)))
        ;; it was about the answer this one replaces
        (when (some? (kept-value sure)) (core/record! sure nil))))))

(defn settle!
  "One step of the reader on the open question. `step`:
    answer  what is entered becomes its answer, if it is one; else says what is missing
    skip    leaves it open, and moves on
    clear   takes its answer and what is entered back; it stays open
    keep    leaves the answer or skip it had, and moves on"
  [step]
  (let [v (:visit @state)
        id (:shown v)
        without (fn [m] (dissoc (or m {}) id))
        after (case step
                "answer" (visit/move-on v)
                "skip"   (visit/skip v)
                "clear"  (visit/resume (:structure v)
                                       (assoc (held v) :answers (without (:answers v)) :wordings (without (:wordings v))
                                              :skipped (without (:skipped v)) :shown id))
                "keep"   (visit/resume (:structure v) (held v)))]
    (if (and (= "answer" step) (= id (:shown after)))
      (let [{:keys [body]} (.get sections id)]
        (set! (.-textContent (.querySelector body ".hc-iv-problem"))
              (or (visit/hint v) "Write an answer, or skip the question."))
        (some-> (.querySelector body ".hc-iv-field, input[type=checkbox]") .focus))
      (do
        (when (= "clear" step) (set! (.-drawn (.get sections id)) nil))
        (show-visit! after)
        (record-step! id v)
        (draw! true)))))

(defn answer-now! [option-id]
  (swap! state update :visit visit/enter option-id)
  (settle! "answer"))

(defn change!
  "Opens a question that has a line again, keeping what was typed in the one it leaves."
  [id]
  (let [{:keys [shown entry] :as v} (:visit @state)]
    (when (and (not= :end shown) (nil? (standing shown)) (some? entry))
      (swap! state assoc-in [:drafts shown] entry))
    (show-visit! (visit/go-to v id))
    (draw! true)))

;; ---- questions that arrive --------------------------------------------------------------------------------

(defn ^:async fetch-questions!
  "The page's questions from the server, asking again until it gives them."
  []
  (or (js-await ((:questions @core/transport)))
      (do (js-await (js/Promise. (fn [resolve] (js/setTimeout resolve core/poll-ms))))
          (js-await (fetch-questions!)))))

(defn add-questions!
  "Takes the additions of `sent` this page doesn't have yet."
  [{:keys [version additions]}]
  (doseq [addition (map from-json additions)
          :let [v (:visit @state)]
          :when (= (:base addition) (get-in v [:structure "structure/version"]))]
    (let [{grown :visit problem :problem} (visit/add v addition)]
      (if grown
        (show-visit! grown)
        (core/report-error! "questions" (str "an addition didn't apply: " problem) nil))))
  (swap! state assoc :version version)
  (draw! false))

(def fetching (atom false))

(defn ^:async on-poll! [{:keys [attendance] sent :questions}]
  (swap! state assoc :attendance attendance)
  (draw-status!)
  (when (and (> (or sent 0) (:version @state)) (not @fetching))
    (reset! fetching true)
    (try
      (when-let [qs (js-await ((:questions @core/transport)))]
        (add-questions! qs))
      (finally (reset! fetching false)))))

(defn show-every-question!
  "For a check: each question's card, in order, so that its evidence is drawn and its faults are reported."
  []
  (doseq [{:keys [id]} (questions)]
    (swap! state assoc-in [:places id] (next-place))
    (draw-section! id "card"))
  (arrange!)
  (draw-status!))

(defn ^:async start!
  "Draws the page's questions. `decisions`: the answers the server holds. `rescan!`: draws the kit's blocks
  under an element. Resolves once they are drawn, so the kit then finds their controls."
  [{:keys [rescan! decisions]}]
  (reset! rescan-block! rescan!)
  (let [{:keys [version confidence structure]} (js-await (fetch-questions!))
        structure (from-json structure)]
    (swap! state assoc :version version :confidence confidence :visit (visit/start structure))
    (if (checking?)
      (show-every-question!)
      (do
        (doseq [{:keys [id]} (:questions structure)
                :let [place (:place (get decisions id))]
                :when place]
          (swap! state assoc-in [:places id] place))
        ;; the first question's opening by `start` above gave it no place, so it opens here
        (swap! state assoc-in [:visit :shown] nil)
        (show-visit! (visit/resume structure (saved-answers structure decisions)))
        (draw! false)
        (core/on-answers-shown! (fn [] (sync-visit!) (draw! false)))
        (core/on-poll! on-poll!)
        (asks/on-answers-changed! (fn [anchor] (draw-option-replies! (first (asks/split-anchor anchor)))))
        (js/setInterval show-pending! pending-after-ms)
        (core/report-on-done! "moot" moot-report)
        (core/add-to-done! (fn [] {:outcomes (outcomes)}))))))
