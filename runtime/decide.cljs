(ns decide
  "Entry point loaded by pages: the core runtime over the http transport (over
  browser storage on an offline copy), then Download, the ratings' controls, the
  links between questions (moot), what multi-choice questions show (picks), the kit attributes that follow answers (bindings), the depth switch, the visualization adapters, the statecharts, the explorable
  controls, code links, diffs and syntax highlighting, then asking in place, which
  renders what an answer inserts with those same renderers, and the reserved-id check;
  last, revisions without a reload (decide.morph), which render a morphed page
  again with all of the above.
  On a questions page, also decide.interview, which draws the questions.
  On an explorable page, also the structure lint. During a headless check, the
  interaction probe, on explorable pages and on pages with a statechart.
  The statecharts start before the explorable controls, so a scrub's start
  value reaches the chart it targets."
  (:require [decide.asks :as asks]
            [decide.bindings :as bindings]
            [decide.code-links :as code-links]
            [decide.core :as core]
            [decide.diff :as diff]
            [decide.download :as download]
            [decide.explore :as explore]
            [decide.highlight :as highlight]
            [decide.http :as http]
            [decide.lint :as lint]
            [decide.moot :as moot]
            [decide.morph :as morph]
            [decide.offline :as offline]
            [decide.picks :as picks]
            [decide.probe :as probe]
            [decide.rating :as rating]
            [decide.reserved :as reserved]
            [decide.statechart :as statechart]
            [decide.tiers :as tiers]
            [decide.viz :as viz]))

(defn ^:async rescan!
  "Renders the kit's blocks under `root`, content inserted after load: diagrams,
  then diffs, then highlighting. Code links follow insertions on their own."
  [root]
  (js-await (viz/render-within! core/report-error! root))
  (js-await (diff/render-within! core/report-error! root))
  (js-await (highlight/highlight-within! core/report-error! root)))

;; a dynamic import, so that other pages don't load path-dependent
(defn ^:async draw-questions!
  "Draws a questions page's questions; `eff`: the page's answers, as the server gave them."
  [eff]
  (let [interview (js-await (js/import "./decide/interview.mjs"))]
    (js-await (.start_BANG_ interview {:rescan! rescan! :decisions (:decisions eff)}))))

(when (js/document.querySelector "[data-interview]")
  (core/fill-page-with! draw-questions!))

(core/start! (if-let [copy (offline/share-meta)] (offline/transport copy) (http/transport)))
(download/start!)
(rating/render! core/report-error!)
(moot/start! core/report-error!)
(picks/start! {:answer-of (fn [id] (:value (get @core/answers id)))
               :option-name moot/answer-label
               :on-answers-shown! core/on-answers-shown!
               :report! core/report-error!})
(bindings/start! core/report-error!)
(tiers/start!)
(viz/start! core/report-error!)
(statechart/start! core/report-error!)
(explore/start! core/report-error!)
(code-links/start! core/report-error!)
(diff/start! core/report-error!)
(highlight/start! core/report-error!)

(asks/start! {:report! core/report-error! :rescan! rescan!})
(reserved/start! core/report-error!)

(defn ^:async after-morph!
  "Renders a morphed page again (decide.morph): the blocks the kit renders, the
  code links, the depth switch, Download, the ratings, the links between questions and the
  asks' folds, then the reserved-id check at the new revision."
  []
  (rating/render! core/report-error!)
  (js-await (rescan! js/document.body))
  (code-links/after-morph!)
  (tiers/after-morph!)
  (download/after-morph!)
  (moot/after-morph! core/report-error!)
  (picks/report-later! core/report-error!)
  (bindings/after-morph! core/report-error!)
  (js-await (asks/after-morph!))
  (reserved/start! core/report-error!))

(morph/start! {:before-morph! asks/before-morph! :after-morph! after-morph!})
(when (explore/explorable?)
  (lint/start! core/report-error!))
(when (and (or (explore/explorable?) (statechart/present?))
           (.get (js/URLSearchParams. js/location.search) "_check"))
  (probe/start! core/report-error!))
