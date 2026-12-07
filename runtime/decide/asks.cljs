(ns decide.asks
  "Asking in place (CONVENTION.md, Asking in place): the reader asks about a
  question or one of its options, or asks for more detail, and the agent's
  answer lands in that question without a reload or a new revision.

  Anchors use the Moot key grammar: ID for a question (its data-question
  container), ID=VALUE for one of its button or radio options.

  The page gets a fold, folded behind a \"more…\" toggle, on every data-question
  container and every option, except under [data-ask=off], in diffs, on Done and
  in offline copies. A question's fold goes at the end of its container; an
  option's toggle right after it (after its label, for a radio), and its panel after the nearest block holding
  the option, or in [data-ask-slot=\"ID=VALUE\"] when the page has one.

  An ask is recorded through the answer queue as id \"ask\" with the value
  {ask anchor kind text context} (decide.core/request-ids), so asks given while
  the server is away are sent when it is back. The agent answers by writing the
  answers file (<page>.asks.json, html-channel.asks); every poll carries its
  version (decide.core/on-poll!), and a newer file is applied op by op:
    answer     HTML appended to the anchor's thread
    addOption  one option inserted after the question's last option
    revise     the question's [data-part] region replaced; never one holding a control
  Applying never replaces or moves a control and never reloads, so focus,
  caret, scroll position and unsent typing stay as they were.

  Everything an op adds or changes carries a \"new\" or \"changed\" badge until it
  has been in view for a second (seen, kept per page in localStorage). A revise
  naming the option the reader has chosen also flags that option until dismissed.

  On a later revision of the page, answers whose anchor still exists stay in
  place, marked earlier; the others are listed under \"Earlier answers\". Options
  added and parts revised in place belong to the revision they were made in: a
  rewrite is the agent's new page, so they aren't applied to it.

  On Done the asks still open are recorded as the report-only decision `asks`.
  Done ends the agent's wait, so from then on (and on a reload of the same
  revision) the folds take no asks: their forms hide, their threads stay, and
  each says to ask in chat.
  Problems are errors of kind \"ask\": an op whose anchor or part isn't on the
  page, a part holding a control, a malformed answers file, and, once the page
  settles, a question with no data-question container (it gets no fold)."
  (:require [decide.core :as core]))

;; :report! :rescan!  from start!
;; :share?            an offline copy: answers shown read-only, no folds to ask in
;; :shown             the highest answers-file version applied
;; :file              the last answers file applied
;; :syncing           a fetch of the answers file is in progress
;; :started           the first poll after load initialized the known asks
(def state (atom {:shown 0 :file nil :syncing false :started false}))

;; anchor -> {:panel :thread :toggle (nil in share mode)}
(def folds (js/Map.))

;; anchor -> the option's or question's label, read before its toggle was added
(def labels (js/Map.))

;; ask id -> {:ask :anchor :kind :text}: the asks this page knows of
(def asks (js/Map.))

(def settle-ms
  "How long after the load event page script gets to add controls before
  questions without a container are reported."
  1500)

(def seen-ms
  "How long a badge must be in view to count as seen."
  1000)

;; ---- helpers ----------------------------------------------------------------------

(defn el! [tag attrs & children]
  (let [e (js/document.createElement tag)]
    (doseq [[k v] (js/Object.entries (or attrs {}))] (.setAttribute e k v))
    (doseq [c children :when (some? c)] (.append e c))
    e))

(defn report! [message source] ((:report! @state) "ask" message source))

(defn text-of [el] (.trim (.replace (.-textContent el) #"\s+" " ")))

(defn split-anchor
  "[id value] of anchor \"id\" or \"id=value\"."
  [anchor]
  (let [i (.indexOf anchor "=")]
    (if (neg? i) [anchor nil] [(subs anchor 0 i) (subs anchor (inc i))])))

(defn store-key [what] (str "html-channel:asks-" what ":" js/location.pathname))

(defn stored-set [what]
  (js/Set. (or (try (some-> (.getItem js/localStorage (store-key what)) js/JSON.parse) (catch :default _ nil)) [])))

(defn add-stored! [what k]
  (let [s (stored-set what)]
    (.add s k)
    (try (.setItem js/localStorage (store-key what) (js/JSON.stringify (js/Array.from s))) (catch :default _ nil))))

(defn parse-html
  "A fragment of the nodes `html` parses to."
  [html]
  (let [t (js/document.createElement "template")]
    (set! (.-innerHTML t) html)
    (.-content t)))

(defn inline? [el]
  (let [d (.-display (js/getComputedStyle el))]
    (or (.startsWith d "inline") (= "contents" d))))

(defn table-like? [el]
  (let [d (.-display (js/getComputedStyle el))]
    (or (.startsWith d "table") (= "list-item" d))))

;; ---- anchors ---------------------------------------------------------------------

(def off-sel "[data-ask=off], .hc-diff, .hc-ask, .hc-ask-earlier")

(defn off? [el] (some? (.closest el off-sel)))

(defn container-for [id]
  (js/document.querySelector (str "[data-question=\"" (js/CSS.escape id) "\"]")))

(defn radio-label [input]
  (or (.closest input "label")
      (when (seq (.-id input))
        (js/document.querySelector (str "label[for=\"" (js/CSS.escape (.-id input)) "\"]")))
      input))

(defn option-sel [] "button[data-decision][data-choice], input[type=radio][data-decision]")

(defn option? [el]
  (and (.matches el (option-sel))
       (not= "status" (.. el -dataset -decision))
       (not (off? el))))

(defn option-anchor [el]
  (str (.. el -dataset -decision) "=" (if (= "BUTTON" (.-tagName el)) (.. el -dataset -choice) (.-value el))))

(defn option-for
  "The control of option `value` of question `id`, or nil."
  [id value]
  (some (fn [el] (when (and (option? el)
                            (= value (if (= "BUTTON" (.-tagName el)) (.. el -dataset -choice) (.-value el))))
                   el))
        (js/Array.from (core/els-for id))))

(defn first-heading [container]
  (or (when (= "DETAILS" (.-tagName container)) (.querySelector container ":scope > summary"))
      (.querySelector container "h1, h2, h3, h4, h5, h6")))

(defn label-of
  "How the reader sees `anchor`: an option's button text or radio label, a
  question's heading, else the anchor itself."
  [anchor]
  (or (.get labels anchor)
      (let [[id value] (split-anchor anchor)
            el (if value (some-> (option-for id value) (#(if (= "BUTTON" (.-tagName %)) % (radio-label %))))
                   (some-> (container-for id) first-heading))
            t (some-> el text-of)]
        (if (seq t) t anchor))))

(defn context-of
  "What the agent needs to place an ask: the question's heading, the option's
  label and the question's current answer."
  [anchor]
  (let [[id value] (split-anchor anchor)
        answer (:value (get @core/answers id))]
    (cond-> {:question (label-of id)}
      value (assoc :option (label-of anchor))
      (some? answer) (assoc :answer answer))))

;; ---- folds ---------------------------------------------------------------------------

(defn new-ask-id []
  (str "ask-" (.toString (js/Date.now) 36) "-" (.slice (.toString (js/Math.random) 36) 2 8)))

(declare send-ask! update-toggle!)

(defn ask-form [anchor]
  (let [text (el! "textarea" {"class" "hc-ask-text" "rows" "2"
                              "placeholder" (str "Ask about " (label-of anchor) "…")
                              "aria-label" (str "Your question about " (label-of anchor))})
        send (el! "button" {"type" "button" "class" "hc-ask-send"} "Ask")
        more (el! "button" {"type" "button" "class" "hc-ask-more"} "More detail")]
    (.addEventListener send "click" (fn [_] (send-ask! anchor "ask" text)))
    (.addEventListener more "click" (fn [_] (send-ask! anchor "more" nil)))
    (el! "div" {"class" "hc-ask-form"} text (el! "div" {"class" "hc-ask-actions"} send more))))

(defn set-open! [anchor open?]
  (when-let [{:keys [panel toggle]} (.get folds anchor)]
    (set! (.-hidden panel) (not open?))
    (when toggle (.setAttribute toggle "aria-expanded" (str open?)))
    (when open? (some-> (.querySelector panel ".hc-ask-text") .focus))))

(defn new-toggle [anchor panel]
  (let [b (el! "button" {"type" "button" "class" "hc-ask-toggle" "aria-expanded" "false"
                         "aria-label" (str "More about " (label-of anchor))}
               "more…")]
    (.addEventListener b "click" (fn [_] (set-open! anchor (.-hidden panel))))
    b))

(defn after-option-line
  "Puts `node` under option element `el` without splitting its line: after the
  nearest block holding it inside `stop`; inside it at the end when that block is
  a table cell or list item; when `el` sits directly in `stop`, after the run of
  inline siblings holding it, which ends before a Clear button or a text field."
  [node el stop]
  (loop [n el]
    (let [p (.-parentElement n)]
      (cond
        (or (nil? p) (identical? p stop) (identical? p js/document.body))
        (let [end (loop [m n]
                    (let [nx (.-nextElementSibling m)]
                      (if (and nx (inline? nx) (not (.matches nx "[data-clear], textarea, select, input:not([type=radio]):not([type=checkbox]), .hc-ask")))
                        (recur nx)
                        m)))]
          (.after end node))
        (inline? p) (recur p)
        (table-like? p) (.append p node)
        :else (.after p node)))))

(defn add-fold!
  "Adds the fold for `anchor`. A question's (`option` nil) goes at the end of
  its `container`; an option's toggle right after it (inside its label for a
  radio), its panel after its line (after-option-line) or in its slot.
  In share mode: the panel alone, visible, without a form."
  [anchor container option]
  (when-not (.has folds anchor)
    (.set labels anchor (label-of anchor))
    (let [share? (:share? @state)
          thread (el! "div" {"class" "hc-ask-thread"})
          panel (el! "div" {"class" "hc-ask" "data-ask-panel" anchor} thread)
          toggle (when-not share? (new-toggle anchor panel))
          slot (js/document.querySelector (str "[data-ask-slot=\"" (js/CSS.escape anchor) "\"]"))]
      (if share?
        (set! (.-hidden panel) true)            ; shown once it holds an answer
        (do (.append panel (ask-form anchor)
                     (el! "div" {"class" "hc-ask-closed-note"} "Done was clicked, so the agent isn't waiting: ask in chat."))
            (set! (.-hidden panel) true)))
      (if-not option
        (do (when toggle (.append container (el! "div" {"class" "hc-ask-bar"} toggle)))
            (.append container panel))
        (let [host (if (= "radio" (.-type option)) (radio-label option) option)]
          ;; after the label, never inside it: the label's text is the option's name (moot, context-of)
          (when toggle (.after host toggle))
          (if slot
            (.append slot panel)
            (after-option-line panel host (or container js/document.body)))))
      (.set folds anchor {:panel panel :thread thread :toggle toggle})
      (.get folds anchor))))

(defn add-folds-within!
  "Folds for the questions and options at or under `root` that have none."
  [root]
  (let [containers (cond-> (js/Array.from (.querySelectorAll root "[data-question]"))
                     (and (.-matches root) (.matches root "[data-question]")) (.concat [root]))]
    (doseq [c containers
            :when (not (off? c))]
      (add-fold! (.. c -dataset -question) c nil))
    (doseq [o (js/Array.from (.querySelectorAll root (option-sel)))
            :when (option? o)
            :let [[id] (split-anchor (option-anchor o))]]
      (add-fold! (option-anchor o) (container-for id) o))))

(defn fold-for
  "The fold of `anchor`; in share mode it is made on first use. nil when the
  anchor isn't on the page or takes no asks."
  [anchor]
  (or (.get folds anchor)
      (when (:share? @state)
        (let [[id value] (split-anchor anchor)]
          (if value
            (when-let [o (option-for id value)] (add-fold! anchor (container-for id) o))
            (when-let [c (container-for id)] (when-not (off? c) (add-fold! anchor c nil))))))))

;; ---- the thread ------------------------------------------------------------------------

(defn resolved-of [id] (some-> (:file @state) .-resolved (aget id)))

(defn queued? [id]
  (some #(and (= "ask" (:id %)) (= id (:ask (:value %)))) (:queue @core/state)))

(defn status-text [id]
  (let [r (resolved-of id)]
    (cond
      r (cond
          (and (empty? (:by r)) (:note r)) (str "Declined: " (:note r))
          (:note r) (str "Answered. " (:note r))
          :else "Answered")
      (queued? id) "Waiting to send…"
      :else "Sent: the answer appears here")))

(defn ask-item
  "The thread item for `ask` in its anchor's fold, made when missing. nil when
  the anchor has no fold."
  [ask]
  (when-let [{:keys [thread]} (fold-for (:anchor ask))]
    (or (.querySelector thread (str "[data-ask-id=\"" (js/CSS.escape (:ask ask)) "\"]"))
        (let [item (el! "div" {"class" "hc-ask-item" "data-ask-id" (:ask ask)}
                        (el! "div" {"class" "hc-ask-q"}
                             (if (= "more" (:kind ask)) "You asked for more detail" (str "You asked: " (:text ask))))
                        (el! "div" {"class" "hc-ask-status"}))]
          (.append thread item)
          item))))

(defn refresh-statuses! []
  (doseq [[id ask] (js/Array.from (.entries asks))]
    (when-let [item (ask-item ask)]
      (set! (.-textContent (.querySelector item ".hc-ask-status")) (status-text id))
      (.toggle (.-classList item) "hc-ask-resolved" (some? (resolved-of id))))))

(defn send-ask!
  "Records an ask about `anchor`: kind \"ask\" with the text of `textarea`, or
  \"more\" with none. An empty question is not sent."
  [anchor kind textarea]
  (let [text (if textarea (.trim (.-value textarea)) "")]
    (when (or (= "more" kind) (seq text))
      (let [ask {:ask (new-ask-id) :anchor anchor :kind kind :text text :context (context-of anchor)}]
        (.set asks (:ask ask) ask)
        (core/record! "ask" ask)
        (when textarea (set! (.-value textarea) ""))
        (refresh-statuses!)
        (update-toggle! anchor)))))

;; ---- badges ------------------------------------------------------------------------------

(def visible-since (js/Map.))

(defn mark-seen! [region]
  (when-let [k (.getAttribute region "data-ask-key")]
    (add-stored! "seen" k))
  (.removeAttribute region "data-ask-badge")
  (when-let [p (.closest region "[data-ask-panel]")]
    (update-toggle! (.getAttribute p "data-ask-panel"))))

(defn box-of
  "The element whose box shows `region`: itself, or its first child when it has
  display: contents."
  [region]
  (if (= "contents" (.-display (js/getComputedStyle region)))
    (or (.-firstElementChild region) region)
    region))

(def seen-observer
  (when (some? js/window.IntersectionObserver)
    (js/IntersectionObserver.
     (fn [entries]
       (doseq [e entries
               :let [box (.-target e)
                     region (or (.closest box "[data-ask-badge]") box)]]
         (if (.-isIntersecting e)
           (.set visible-since box
                 (js/setTimeout (fn [] (.unobserve seen-observer box) (mark-seen! region)) seen-ms))
           (do (some-> (.get visible-since box) js/clearTimeout)
               (.delete visible-since box)))))
     {:threshold 0.5})))

(defn badge!
  "Marks `region` new or changed (`kind`) unless op `k` was seen already."
  [region kind k]
  (.setAttribute region "data-ask-key" k)
  (when-not (or (:share? @state) (.has (stored-set "seen") k))
    (.setAttribute region "data-ask-badge" kind)
    (some-> seen-observer (.observe (box-of region)))))

(defn update-toggle!
  "The toggle says how many answers its fold holds, and whether any is unseen."
  [anchor]
  (when-let [{:keys [thread toggle]} (.get folds anchor)]
    (when toggle
      (let [n (.-length (.querySelectorAll thread ".hc-ask-answer"))
            unseen (some? (.querySelector thread "[data-ask-badge]"))]
        (set! (.-textContent toggle) (str "more…" (when (pos? n) (str " (" n ")"))))
        (.toggle (.-classList toggle) "hc-ask-unseen" unseen)))))

(defn flag-option!
  "Flags option `value` of question `id` as changed after the reader picked it,
  until dismissed (kept per page in localStorage)."
  [id value k]
  (when-let [o (option-for id value)]
    (when-not (or (:share? @state) (.has (stored-set "dismissed") k))
      (let [dismiss (el! "button" {"type" "button" "class" "hc-ask-dismiss"} "Dismiss")
            flag (el! "span" {"class" "hc-ask-flag" "data-ask-key" k} "Changed after you picked it " dismiss)
            host (if (= "radio" (.-type o)) (radio-label o) o)]
        (.addEventListener dismiss "click" (fn [e]
                                             (.preventDefault e)
                                             (add-stored! "dismissed" k)
                                             (.remove flag)))
        (.after (let [nx (.-nextElementSibling host)]
                  (if (and nx (.contains (.-classList nx) "hc-ask-toggle")) nx host))
                flag)))))

;; ---- applying ops -------------------------------------------------------------------------

(defn earlier-list
  "The \"Earlier answers\" list, made on first use before Done's line, else at the end."
  []
  (or (js/document.getElementById "hc-ask-earlier")
      (let [box (el! "section" {"id" "hc-ask-earlier" "class" "hc-ask-earlier"}
                     (el! "h2" {} "Earlier answers"))
            done (js/document.querySelector "[data-decision=status][data-choice=done]")]
        (if done
          (.before (or (.closest done "p, div, section, footer") done) box)
          (.append js/document.body box))
        box)))

(defn answer-el [op k earlier?]
  (let [a (el! "div" {"class" "hc-ask-answer"})]
    (when earlier? (.append a (el! "div" {"class" "hc-ask-earlier-mark"} "From an earlier version of this page")))
    (.append a (parse-html (:body op)))
    (badge! a "new" k)
    a))

(defn apply-answer! [op k earlier? inserted]
  (let [ask (some->> (:ask op) (.get asks))
        fold (fold-for (:anchor op))
        a (answer-el op k earlier?)]
    (if fold
      (do (if-let [item (some-> ask ask-item)]
            (let [after (loop [n item]
                          (let [nx (.-nextElementSibling n)]
                            (if (and nx (.contains (.-classList nx) "hc-ask-answer")) (recur nx) n)))]
              (.after after a))
            (.append (:thread fold) a))
          (set! (.-hidden (:panel fold)) (and (.-hidden (:panel fold)) (not (:share? @state))))
          (update-toggle! (:anchor op)))
      (.append (earlier-list) (el! "div" {"class" "hc-ask-earlier-item"}
                                   (el! "div" {"class" "hc-ask-earlier-anchor"} (label-of (:anchor op)))
                                   a)))
    (.push inserted a)))

(def inline-tags #{"BUTTON" "LABEL" "SPAN" "INPUT" "A" "CODE" "EM" "STRONG"})

(defn apply-add-option! [op k inserted]
  (let [id (:question op)
        frag (parse-html (:body op))
        first-el (.-firstElementChild frag)
        wrap (el! "div" {"class" "hc-ask-added"} frag)
        last-option (last (filter #(option? %) (js/Array.from (core/els-for id))))
        container (container-for id)]
    (cond
      (and last-option first-el (.has inline-tags (.-tagName first-el)))
      (let [host (if (= "radio" (.-type last-option)) (radio-label last-option) last-option)
            toggle (.-nextElementSibling host)]
        (.after (if (and toggle (.contains (.-classList toggle) "hc-ask-toggle")) toggle host) wrap))
      last-option (after-option-line wrap (if (= "radio" (.-type last-option)) (radio-label last-option) last-option)
                                     (or container js/document.body))
      container (.append container wrap)
      :else (report! (str "addOption: question \"" id "\" isn't on the page, so its new option has no place") id))
    (when (.-isConnected wrap)
      (badge! wrap "new" k)
      (core/restore-within! wrap)
      (when-not (:share? @state) (add-folds-within! wrap))
      (.push inserted wrap))))

(defn apply-revise! [op k inserted]
  (let [id (:question op)
        part (some-> (container-for id)
                     (.querySelector (str "[data-part=\"" (js/CSS.escape (:part op)) "\"]")))]
    (cond
      (nil? part) (report! (str "revise: question \"" id "\" has no data-part=\"" (:part op) "\" region") id)
      (.querySelector part "[data-decision]")
      (report! (str "revise: data-part=\"" (:part op) "\" of \"" id "\" holds a control, so it is left as it is") id)
      :else (do (.replaceChildren part (parse-html (:body op)))
                (badge! part "changed" k)
                (when (and (:option op) (= (:option op) (:value (get @core/answers id))))
                  (flag-option! id (:option op) k))
                (.push inserted part)))))

(defn apply-op! [op k inserted]
  (let [earlier? (< (:rev op) (:rev @core/state))]
    (case (:op op)
      "answer" (apply-answer! op k earlier? inserted)
      "addOption" (when-not earlier? (apply-add-option! op k inserted))
      "revise" (when-not earlier? (apply-revise! op k inserted))
      nil)))

(defn answers-file? [f]
  (and f (js/Number.isInteger (.-version f)) (js/Array.isArray (.-ops f))
       (some? (.-resolved f)) (not (js/Array.isArray (.-resolved f)))))

(defn ^:async apply-file!
  "Applies the ops of answers file `f` newer than the version shown, then lets
  the kit render what they inserted (diagrams, diffs, highlighting)."
  [f]
  (if-not (answers-file? f)
    (report! "the answers file isn't one: it needs version, ops and resolved" "answers-file")
    (let [shown (:shown @state)
          inserted []]
      (swap! state assoc :file f :shown (.-version f))
      ;; asks resolved before this page knew of them: show what was asked
      (doseq [[id r] (js/Object.entries (.-resolved f))
              :when (not (.has asks id))]
        (.set asks id {:ask id :anchor (:anchor r) :kind (:kind r) :text (:text r)}))
      (doseq [[i op] (map-indexed vector (.-ops f))
              :when (> (:version op) shown)]
        (try (apply-op! op (str (:version op) ":" i) inserted)
             (catch :default e (report! (str "op " (inc i) " didn't apply: " (.-message e)) "answers-file"))))
      (refresh-statuses!)
      (doseq [root inserted]
        (js-await ((:rescan! @state) root))))))

(defn ^:async sync!
  "Fetches the answers file when the poll says it is newer than what's shown."
  [poll]
  (when-not (:started @state)
    (swap! state assoc :started true)
    (when (:done @core/state) (close-asking!))
    (doseq [a (or (:open-asks @core/state) [])] (.set asks (:ask a) a))
    (refresh-statuses!))
  (if (or (:syncing @state) (not (> (or (:asks poll) 0) (:shown @state))))
    (refresh-statuses!)
    (do (swap! state assoc :syncing true)
        (try
          (let [r (js-await ((:answers @core/transport)))]
            (cond
              (:answers r) (js-await (apply-file! (:answers r)))
              (:error r) (report! (str "the answers file " (:error r)) "answers-file")))
          (finally (swap! state assoc :syncing false))))))

;; ---- reports ------------------------------------------------------------------------------

(defn open-asks
  "The asks still open, as Done records them: [{ask anchor kind text}]; nil in an
  offline copy, and on a page with no folds and no asks (nothing to report)."
  []
  (when-not (or (:share? @state) (and (zero? (.-size folds)) (zero? (.-size asks))))
    (vec (for [[id a] (js/Array.from (.entries asks))
               :when (nil? (resolved-of id))]
           (select-keys a [:ask :anchor :kind :text])))))

(def note-id-re #"-note$")

(defn report-bare-questions!
  "One error per question whose controls sit in no data-question container: it gets no fold."
  []
  (let [ids (distinct (for [el (js/Array.from (js/document.querySelectorAll "[data-decision]"))
                            :let [id (.. el -dataset -decision)]
                            :when (and (not (off? el))
                                       (not= "status" id) (not= "notes" id) (not (.test note-id-re id))
                                       (not (.has core/report-only-ids id)) (not (.has core/request-ids id)))]
                        id))]
    (doseq [id ids
            :when (nil? (container-for id))]
      (report! (str "question \"" id "\" has no data-question container, so it gets no \"more…\" fold: "
                    "wrap its heading, evidence and controls in <section data-question=\"" id "\">")
               id))))

(defn close-asking!
  "Done ended the agent's wait: the folds stop taking asks (decide.css hides
  their forms and shows their closed note under html.hc-asks-closed)."
  []
  (.add (.-classList js/document.documentElement) "hc-asks-closed"))

(defn ^:async after-morph!
  "Puts the folds back on a morphed page and applies the answers file to them
  again, as a load of the new revision would: the morph took the old folds away.
  The new revision isn't Done yet, so the folds take asks again."
  []
  (when-not (:share? @state)
    (.clear folds)
    (.clear labels)
    (.remove (.-classList js/document.documentElement) "hc-asks-closed")
    (add-folds-within! js/document.body)
    (when-let [f (:file @state)]
      (swap! state assoc :shown 0)
      (js-await (apply-file! f)))
    (refresh-statuses!)))

(defn start!
  "Pre: decide.core has started. `report!` is (fn [kind message source]);
  `rescan!` is (fn [root]) -> Promise, rendering the kit's blocks under root."
  [{:keys [report! rescan!]}]
  (swap! state assoc :report! report! :rescan! rescan! :share? (= "share" (:mode @core/transport)))
  (when-not (:share? @state)
    (add-folds-within! js/document.body)
    (core/report-on-done! "asks" open-asks)
    (core/on-record! (fn [id value] (when (and (= "status" id) (= "done" value)) (close-asking!))))
    (let [later #(js/setTimeout report-bare-questions! settle-ms)]
      (if (= "complete" js/document.readyState) (later) (.addEventListener js/window "load" later))))
  (core/on-poll! sync!))
