(ns html-channel.compose
  "What the server sends for a page: the agent's markup with an id on every
  answer control, so a morph (html-channel.events, runtime/decide/morph.cljs)
  matches each control to itself and never moves one answer onto another, and
  whether an open tab may take a newer revision by morph at all.

  The page file on disk is never changed: only what is served carries the ids.
  Markup is read as tags, as html-channel.asks reads it: a regex over start tags,
  with the text inside <script>, <style>, <textarea> and <template> left alone."
  (:require [clojure.string :as str]))

;; ---- reading tags ---------------------------------------------------------------

(def ^:private raw-text-re
  "An element whose content is text, not markup: tags inside it are never read."
  #"(?is)<(script|style|textarea|template)\b[^>]*>.*?</\1\s*>")

(def ^:private start-tag-re #"<([a-zA-Z][a-zA-Z0-9-]*)(\s[^>]*)?>")

(defn- attr
  "The value of attribute `a` in the attribute text `attrs`, quoted with \" or ' or
  bare; \"\" for a bare attribute; nil when absent."
  [attrs a]
  (when attrs
    (when-let [[_ dq sq bare] (re-find (re-pattern (str "(?i)(?:^|\\s)" (java.util.regex.Pattern/quote a)
                                                        "(?:\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+)))?(?=\\s|/|$)"))
                                       attrs)]
      (or dq sq bare ""))))

(defn- markup-segments
  "`html` cut into [text markup?] pieces: markup? is false for the inside of a
  raw-text element (its start and end tags stay markup)."
  [html]
  (let [m (re-matcher raw-text-re html)]
    (loop [from 0 out []]
      (if (.find m)
        (let [start (.start m) end (.end m)
              whole (.group m)
              open-end (inc (str/index-of whole ">"))
              close-start (str/last-index-of whole "<")]
          (recur end (conj out
                           [(subs html from (+ start open-end)) true]
                           [(subs whole open-end close-start) false]
                           [(subs whole close-start) true])))
        (conj out [(subs html from) true])))))

(defn- start-tags
  "Every start tag outside raw-text content, as {:name :attrs}."
  [html]
  (for [[text markup?] (markup-segments html)
        :when markup?
        [_ name attrs] (re-seq start-tag-re text)]
    {:name (str/lower-case name) :attrs attrs}))

;; ---- ids --------------------------------------------------------------------------

(def ^:private control-tags #{"button" "input" "textarea" "select"})

(defn- checkbox? [{:keys [name attrs]}]
  (and (= "input" name) (= "checkbox" (some-> (attr attrs "type") str/lower-case))))

(defn multi-choice-values
  "{question-id [value …]} for the multi-choice questions of `html`: IDs that two
  or more checkboxes share, as the kit's decide.picks reads them. A box without a
  value adds none."
  [html]
  (into {} (for [[id boxes] (group-by #(attr (:attrs %) "data-decision") (filter checkbox? (start-tags html)))
                 :when (and (not-empty id) (next boxes))]
             [id (vec (keep #(not-empty (attr (:attrs %) "value")) boxes))])))

(defn control-id
  "The id a control gets, or nil for a tag that isn't an answer control:
  ID--VALUE for a button with data-choice, a radio, or a box of a multi-choice
  (its ID is in `multi`), ID for any other control.
  Whitespace in VALUE becomes _, since an id holds none."
  [{:keys [name attrs] :as tag} multi]
  (when-let [id (and (control-tags name) (not-empty (attr attrs "data-decision")))]
    (let [value (cond
                  (= "button" name) (attr attrs "data-choice")
                  (= "radio" (some-> (attr attrs "type") str/lower-case)) (attr attrs "value")
                  (and (checkbox? tag) (contains? multi id)) (attr attrs "value"))]
      (if (some? value)
        (str id "--" (str/replace value #"\s+" "_"))
        id))))

(defn- existing-ids [html]
  (into #{} (keep #(not-empty (attr (:attrs %) "id"))) (start-tags html)))

(defn stamp-ids
  "`html` with an id on every answer control that has none (control-id).
  Pre: `html` is a page's markup.
  Post: the output is `html` with ` id=\"…\"` inserted after some controls' tag
  names, and nothing else changed; no id is given twice, and none that the page
  already uses: a control whose id would collide gets none.
  Idempotent: every control a first pass stamps has an id the second pass sees."
  [html]
  (let [used (volatile! (existing-ids html))
        multi (multi-choice-values html)
        stamp (fn [[whole name attrs]]
                (let [tag {:name (str/lower-case name) :attrs attrs}
                      id (control-id tag multi)]
                  (if (and id (nil? (attr attrs "id")) (not (contains? @used id)))
                    (do (vswap! used conj id)
                        (str "<" name " id=\"" (str/replace id "\"" "&quot;") "\"" attrs ">"))
                    whole)))]
    (apply str (for [[text markup?] (markup-segments html)]
                 (if markup? (str/replace text start-tag-re stamp) text)))))

;; ---- morph or reload ----------------------------------------------------------------

(def ^:private js-types #{"" "module" "text/javascript" "application/javascript" "text/ecmascript"})

(defn- page-script?
  "True for a <script> that runs code of the page's own: any script but the kit's
  (src under /_kit/) and data blocks (a non-JavaScript type, such as JSON)."
  [{:keys [attrs]}]
  (let [src (attr attrs "src")
        type (str/lower-case (str/trim (or (attr attrs "type") "")))]
    (and (js-types type)
         (not (and src (str/starts-with? src "/_kit/"))))))

(def ^:private kit-state-attrs
  "Markup whose kit state lives in the elements themselves (statecharts, the
  explorable controls), which a morph back to the agent's markup would lose."
  ["data-statechart" "data-scrub" "data-timeline" "data-set"])

(defn morph-safe?
  "True when an open tab may take this page's markup by morph: the page isn't a questions
  page, whose body the kit fills (decide.interview), and it runs no
  script of its own, which a morph would neither re-run nor keep the output of,
  and has no statechart, explorable control or hc-kind=explorable meta, whose kit
  state a morph would lose. False sends the tab a reload, as before 1.0."
  [html]
  (not-any? (fn [{:keys [name attrs] :as tag}]
              (case name
                "script" (page-script? tag)
                "main" (some? (attr attrs "data-interview"))
                "meta" (and (= "hc-kind" (attr attrs "name")) (= "explorable" (attr attrs "content")))
                (boolean (some #(attr attrs %) kit-state-attrs))))
            (start-tags html)))

;; ---- question containers ---------------------------------------------------------------

(def ^:private void-tags #{"area" "base" "br" "col" "embed" "hr" "img" "input" "link" "meta" "source" "track" "wbr"})

(defn- raw-ranges
  "[start end) of the content of every raw-text element: tags there aren't markup."
  [html]
  (let [m (re-matcher raw-text-re html)]
    (loop [out []]
      (if (.find m)
        (let [whole (.group m)]
          (recur (conj out [(+ (.start m) (inc (str/index-of whole ">")))
                            (+ (.start m) (str/last-index-of whole "<"))])))
        out))))

(defn- in-ranges? [ranges i] (some (fn [[a b]] (and (<= a i) (< i b))) ranges))

(defn- element-end
  "The index just past the end tag closing the `name` element whose start tag ends
  at `from`, counting nested elements of the same name; the end of `html` when
  it is never closed."
  [html ranges name from]
  (let [m (re-matcher (re-pattern (str "(?i)<(/?)" (java.util.regex.Pattern/quote name) "(?=[\\s/>])[^>]*>")) html)]
    (.region m from (count html))
    (loop [depth 1]
      (if-not (.find m)
        (count html)
        (if (in-ranges? ranges (.start m))
          (recur depth)
          (let [depth (if (= "/" (.group m 1)) (dec depth) (inc depth))]
            (if (zero? depth) (.end m) (recur depth))))))))

(defn questions
  "{question-id {:source text :answers #{id} :keyed #{id}}} for every
  data-question container in `html`: its markup from start tag to end tag, the
  answer ids of the controls inside it, and the ids inside it whose answers are
  ID.KEY, one per item: diffs whose hunks get choices, and ratings. A question id given twice
  keeps its first container, as the kit's moot does."
  [html]
  (let [ranges (raw-ranges html)
        m (re-matcher start-tag-re html)]
    (loop [out {}]
      (if-not (.find m)
        out
        (let [name (str/lower-case (.group m 1))
              attrs (.group m 2)
              q (not-empty (attr attrs "data-question"))]
          (if (or (nil? q) (contains? out q) (in-ranges? ranges (.start m)) (void-tags name))
            (recur out)
            (let [source (subs html (.start m) (element-end html ranges name (.end m)))
                  tags (start-tags source)]
              (recur (assoc out q {:source source
                                   :answers (into #{} (keep #(not-empty (attr (:attrs %) "data-decision"))) tags)
                                   :keyed (into #{} (keep #(or (when (attr (:attrs %) "data-hunk-choices")
                                                                 (not-empty (attr (:attrs %) "data-diff")))
                                                               (not-empty (attr (:attrs %) "data-rate"))))
                                                tags)})))))))))

(defn rating-items
  "#{\"ID.KEY\"} for the items of the ratings in `html` (data-rate, data-item),
  which the kit makes questions of their own."
  [html]
  (let [ranges (raw-ranges html)
        m (re-matcher start-tag-re html)]
    (loop [out #{}]
      (if-not (.find m)
        out
        (let [id (not-empty (attr (.group m 2) "data-rate"))]
          (recur (if (or (nil? id) (in-ranges? ranges (.start m)))
                   out
                   (let [end (element-end html ranges (str/lower-case (.group m 1)) (.end m))]
                     (into out (keep #(when-let [k (not-empty (attr (:attrs %) "data-item"))] (str id "." k)))
                           (start-tags (subs html (.start m) end)))))))))))

(defn question-of
  "The id of the question in `qs` (from `questions`) whose container holds answer
  `id`, or nil when no container does."
  [qs id]
  (some (fn [[q {:keys [answers keyed]}]]
          (when (or (contains? answers id)
                    (some #(str/starts-with? id (str % ".")) keyed))
            q))
        qs))

;; ---- live regions ---------------------------------------------------------------------

(defn live-ids
  "Every answer id a data-live=\"ID …\" region of `html` lists: a change to one
  wakes the agent's wait (html-channel.wait)."
  [html]
  (into #{} (mapcat #(some-> (attr (:attrs %) "data-live") str/trim not-empty (str/split #"\s+")))
        (start-tags html)))

;; ---- the revision a page shows --------------------------------------------------------

(defn stamp-revision
  "`html` with <meta name=\"hc-rev\" content=\"`rev`\"> first in its <head>, else
  after its <html> or doctype tag, else first: the page tells the kit which
  revision it is, since the file may change between serving it and the kit's
  first load of its answers."
  [html rev]
  (let [meta (str "<meta name=\"hc-rev\" content=\"" rev "\">")]
    (if-let [m (some #(re-find % html) [#"(?i)<head\b[^>]*>" #"(?i)<html\b[^>]*>" #"(?i)<!doctype[^>]*>"])]
      (let [i (+ (str/index-of html m) (count m))]
        (str (subs html 0 i) meta (subs html i)))
      (str meta html))))

(defn served-page
  "Revision `rev` of a page, `html`, as the server sends it: an id on every
  answer control and the revision stamped. Pre: `html` is that revision's snapshot."
  [html rev]
  (stamp-revision (stamp-ids html) rev))
