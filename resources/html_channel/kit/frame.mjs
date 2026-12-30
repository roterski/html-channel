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
if (((!(v == null)) && (!squint_core._EQ_(v, value_of(c))))) {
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
var max_settings_length = 1000;
var cut = function (s, limit) {
return s.slice(0, limit).replace((new RegExp("[\\uD800-\\uDBFF]$")), "");

};
var shortened = function (s, separator, limit) {
if ((squint_core.count(s) <= limit)) {
return s} else {
const end_1 = s.lastIndexOf(separator, (limit - squint_core.count(separator) - 1));
if ((end_1 > 0)) {
return `${s.slice(0, end_1)??''}${separator??''}${"…"}`} else {
return `${cut(s, (limit - 1))??''}${"…"}`};
};

};
var squeezed = function (s, limit) {
const words_1 = `${s??''}`.replaceAll((new RegExp("\\s+", "g")), " ").trim();
if ((squint_core.count(words_1) <= limit)) {
return words_1} else {
return `${cut(words_1, (limit - 1))??''}${"…"}`};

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
var accepted_state = function () {
const G__161_1 = hc.acceptedJson();
if ((G__161_1 == null)) {
return null} else {
return JSON.parse(G__161_1)};

};
var settings_text = function () {
const own_1 = accepted_state();
const parts_2 = controls().map(setting_text).filter(squint_core.some_QMARK_).concat(((!(own_1 == null)) ? ([shortened(JSON.stringify(own_1), ",", max_own_length)]) : ([])));
if (squint_core.truth_(squint_core.seq(parts_2))) {
return shortened(parts_2.join(", "), ", ", max_settings_length);
};

};
var reader_state = function () {
const own_1 = accepted_state();
return ({"controls": controls().map(value_of), "own": ((!(own_1 == null)) ? (own_1) : (null)), "ownSaved": !(hc.acceptedJson() == null)});

};
var max_message_length = 16384;
var long_text_QMARK_ = function (v) {
if (squint_core.string_QMARK_(v)) {
return (squint_core.count(v) > max_name_length)} else {
return false};

};
var fitted_BANG_ = function (p__162) {
const map___1_3 = p__162;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const state_5 = squint_core.get(map___1_4, "state");
const settings_6 = squint_core.get(map___1_4, "settings");
const message_7 = (function (values) {
return ({"state": squint_core.assoc(state_5, "controls", values), "settings": settings_6});

});
const fits_QMARK__8 = (function (values) {
return (squint_core.count(JSON.stringify(squint_core.assoc(message_7(values), "hcFrame", "state"))) <= max_message_length);

});
const all_9 = squint_core.get(state_5, "controls");
if (squint_core.not(fits_QMARK__8(all_9.map((function (_PERCENT_1) {
if (squint_core.truth_(long_text_QMARK_(_PERCENT_1))) {
return null} else {
return _PERCENT_1};

}))))) {
report_BANG_("js", `${"the values of "}${squint_core.count(all_9)??''}${" controls are too many to keep, so they are lost when the reader leaves: "}${"use fewer controls, or keep what they set with saveState"}`);
return message_7([]);
} else {
let values_10 = all_9;
while(true){
if (squint_core.truth_(fits_QMARK__8(values_10))) {
return message_7(values_10)} else {
const sizes_11 = values_10.map((function (_PERCENT_1) {
if (squint_core.truth_(long_text_QMARK_(_PERCENT_1))) {
return squint_core.count(_PERCENT_1)} else {
return 0};

}));
const i_12 = sizes_11.indexOf(squint_core.apply(squint_core.max, sizes_11));
report_BANG_("js", `${"the text in \""}${name_of(squint_core.get(controls(), i_12))??''}${"\" is too long to keep, so it is lost when the reader "}${"leaves; the other settings are kept"}`);
let G__13 = values_10.map((function (v, j) {
if (squint_core._EQ_(i_12, j)) {
return null} else {
return v};

}));
values_10 = G__13;
continue;
};
;break;
}
};

};
var paused_before = squint_core.atom(null);
var report_timer = squint_core.atom(null);
var unreported_QMARK_ = squint_core.atom(false);
var known_state = squint_core.atom(null);
var report_state_BANG_ = function () {
const state_1 = reader_state();
squint_core.reset_BANG_(unreported_QMARK_, false);
squint_core.reset_BANG_(known_state, JSON.stringify(state_1));
return tell_BANG_("state", fitted_BANG_(({"state": state_1, "settings": (() => {
const or_2_3 = settings_text();
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
return null};

})()})));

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
var restore_BANG_ = function (p__163) {
const map___1_3 = p__163;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const saved_5 = squint_core.get(map___1_4, "controls");
const own_6 = squint_core.get(map___1_4, "own");
const own_saved_7 = squint_core.get(map___1_4, "ownSaved");
const set_controls_BANG__8 = (function () {
const cs_9 = controls();
const same_QMARK__10 = (() => {
const and_11_12 = Array.isArray(saved_5);
if (squint_core.truth_(and_11_12)) {
return squint_core._EQ_(squint_core.count(saved_5), squint_core.count(cs_9))} else {
return and_11_12};

})();
if (squint_core.truth_(same_QMARK__10)) {
for (let G__13 of squint_core.iterable(squint_core.map_indexed(squint_core.vector, cs_9))) {
const vec___14_17 = G__13;
const i_18 = squint_core.nth(vec___14_17, 0, null);
const c_19 = squint_core.nth(vec___14_17, 1, null);
set_value_BANG_(c_19, squint_core.get(saved_5, i_18))
}};
return same_QMARK__10;

});
const set_QMARK__20 = set_controls_BANG__8();
if (squint_core.truth_(((squint_core.truth_(own_saved_7)) ? (own_saved_7) : (!(own_6 == null))))) {
hc.saveState(own_6);
explore.emit_BANG_(document, "hc-restore", ({"state": own_6}))};
if (squint_core.truth_(set_QMARK__20)) {
return null} else {
return set_controls_BANG__8();
};

};
var look_again_ms = 1000;
var settings_json = function () {
return JSON.stringify(reader_state());

};
var changed_unseen_QMARK_ = function () {
const and_1_2 = hc.touched;
if (squint_core.truth_(and_1_2)) {
return !squint_core._EQ_(squint_core.deref(known_state), settings_json())} else {
return and_1_2};

};
var report_untold_BANG_ = function () {
if (squint_core.truth_((() => {
const or_1_2 = squint_core.deref(unreported_QMARK_);
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return changed_unseen_QMARK_()};

})())) {
return report_state_BANG_();
};

};
var look_again_BANG_ = function () {
if (squint_core.truth_(changed_unseen_QMARK_())) {
return state_changed_BANG_();
};

};
var follow_settings_BANG_ = function () {
squint_core.reset_BANG_(known_state, settings_json());
hc.stateChanged = state_changed_BANG_;
hc.settingsJson = settings_json;
hc.reportUnseen = look_again_BANG_;
document.addEventListener("click", (function (_) {
return setTimeout(look_again_BANG_, 0);

}), true);
for (let G__1 of squint_core.iterable(["input", "change"])) {
const type_2 = G__1;
document.addEventListener(type_2, (function (e) {
if (squint_core.truth_((() => {
const or_3_4 = e.isTrusted;
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
return hc.readerActed};

})())) {
return state_changed_BANG_();
};

}))
};
setInterval((function () {
if ((squint_core.deref(paused_before) == null)) {
return look_again_BANG_();
};

}), look_again_ms);
return document.addEventListener("hc-param", (function (_) {
if (squint_core.truth_(hc.readerActed)) {
return state_changed_BANG_();
};

}), true);

};
var greeted = squint_core.atom(false);
var set_hidden_BANG_ = function (hidden) {
if (squint_core.truth_(((squint_core.truth_(hidden)) ? ((squint_core.deref(paused_before) == null)) : (hidden)))) {
report_untold_BANG_();
squint_core.reset_BANG_(paused_before, squint_core.boolean$(hc.paused));
return explore.set_paused_BANG_(true);
} else {
if (((squint_core.not(hidden)) && (!(squint_core.deref(paused_before) == null)))) {
explore.set_paused_BANG_(squint_core.deref(paused_before));
return squint_core.reset_BANG_(paused_before, null);
} else {
return null}};

};
var take_greeting_BANG_ = function (p__164) {
const map___1_3 = p__164;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const hidden_5 = squint_core.get(map___1_4, "hidden");
const state_6 = squint_core.get(map___1_4, "state");
if (squint_core.truth_(squint_core.deref(greeted))) {
} else {
squint_core.reset_BANG_(greeted, true);
try{
if (squint_core.truth_(state_6)) {
restore_BANG_(state_6)};
follow_settings_BANG_();
if (squint_core.truth_(state_6)) {
report_state_BANG_()}}
finally{
hc.admitReader()}
};
return set_hidden_BANG_(squint_core.boolean$(hidden_5));

};
var answer_ask_BANG_ = function (p__165) {
const map___1_3 = p__165;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const id_5 = squint_core.get(map___1_4, "id");
if (squint_core.truth_(squint_core.deref(greeted))) {
report_untold_BANG_()};
return tell_BANG_("settled", ({"id": id_5}));

};
var on_message_BANG_ = function (e) {
if ((window.parent === e.source)) {
const G__166_1 = (() => {
const G__167_2 = e.data;
if ((G__167_2 == null)) {
return null} else {
return G__167_2.hcFrame};

})();
switch (G__166_1) {case "host":
return take_greeting_BANG_(e.data);

break;
case "ask":
return answer_ask_BANG_(e.data);

break;
};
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
hc.kitStarted = true;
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

export { restore_BANG_, max_name_length, set_hidden_BANG_, max_settings_length, look_again_ms, max_message_length, set_value_BANG_, follow_settings_BANG_, tell_height_BANG_, max_own_length, look_again_BANG_, reader_state, start_BANG_, known_state, checkable_QMARK_, paused_before, unreported_QMARK_, state_changed_BANG_, on_message_BANG_, report_BANG_, controls, hc, greeted, report_state_BANG_, settings_text, value_of, report_timer, tell_BANG_ }
