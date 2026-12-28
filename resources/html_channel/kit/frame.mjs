import * as squint_core from './squint-core.js';
import * as explore from './decide/explore.mjs';
import * as decide_DOT_explore from './decide/explore.mjs';
import * as probe from './decide/probe.mjs';
import * as decide_DOT_probe from './decide/probe.mjs';
import * as statechart from './decide/statechart.mjs';
import * as decide_DOT_statechart from './decide/statechart.mjs';
import * as viz from './decide/viz.mjs';
import * as decide_DOT_viz from './decide/viz.mjs';
var hc = window.htmlChannel;
var report_BANG_ = hc.reportError;
var tell_BANG_ = hc.tell;
var controls = function () {
return Array.from(document.querySelectorAll("[data-scrub], input, select, textarea")).filter((function (_PERCENT_1) {
return squint_core.not(_PERCENT_1.closest(".hc-timeline"));

}));

};
var checkable_QMARK_ = function (c) {
return squint_core.contains_QMARK_((new Set (["checkbox", "radio"])), c.type);

};
var value_of = function (c) {
if (squint_core.truth_(c.hasAttribute("data-scrub"))) {
return Number(c.getAttribute("aria-valuenow"))} else {
if (squint_core.truth_(checkable_QMARK_(c))) {
return c.checked} else {
if ("else") {
return c.value} else {
return null}}};

};
var set_value_BANG_ = function (c, v) {
if (!squint_core._EQ_(v, value_of(c))) {
if (squint_core.truth_(c.hasAttribute("data-scrub"))) {
const temp__23314__auto___1 = explore.target_of(report_BANG_, c, "data-target", c.dataset.target);
if (squint_core.truth_(temp__23314__auto___1)) {
const target_2 = temp__23314__auto___1;
return explore.emit_BANG_(target_2, "hc-state", (() => {
const G__160_3 = ({});
(G__160_3[c.dataset.scrub] = v);
return G__160_3;

})());
};
} else {
if (squint_core.truth_(checkable_QMARK_(c))) {
c.checked = v} else {
c.value = v};
for (let G__4 of squint_core.iterable(["input", "change"])) {
const type_5 = G__4;
c.dispatchEvent((new Event(type_5, ({"bubbles": true}))))
}
return null;
};
};

};
var max_name_length = 80;
var max_own_length = 200;
var squeezed = function (s, limit) {
return `${s??''}`.replaceAll((new RegExp("\\s+", "g")), " ").trim().slice(0, limit);

};
var label_text = function (c) {
const temp__23314__auto___1 = squint_core.first((() => {
const or_2_3 = c.labels;
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
return []};

})());
if (squint_core.truth_(temp__23314__auto___1)) {
const label_4 = temp__23314__auto___1;
const words_5 = label_4.cloneNode(true);
for (let G__6 of squint_core.iterable(words_5.querySelectorAll("output, input, select, textarea"))) {
const v_7 = G__6;
v_7.remove()
};
return squeezed(words_5.textContent, max_name_length);
};

};
var name_of = function (c) {
const or_1_2 = c.getAttribute("data-scrub");
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
const or_3_4 = c.getAttribute("aria-label");
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
const or_5_6 = squint_core.not_empty(label_text(c));
if (squint_core.truth_(or_5_6)) {
return or_5_6} else {
const or_7_8 = squint_core.not_empty(c.name);
if (squint_core.truth_(or_7_8)) {
return or_7_8} else {
const or_9_10 = squint_core.not_empty(c.id);
if (squint_core.truth_(or_9_10)) {
return or_9_10} else {
return "setting"};
};
};
};
};

};
var setting_text = function (c) {
if (("radio" === c.type)) {
if (squint_core.truth_(c.checked)) {
return `${((squint_core.truth_(c.name)) ? (`${c.name??''}${": "}`) : (""))??''}${(() => {
const or_1_2 = squint_core.not_empty(label_text(c));
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return c.value};

})()??''}`;
}} else {
if (("checkbox" === c.type)) {
return `${name_of(c)??''}${": "}${((squint_core.truth_(c.checked)) ? ("on") : ("off"))??''}`} else {
if ("else") {
return `${name_of(c)??''}${" = "}${squeezed(value_of(c), max_name_length)??''}`} else {
return null}}};

};
var settings_text = function () {
const own_1 = hc.ownState;
const parts_2 = controls().map(setting_text).filter(squint_core.some_QMARK_).concat(((!(own_1 == null)) ? ([JSON.stringify(own_1).slice(0, max_own_length)]) : ([])));
if (squint_core.truth_(squint_core.seq(parts_2))) {
return parts_2.join(", ");
};

};
var report_timer = squint_core.atom(null);
var unreported_QMARK_ = squint_core.atom(false);
var report_state_BANG_ = function () {
squint_core.reset_BANG_(unreported_QMARK_, false);
return tell_BANG_("state", ({"state": ({"controls": controls().map(value_of), "own": (() => {
const or_1_2 = hc.ownState;
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return null};

})()}), "settings": (() => {
const or_3_4 = settings_text();
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
return null};

})()}));

};
var state_changed_BANG_ = function () {
if (squint_core.truth_(squint_core.deref(report_timer))) {
return squint_core.reset_BANG_(unreported_QMARK_, true)} else {
report_state_BANG_();
return squint_core.reset_BANG_(report_timer, setTimeout((function () {
squint_core.reset_BANG_(report_timer, null);
if (squint_core.truth_(squint_core.deref(unreported_QMARK_))) {
return state_changed_BANG_();
};

}), 150));
};

};
var restore_BANG_ = function (p__161) {
const map___1_3 = p__161;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const saved_5 = squint_core.get(map___1_4, "controls");
const own_6 = squint_core.get(map___1_4, "own");
const set_controls_BANG__7 = (function () {
const cs_8 = controls();
const same_QMARK__9 = (() => {
const and_10_11 = Array.isArray(saved_5);
if (squint_core.truth_(and_10_11)) {
return squint_core._EQ_(squint_core.count(saved_5), squint_core.count(cs_8))} else {
return and_10_11};

})();
if (squint_core.truth_(same_QMARK__9)) {
for (let G__12 of squint_core.iterable(squint_core.map_indexed(squint_core.vector, cs_8))) {
const vec___13_16 = G__12;
const i_17 = squint_core.nth(vec___13_16, 0, null);
const c_18 = squint_core.nth(vec___13_16, 1, null);
set_value_BANG_(c_18, squint_core.get(saved_5, i_17))
}};
return same_QMARK__9;

});
const set_QMARK__19 = set_controls_BANG__7();
if (!(own_6 == null)) {
hc.ownState = own_6;
explore.emit_BANG_(document, "hc-restore", ({"state": own_6}))};
if (squint_core.truth_(set_QMARK__19)) {
return null} else {
return set_controls_BANG__7();
};

};
var follow_settings_BANG_ = function () {
hc.stateChanged = state_changed_BANG_;
for (let G__1 of squint_core.iterable(["input", "change"])) {
const type_2 = G__1;
document.addEventListener(type_2, state_changed_BANG_)
};
return document.addEventListener("hc-param", state_changed_BANG_, true);

};
var greeted = squint_core.atom(false);
var paused_before = squint_core.atom(null);
var set_hidden_BANG_ = function (hidden) {
if (squint_core.truth_(((squint_core.truth_(hidden)) ? ((squint_core.deref(paused_before) == null)) : (hidden)))) {
if (squint_core.truth_(squint_core.deref(unreported_QMARK_))) {
report_state_BANG_()};
squint_core.reset_BANG_(paused_before, squint_core.boolean$(hc.paused));
return explore.set_paused_BANG_(true);
} else {
if (((squint_core.not(hidden)) && (!(squint_core.deref(paused_before) == null)))) {
explore.set_paused_BANG_(squint_core.deref(paused_before));
return squint_core.reset_BANG_(paused_before, null);
} else {
return null}};

};
var on_message_BANG_ = function (e) {
if ((((window.parent === e.source)) && (("host" === (() => {
const G__162_1 = e.data;
if ((G__162_1 == null)) {
return null} else {
return G__162_1.hcFrame};

})())))) {
const map___2_4 = e.data;
const map___2_5 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___2_4))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___2_4))) ? (map___2_4) : (squint_core.seq_to_map_for_destructuring(map___2_4)))) : (map___2_4));
const hidden_6 = squint_core.get(map___2_5, "hidden");
const state_7 = squint_core.get(map___2_5, "state");
if (squint_core.truth_(squint_core.deref(greeted))) {
} else {
squint_core.reset_BANG_(greeted, true);
if (squint_core.truth_(state_7)) {
restore_BANG_(state_7)};
follow_settings_BANG_();
if (squint_core.truth_(state_7)) {
report_state_BANG_()}};
return set_hidden_BANG_(squint_core.boolean$(hidden_6));
};

};
var tell_height_BANG_ = function () {
return tell_BANG_("height", ({"height": Math.ceil(document.documentElement.getBoundingClientRect().height)}));

};
var start_BANG_ = function () {
document.documentElement.classList.add("hc-frame");
(new ResizeObserver(tell_height_BANG_)).observe(document.documentElement);
document.addEventListener("keydown", (function (e) {
if (((("Escape" === e.key)) && (squint_core.not(e.defaultPrevented)))) {
return tell_BANG_("leave", ({}));
};

}));
viz.start_BANG_(report_BANG_);
statechart.start_BANG_(report_BANG_);
explore.start_BANG_(report_BANG_);
window.addEventListener("message", on_message_BANG_);
tell_BANG_("ready", ({}));
if (squint_core.truth_(hc.checking)) {
return setTimeout((function () {
return probe.probe_BANG_((function (kind, message, source) {
return report_BANG_(kind, ((squint_core.truth_(message)) ? (message) : (source)));

})).then((function () {
return tell_BANG_("probed", ({}));

}));

}), 500);
};

};
start_BANG_();

export { restore_BANG_, max_name_length, set_hidden_BANG_, set_value_BANG_, follow_settings_BANG_, tell_height_BANG_, max_own_length, start_BANG_, checkable_QMARK_, paused_before, unreported_QMARK_, state_changed_BANG_, on_message_BANG_, report_BANG_, controls, hc, greeted, report_state_BANG_, settings_text, value_of, report_timer, tell_BANG_ }
