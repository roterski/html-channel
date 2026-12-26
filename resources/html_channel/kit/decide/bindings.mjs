import * as squint_core from '../squint-core.js';
import * as core from './core.mjs';
import * as decide_DOT_core from './core.mjs';
import * as moot from './moot.mjs';
import * as decide_DOT_moot from './moot.mjs';
import * as picks from './picks.mjs';
import * as decide_DOT_picks from './picks.mjs';
var selector = "[data-show-when], [data-class-when], [data-text-of], [data-sum]";
var settle_ms = 1500;
var words = function (s) {
return squint_core.vec(((squint_core.truth_(s)) ? (s) : ("")).trim().split(/\s+/).filter((function (_PERCENT_1) {
return (_PERCENT_1.length > 0);

})));

};
var parse_class_when = function (v) {
const i_1 = v.search(/\s:\s/);
if ((i_1 < 0)) {
return ({"error": "has no \" : \" between its terms and its classes"})} else {
const map___2_4 = moot.parse_terms(squint_core.subs(v, 0, i_1));
const map___2_5 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___2_4))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___2_4))) ? (map___2_4) : (squint_core.seq_to_map_for_destructuring(map___2_4)))) : (map___2_4));
const terms_6 = squint_core.get(map___2_5, "terms");
const error_7 = squint_core.get(map___2_5, "error");
const classes_8 = words(squint_core.subs(v, (i_1 + 3)));
if (squint_core.truth_(error_7)) {
return ({"error": error_7})} else {
if (squint_core.empty_QMARK_(classes_8)) {
return ({"error": "names no class after its \":\""})} else {
if ("else") {
return ({"terms": terms_6, "classes": classes_8})} else {
return null}}};
};

};
var holds_QMARK_ = function (terms) {
return squint_core.some((function (_PERCENT_1) {
return moot.term_holds_QMARK_(_PERCENT_1, moot.answer_values(squint_core.get(_PERCENT_1, "id")));

}), terms);

};
var option_value = function (el) {
const chosen_QMARK__1 = ((("BUTTON" === el.tagName)) ? (el.classList.contains("chosen")) : (((((("radio" === el.type)) || (("checkbox" === el.type)))) ? (el.checked) : ((("else") ? (null) : (null))))));
const raw_2 = ((!(chosen_QMARK__1 == null)) ? (((squint_core.truth_(chosen_QMARK__1)) ? ((() => {
const or_3_4 = el.getAttribute("data-value");
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
const G__24_5 = el.closest("label");
if ((G__24_5 == null)) {
return null} else {
return G__24_5.getAttribute("data-value")};
};

})()) : (null))) : (el.value));
const n_6 = ((squint_core.truth_(((squint_core.truth_(raw_2)) ? (squint_core.seq(raw_2.trim())) : (raw_2)))) ? (Number(raw_2)) : (null));
if (squint_core.truth_(((!(n_6 == null)) && (Number.isFinite(n_6))))) {
return n_6;
};

};
var sum_of = function (ids) {
const n_1 = squint_core.reduce(squint_core._PLUS_, 0, squint_core.keep(option_value, squint_core.mapcat(moot.controls, ids)));
return `${(Math.round((n_1 * 100)) / 100)}`;

};
var hidden_class = "hc-hidden-by-answer";
var text_of_answer = function (id) {
if (squint_core.truth_(picks.multi_QMARK_(id))) {
const labels_1 = squint_core.map((function (_PERCENT_1) {
return moot.answer_label(id, _PERCENT_1);

}), picks.in_order(id, squint_core.get(squint_core.get(squint_core.deref(core.answers), id), "value")));
return squint_core.into_array(((squint_core.truth_(picks.ranking_QMARK_(id))) ? (squint_core.map_indexed((function (i, l) {
return `${(i + 1)}${". "}${l??''}`;

}), labels_1)) : (labels_1))).join(", ");
} else {
const temp__23255__auto___2 = squint_core.some((function (_PERCENT_1) {
if (("checkbox" === _PERCENT_1.type)) {
return _PERCENT_1;
};

}), moot.controls(id));
if (squint_core.truth_(temp__23255__auto___2)) {
const box_3 = temp__23255__auto___2;
const label_4 = moot.radio_label(box_3);
if (squint_core.truth_((() => {
const and_5_6 = box_3.checked;
if (squint_core.truth_(and_5_6)) {
return !squint_core._EQ_(label_4, box_3)} else {
return and_5_6};

})())) {
return moot.text_of(label_4)} else {
return ""};
} else {
const v_7 = moot.answer_of(id);
if (squint_core._EQ_("", v_7)) {
return ""} else {
return moot.answer_label(id, v_7)};
};
};

};
var update_BANG_ = function () {
for (let G__1 of squint_core.iterable(Array.from(document.querySelectorAll(selector)))) {
const el_2 = G__1;
const temp__23314__auto___3 = el_2.getAttribute("data-show-when");
if (squint_core.truth_(temp__23314__auto___3)) {
const w_4 = temp__23314__auto___3;
const map___5_7 = moot.parse_terms(w_4);
const map___5_8 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___5_7))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___5_7))) ? (map___5_7) : (squint_core.seq_to_map_for_destructuring(map___5_7)))) : (map___5_7));
const terms_9 = squint_core.get(map___5_8, "terms");
if (squint_core.truth_(terms_9)) {
el_2.classList.toggle(hidden_class, squint_core.not(holds_QMARK_(terms_9)))}};
const temp__23314__auto___10 = el_2.getAttribute("data-class-when");
if (squint_core.truth_(temp__23314__auto___10)) {
const w_11 = temp__23314__auto___10;
const map___12_14 = parse_class_when(w_11);
const map___12_15 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___12_14))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___12_14))) ? (map___12_14) : (squint_core.seq_to_map_for_destructuring(map___12_14)))) : (map___12_14));
const terms_16 = squint_core.get(map___12_15, "terms");
const classes_17 = squint_core.get(map___12_15, "classes");
if (squint_core.truth_(terms_16)) {
const on_QMARK__18 = squint_core.boolean$(holds_QMARK_(terms_16));
for (let G__19 of squint_core.iterable(classes_17)) {
const c_20 = G__19;
el_2.classList.toggle(c_20, on_QMARK__18)
}}};
const temp__23314__auto___21 = (() => {
const G__25_22 = el_2.getAttribute("data-text-of");
const G__25_23 = (((G__25_22 == null)) ? (null) : (G__25_22.trim()));
if ((G__25_23 == null)) {
return null} else {
return squint_core.not_empty(G__25_23)};

})();
if (squint_core.truth_(temp__23314__auto___21)) {
const id_24 = temp__23314__auto___21;
const t_25 = text_of_answer(id_24);
if (!squint_core._EQ_(t_25, el_2.textContent)) {
el_2.textContent = t_25}};
const temp__23314__auto___26 = squint_core.not_empty(words(el_2.getAttribute("data-sum")));
if (squint_core.truth_(temp__23314__auto___26)) {
const ids_27 = temp__23314__auto___26;
const t_28 = sum_of(ids_27);
if (!squint_core._EQ_(t_28, el_2.textContent)) {
el_2.textContent = t_28}}
}
return null;

};
var answered_QMARK_ = function (id) {
return (core.els_for(id).length > 0);

};
var unanswered_ids = function (ids) {
return squint_core.vec(squint_core.remove(answered_QMARK_, ids));

};
var problems = function (el) {
const where_1 = (function (attr) {
return `${attr??''}${"=\""}${el.getAttribute(attr)??''}${"\""}`;

});
const missing_2 = (function (kind, attr, ids) {
return squint_core.lazy((function* () {
for (let G__3 of squint_core.iterable(unanswered_ids(ids))) {
const id_4 = G__3;
yield [kind, `${where_1(attr)??''}${" names \""}${id_4??''}${"\", which no data-decision control answers"}`];
}
return null;

}));

});
return squint_core.concat(((squint_core.truth_(el.hasAttribute("data-show-when"))) ? ((() => {
const map___5_7 = moot.parse_terms(el.getAttribute("data-show-when"));
const map___5_8 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___5_7))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___5_7))) ? (map___5_7) : (squint_core.seq_to_map_for_destructuring(map___5_7)))) : (map___5_7));
const terms_9 = squint_core.get(map___5_8, "terms");
const error_10 = squint_core.get(map___5_8, "error");
if (squint_core.truth_(error_10)) {
return [["attr", `${where_1("data-show-when")??''}${": "}${error_10??''}`]]} else {
return missing_2("attr", "data-show-when", squint_core.map("id", terms_9))};

})()) : (null)), ((squint_core.truth_(el.hasAttribute("data-class-when"))) ? ((() => {
const map___11_13 = parse_class_when(el.getAttribute("data-class-when"));
const map___11_14 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___11_13))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___11_13))) ? (map___11_13) : (squint_core.seq_to_map_for_destructuring(map___11_13)))) : (map___11_13));
const terms_15 = squint_core.get(map___11_14, "terms");
const error_16 = squint_core.get(map___11_14, "error");
if (squint_core.truth_(error_16)) {
return [["attr", `${where_1("data-class-when")??''}${" "}${error_16??''}`]]} else {
return missing_2("attr", "data-class-when", squint_core.map("id", terms_15))};

})()) : (null)), ((squint_core.truth_(el.hasAttribute("data-text-of"))) ? ((() => {
const id_17 = el.getAttribute("data-text-of").trim();
if (squint_core.empty_QMARK_(id_17)) {
return [["attr", "data-text-of names no ID"]]} else {
return missing_2("attr", "data-text-of", [id_17])};

})()) : (null)), ((squint_core.truth_(el.hasAttribute("data-sum"))) ? ((() => {
const ids_18 = words(el.getAttribute("data-sum"));
if (squint_core.empty_QMARK_(ids_18)) {
return [["attr", "data-sum names no ID"]]} else {
return missing_2("attr", "data-sum", ids_18)};

})()) : (null)), ((squint_core.truth_(el.hasAttribute("data-live"))) ? ((() => {
const ids_19 = words(el.getAttribute("data-live"));
if (squint_core.empty_QMARK_(ids_19)) {
return [["live", "data-live names no ID"]]} else {
return missing_2("live", "data-live", ids_19)};

})()) : (null)));

};
var report_problems_BANG_ = function (report_BANG_) {
for (let G__1 of squint_core.iterable(Array.from(document.querySelectorAll(`${selector??''}${", [data-live]"}`)))) {
const el_2 = G__1;
for (let G__3 of squint_core.iterable(problems(el_2))) {
const vec___4_7 = G__3;
const kind_8 = squint_core.nth(vec___4_7, 0, null);
const message_9 = squint_core.nth(vec___4_7, 1, null);
report_BANG_(kind_8, message_9, kind_8)
}
}
return null;

};
var report_later_BANG_ = function (report_BANG_) {
const later_1 = (function () {
return setTimeout((function () {
return report_problems_BANG_(report_BANG_);

}), settle_ms);

});
if (("complete" === document.readyState)) {
return later_1()} else {
return window.addEventListener("load", later_1, ({"once": true}))};

};
var after_morph_BANG_ = function (report_BANG_) {
return report_later_BANG_(report_BANG_);

};
var start_BANG_ = function (report_BANG_) {
core.on_answers_shown_BANG_(update_BANG_);
update_BANG_();
return report_later_BANG_(report_BANG_);

};

export { sum_of, update_BANG_, after_morph_BANG_, parse_class_when, report_later_BANG_, option_value, words, report_problems_BANG_, problems, unanswered_ids, start_BANG_, settle_ms, hidden_class, holds_QMARK_, answered_QMARK_, text_of_answer, selector }
