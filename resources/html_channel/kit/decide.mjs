import * as squint_core from './squint-core.js';
import * as asks from './decide/asks.mjs';
import * as decide_DOT_asks from './decide/asks.mjs';
import * as bindings from './decide/bindings.mjs';
import * as decide_DOT_bindings from './decide/bindings.mjs';
import * as code_links from './decide/code_links.mjs';
import * as decide_DOT_code_links from './decide/code_links.mjs';
import * as core from './decide/core.mjs';
import * as decide_DOT_core from './decide/core.mjs';
import * as diff from './decide/diff.mjs';
import * as decide_DOT_diff from './decide/diff.mjs';
import * as download from './decide/download.mjs';
import * as decide_DOT_download from './decide/download.mjs';
import * as explore from './decide/explore.mjs';
import * as decide_DOT_explore from './decide/explore.mjs';
import * as highlight from './decide/highlight.mjs';
import * as decide_DOT_highlight from './decide/highlight.mjs';
import * as http from './decide/http.mjs';
import * as decide_DOT_http from './decide/http.mjs';
import * as lint from './decide/lint.mjs';
import * as decide_DOT_lint from './decide/lint.mjs';
import * as moot from './decide/moot.mjs';
import * as decide_DOT_moot from './decide/moot.mjs';
import * as morph from './decide/morph.mjs';
import * as decide_DOT_morph from './decide/morph.mjs';
import * as offline from './decide/offline.mjs';
import * as decide_DOT_offline from './decide/offline.mjs';
import * as picks from './decide/picks.mjs';
import * as decide_DOT_picks from './decide/picks.mjs';
import * as probe from './decide/probe.mjs';
import * as decide_DOT_probe from './decide/probe.mjs';
import * as rating from './decide/rating.mjs';
import * as decide_DOT_rating from './decide/rating.mjs';
import * as reserved from './decide/reserved.mjs';
import * as decide_DOT_reserved from './decide/reserved.mjs';
import * as statechart from './decide/statechart.mjs';
import * as decide_DOT_statechart from './decide/statechart.mjs';
import * as tiers from './decide/tiers.mjs';
import * as decide_DOT_tiers from './decide/tiers.mjs';
import * as viz from './decide/viz.mjs';
import * as decide_DOT_viz from './decide/viz.mjs';
var rescan_BANG_ = async function (root) {
(await viz.render_within_BANG_(core.report_error_BANG_, root));
(await diff.render_within_BANG_(core.report_error_BANG_, root));
return (await highlight.highlight_within_BANG_(core.report_error_BANG_, root));

};
var draw_questions_BANG_ = async function (eff) {
const interview_1 = (await import("./decide/interview.mjs"));
return (await interview_1.start_BANG_(({"rescan!": rescan_BANG_, "decisions": squint_core.get(eff, "decisions")})));

};
if (squint_core.truth_(document.querySelector("[data-interview]"))) {
core.fill_page_with_BANG_(draw_questions_BANG_)};
core.start_BANG_((() => {
const temp__23255__auto___1 = offline.share_meta();
if (squint_core.truth_(temp__23255__auto___1)) {
const copy_2 = temp__23255__auto___1;
return offline.transport(copy_2);
} else {
return http.transport()};

})());
download.start_BANG_();
rating.render_BANG_(core.report_error_BANG_);
moot.start_BANG_(core.report_error_BANG_);
picks.start_BANG_(({"answer-of": (function (id) {
return squint_core.get(squint_core.get(squint_core.deref(core.answers), id), "value");

}), "option-name": moot.answer_label, "on-answers-shown!": core.on_answers_shown_BANG_, "report!": core.report_error_BANG_}));
bindings.start_BANG_(core.report_error_BANG_);
tiers.start_BANG_();
viz.start_BANG_(core.report_error_BANG_);
statechart.start_BANG_(core.report_error_BANG_);
explore.start_BANG_(core.report_error_BANG_);
code_links.start_BANG_(core.report_error_BANG_);
diff.start_BANG_(core.report_error_BANG_);
highlight.start_BANG_(core.report_error_BANG_);
asks.start_BANG_(({"report!": core.report_error_BANG_, "rescan!": rescan_BANG_}));
reserved.start_BANG_(core.report_error_BANG_);
var after_morph_BANG_ = async function () {
rating.render_BANG_(core.report_error_BANG_);
(await rescan_BANG_(document.body));
code_links.after_morph_BANG_();
tiers.after_morph_BANG_();
download.after_morph_BANG_();
moot.after_morph_BANG_(core.report_error_BANG_);
picks.report_later_BANG_(core.report_error_BANG_);
bindings.after_morph_BANG_(core.report_error_BANG_);
(await asks.after_morph_BANG_());
return reserved.start_BANG_(core.report_error_BANG_);

};
morph.start_BANG_(({"before-morph!": asks.before_morph_BANG_, "after-morph!": after_morph_BANG_}));
if (squint_core.truth_(explore.explorable_QMARK_())) {
lint.start_BANG_(core.report_error_BANG_)};
if (squint_core.truth_((() => {
let and_31 = (() => {
const or_1_2 = explore.explorable_QMARK_();
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return statechart.present_QMARK_()};

})();
if (squint_core.truth_(and_31)) {
return (new URLSearchParams(location.search)).get("_check")} else {
return and_31};

})())) {
probe.start_BANG_(core.report_error_BANG_)};

export { rescan_BANG_, draw_questions_BANG_, after_morph_BANG_ }
