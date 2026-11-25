import * as squint_core from '../squint-core.js';
import * as core from './core.mjs';
import * as decide_DOT_core from './core.mjs';
var reserved = ({"deeper": "Deeper requests", "ask": "asks (decide.asks)", "sources": "the code-link settings recorded on Done", "hunks": "the diff hunk map recorded on Done", "moot": "the links that held at Done", "asks": "the asks still open at Done"});
var settle_ms = 1500;
var misused_ids = function () {
return squint_core.frequencies(squint_core.lazy((function* () {
for (let G__1 of squint_core.iterable(Array.from(document.querySelectorAll("[data-decision]")))) {
const el_2 = G__1;
const id_3 = el_2.dataset.decision;
if (squint_core.truth_((yield* (function* () {
const or_4_5 = squint_core.get(reserved, id_3);
if (squint_core.truth_(or_4_5)) {
return or_4_5} else {
if (("status" === id_3)) {
return squint_core.not(((("BUTTON" === el_2.tagName)) && (el_2.hasAttribute("data-choice"))))} else {
return false}};

})()))) {
yield id_3;}
}
return null;

})));

};
var report_misused_BANG_ = function (report_BANG_) {
for (let G__1 of squint_core.iterable(Object.entries(misused_ids()))) {
const vec___2_5 = G__1;
const id_6 = squint_core.nth(vec___2_5, 0, null);
const n_7 = squint_core.nth(vec___2_5, 1, null);
report_BANG_("reserved-id", `${n_7??''}${" control(s) use data-decision=\""}${id_6??''}${"\", which the kit reserves for "}${(() => {
const or_8_9 = squint_core.get(reserved, id_6);
if (squint_core.truth_(or_8_9)) {
return or_8_9} else {
return "the Done button"};

})()??''}${", so they save no answer: give them another ID"}`, id_6)
}
return null;

};
var start_BANG_ = function (report_BANG_) {
const later_1 = (function () {
return setTimeout((function () {
return report_misused_BANG_(report_BANG_);

}), settle_ms);

});
if (("complete" === document.readyState)) {
return later_1()} else {
return window.addEventListener("load", later_1)};

};

export { reserved, settle_ms, misused_ids, report_misused_BANG_, start_BANG_ }
