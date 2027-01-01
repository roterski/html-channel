import * as squint_core from '../squint-core.js';
import * as str from '../squint-string.js';
import * as clojure_DOT_string from '../squint-string.js';
import * as asks from './asks.mjs';
import * as decide_DOT_asks from './asks.mjs';
import * as core from './core.mjs';
import * as decide_DOT_core from './core.mjs';
import * as engine from './../path_dependent/engine.mjs';
import * as path_dependent_DOT_engine from './../path_dependent/engine.mjs';
import * as types from './../path_dependent/types.mjs';
import * as path_dependent_DOT_types from './../path_dependent/types.mjs';
import * as visit from './../path_dependent/visit.mjs';
import * as path_dependent_DOT_visit from './../path_dependent/visit.mjs';
var state = squint_core.atom(({"visit": null, "version": 0, "confidence": false, "places": ({}), "drafts": ({}), "attendance": null}));
var rescan_block_BANG_ = squint_core.atom(null);
var sections = (new Map());
var host = function () {
return document.querySelector("[data-interview]");

};
var checking_QMARK_ = function () {
return !((new URLSearchParams(location.search)).get("_check") == null);

};
var from_json = function (x) {
if (squint_core.array_QMARK_(x)) {
return squint_core.mapv(from_json, x)} else {
if (((!(x == null)) && (("object" === (typeof x))))) {
if (squint_core.truth_(Array.isArray(x["$set"]))) {
return squint_core.set(x["$set"])} else {
return squint_core.reduce((function (m, p__88) {
const vec___1_4 = p__88;
const k_5 = squint_core.nth(vec___1_4, 0, null);
const v_6 = squint_core.nth(vec___1_4, 1, null);
return squint_core.assoc(m, k_5, from_json(v_6));

}), ({}), Object.entries(x))}} else {
if ("else") {
return x} else {
return null}}};

};
var questions = function () {
return squint_core.get_in(squint_core.deref(state), ["visit", "structure", "questions"]);

};
var question_by_id = function (id) {
return squint_core.some((function (_PERCENT_1) {
if (squint_core._EQ_(id, squint_core.get(_PERCENT_1, "id"))) {
return _PERCENT_1;
};

}), questions());

};
var option_mark = function (i) {
if ((i < 26)) {
return String.fromCharCode((65 + i))} else {
return `${option_mark((Math.floor((i / 26)) - 1))??''}${String.fromCharCode((65 + squint_core.mod(i, 26)))??''}`};

};
var option_name = function (question, wording, id) {
const i_1 = squint_core.get(question, "options").findIndex((function (_PERCENT_1) {
return squint_core._EQ_(id, squint_core.get(_PERCENT_1, "id"));

}));
return `${squint_core.get(question, "number")??''}${option_mark(i_1)??''}${", "}${squint_core.get(squint_core.nth(squint_core.get(wording, "options"), i_1), "label")??''}`;

};
var option_anchor = function (question, option_id) {
return `${squint_core.get(question, "id")??''}${"="}${option_id??''}`;

};
var place_option_fold_BANG_ = function (choice, control, question, wording, option_id) {
const anchor_3 = option_anchor(question, option_id);
const map___1_4 = asks.named_fold_BANG_(anchor_3, option_name(question, wording, option_id));
const map___1_5 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_4))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_4))) ? (map___1_4) : (squint_core.seq_to_map_for_destructuring(map___1_4)))) : (map___1_4));
const toggle_6 = squint_core.get(map___1_5, "toggle");
const panel_7 = squint_core.get(map___1_5, "panel");
control.after(toggle_6);
choice.append(panel_7);
if (squint_core.truth_(squint_core.get(asks.answers_in(anchor_3), "unseen?"))) {
return asks.set_open_BANG_(anchor_3, true);
};

};
var put_option_folds_away_BANG_ = function (question, wording) {
const map___1_3 = sections.get(squint_core.get(question, "id"));
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const undrawn_5 = squint_core.get(map___1_4, "undrawn");
for (let G__6 of squint_core.iterable(squint_core.get(question, "options"))) {
const map___7_9 = G__6;
const map___7_10 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___7_9))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___7_9))) ? (map___7_9) : (squint_core.seq_to_map_for_destructuring(map___7_9)))) : (map___7_9));
const option_id_11 = squint_core.get(map___7_10, "id");
const map___12_14 = asks.named_fold_BANG_(option_anchor(question, option_id_11), option_name(question, wording, option_id_11));
const map___12_15 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___12_14))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___12_14))) ? (map___12_14) : (squint_core.seq_to_map_for_destructuring(map___12_14)))) : (map___12_14));
const toggle_16 = squint_core.get(map___12_15, "toggle");
const panel_17 = squint_core.get(map___12_15, "panel");
undrawn_5.append(toggle_16, panel_17)
}
return null;

};
var draw_option_replies_BANG_ = function (id) {
const temp__23314__auto___1 = (() => {
const G__89_2 = sections.get(id);
const G__89_3 = (((G__89_2 == null)) ? (null) : (squint_core.get(G__89_2, "body")));
if ((G__89_3 == null)) {
return null} else {
return G__89_3.querySelector(".hc-iv-replies")};

})();
if (squint_core.truth_(temp__23314__auto___1)) {
const said_4 = temp__23314__auto___1;
const question_5 = question_by_id(id);
const replied_6 = squint_core.filter((function (_PERCENT_1) {
return (squint_core.get(asks.answers_in(option_anchor(question_5, squint_core.get(_PERCENT_1, "id"))), "answers") > 0);

}), squint_core.get(question_5, "options"));
said_4.textContent = ((squint_core.truth_(squint_core.seq(replied_6))) ? (`${"Reply about "}${str.join("; ", squint_core.map((function (_PERCENT_1) {
return asks.labels.get(option_anchor(question_5, squint_core.get(_PERCENT_1, "id")));

}), replied_6))??''}`) : (""));
return said_4.classList.toggle("hc-ask-unseen", squint_core.boolean$(squint_core.some((function (_PERCENT_1) {
return squint_core.get(asks.answers_in(option_anchor(question_5, squint_core.get(_PERCENT_1, "id"))), "unseen?");

}), replied_6)));
};

};
var saved_answers = function (structure, kept) {
return squint_core.reduce((function (saved, p__90) {
const map___1_3 = p__90;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const id_5 = squint_core.get(map___1_4, "id");
const map___6_8 = (() => {
const or_9_10 = squint_core.get(kept, id_5);
if (squint_core.truth_(or_9_10)) {
return or_9_10} else {
return ({})};

})();
const map___6_11 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___6_8))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___6_8))) ? (map___6_8) : (squint_core.seq_to_map_for_destructuring(map___6_8)))) : (map___6_8));
const value_12 = squint_core.get(map___6_11, "value");
const wording_13 = squint_core.get(map___6_11, "wording");
const skipped_14 = squint_core.get(map___6_11, "skipped");
if ((wording_13 == null)) {
return saved} else {
if (squint_core.truth_(skipped_14)) {
return squint_core.assoc_in(saved, ["skipped", id_5], wording_13)} else {
if ((value_12 == null)) {
return saved} else {
if ("else") {
return squint_core.assoc_in(squint_core.assoc_in(saved, ["answers", id_5], value_12), ["wordings", id_5], wording_13)} else {
return null}}}};

}), ({"answers": ({}), "wordings": ({}), "skipped": ({})}), squint_core.get(structure, "questions"));

};
var held = function (visit) {
return squint_core.select_keys(visit, ["answers", "wordings", "skipped"]);

};
var standing = function (id) {
const map___1_3 = squint_core.get(squint_core.deref(state), "visit");
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const v_5 = map___1_4;
const skipped_6 = squint_core.get(map___1_4, "skipped");
const structure_7 = squint_core.get(map___1_4, "structure");
const answers_8 = visit.standing_answers(v_5);
if (squint_core.contains_QMARK_(answers_8, id)) {
return "answered"} else {
if (((squint_core.contains_QMARK_(skipped_6, id)) && (squint_core._EQ_(squint_core.get(skipped_6, id), engine.wording(structure_7, answers_8, id))))) {
return "skipped"} else {
return null}};

};
var applicable = function () {
const v_1 = squint_core.get(squint_core.deref(state), "visit");
return squint_core.get(engine.path(squint_core.get(v_1, "structure"), visit.standing_answers(v_1)), "applicable");

};
var next_place = function () {
return (squint_core.reduce(squint_core.max, 0, Object.values(squint_core.get(squint_core.deref(state), "places"))) + 1);

};
var show_visit_BANG_ = function (v) {
const shown_1 = squint_core.get(v, "shown");
const before_2 = squint_core.get_in(squint_core.deref(state), ["visit", "shown"]);
squint_core.swap_BANG_(state, squint_core.assoc, "visit", v);
if (((!("end" === shown_1)) && (((!squint_core._EQ_(before_2, shown_1)) && ((standing(shown_1) == null)))))) {
squint_core.swap_BANG_(state, squint_core.assoc_in, ["places", shown_1], next_place());
const draft_3 = squint_core.get(squint_core.get(squint_core.deref(state), "drafts"), shown_1);
if (!(draft_3 == null)) {
squint_core.swap_BANG_(state, squint_core.update, "visit", visit.enter, draft_3);
return squint_core.swap_BANG_(state, squint_core.update, "drafts", squint_core.dissoc, shown_1);
};
};

};
var sync_visit_BANG_ = function () {
const map___1_3 = squint_core.deref(state);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const v_5 = squint_core.get(map___1_4, "visit");
const places_6 = squint_core.get(map___1_4, "places");
const saved_7 = saved_answers(squint_core.get(v_5, "structure"), squint_core.deref(core.answers));
if (squint_core._EQ_(saved_7, held(v_5))) {
return null} else {
for (let G__8 of squint_core.iterable(squint_core.get(squint_core.get(v_5, "structure"), "questions"))) {
const map___9_11 = G__8;
const map___9_12 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___9_11))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___9_11))) ? (map___9_11) : (squint_core.seq_to_map_for_destructuring(map___9_11)))) : (map___9_11));
const id_13 = squint_core.get(map___9_12, "id");
const place_14 = squint_core.get(squint_core.get(squint_core.deref(core.answers), id_13), "place");
if (squint_core.truth_(((squint_core.truth_(place_14)) ? ((squint_core.get(places_6, id_13) == null)) : (place_14)))) {
squint_core.swap_BANG_(state, squint_core.assoc_in, ["places", id_13], place_14)}
};
return show_visit_BANG_(visit.resume(squint_core.get(v_5, "structure"), saved_7));
};

};
var outcomes = function () {
const v_5 = squint_core.get(squint_core.deref(state), "visit");
const map___1_6 = v_5;
const map___1_7 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_6))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_6))) ? (map___1_6) : (squint_core.seq_to_map_for_destructuring(map___1_6)))) : (map___1_6));
const structure_8 = squint_core.get(map___1_7, "structure");
const map___3_9 = engine.path(structure_8, visit.standing_answers(v_5));
const map___3_10 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___3_9))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___3_9))) ? (map___3_9) : (squint_core.seq_to_map_for_destructuring(map___3_9)))) : (map___3_9));
const effective_11 = squint_core.get(map___3_10, "effective");
const applies_12 = squint_core.set(applicable());
const end_QMARK__13 = squint_core.every_QMARK_(standing, applies_12);
return squint_core.reduce((function (m, p__91) {
const map___14_16 = p__91;
const map___14_17 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___14_16))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___14_16))) ? (map___14_16) : (squint_core.seq_to_map_for_destructuring(map___14_16)))) : (map___14_16));
const guard_18 = squint_core.get(map___14_17, "when");
const id_19 = squint_core.get(map___14_17, "id");
return squint_core.assoc(m, id_19, ((squint_core.contains_QMARK_(applies_12, id_19)) ? ((() => {
const or_20_21 = standing(id_19);
if (squint_core.truth_(or_20_21)) {
return or_20_21} else {
return "not-reached"};

})()) : (((squint_core.truth_(((end_QMARK__13) ? (end_QMARK__13) : (((!(guard_18 == null)) && (squint_core.false_QMARK_(engine.evaluate(structure_8, effective_11, guard_18)))))))) ? ("not-asked") : ((("else") ? ("not-reached") : (null)))))));

}), ({}), squint_core.get(structure_8, "questions"));

};
var moot_report = function () {
const not_asked_1 = squint_core.filter((function (_PERCENT_1) {
return ("not-asked" === squint_core.second(_PERCENT_1));

}), Object.entries(outcomes()));
if (squint_core.truth_(squint_core.seq(not_asked_1))) {
return squint_core.reduce((function (m, p__92) {
const vec___2_5 = p__92;
const id_6 = squint_core.nth(vec___2_5, 0, null);
return squint_core.assoc(m, id_6, ({"when": "", "reason": "its condition didn't hold"}));

}), ({}), not_asked_1);
};

};
var el_BANG_ = asks.el_BANG_;
var button_BANG_ = function (cls, text, on_click) {
const b_1 = el_BANG_("button", ({"type": "button", "class": cls}), text);
b_1.addEventListener("click", on_click);
return b_1;

};
var html_block_BANG_ = function (cls, html) {
return el_BANG_("div", ({"class": cls}), asks.parse_html(html));

};
var kept_value = function (id) {
return squint_core.get(squint_core.get(squint_core.deref(core.answers), id), "value");

};
var note_id = function (id) {
return `${id??''}-note`;

};
var note_of = function (id) {
const note_1 = kept_value(note_id(id));
if (squint_core.truth_(((squint_core.string_QMARK_(note_1)) && (squint_core.seq(note_1.trim()))))) {
return note_1;
};

};
var raw_wording = function (question) {
const raw_1 = (function (_PERCENT_1) {
if (squint_core.string_QMARK_(_PERCENT_1)) {
return _PERCENT_1} else {
return squint_core.nth(_PERCENT_1, 2)};

});
return ({"text": raw_1(squint_core.get(question, "text")), "options": squint_core.mapv((function (o) {
return ({"id": squint_core.get(o, "id"), "label": raw_1(squint_core.get(o, "label"))});

}), (() => {
const or_2_3 = squint_core.get(question, "options");
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
return []};

})())});

};
var wording_of = function (question) {
const v_1 = squint_core.get(squint_core.deref(state), "visit");
const or_2_3 = engine.wording(squint_core.get(v_1, "structure"), visit.standing_answers(v_1), squint_core.get(question, "id"));
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
return raw_wording(question)};

};
var number_BANG_ = function (question) {
return el_BANG_("span", ({"class": "hc-iv-number"}), `${squint_core.get(question, "number")??''}${"."}`);

};
var answer_text = function (question, wording, value) {
const G__93_1 = squint_core.get(question, "type");
switch (G__93_1) {case "single-choice":
return option_name(question, wording, value);

break;
case "multi-choice":
if (squint_core.empty_QMARK_(value)) {
return "None of them"} else {
return str.join("; ", squint_core.map((function (_PERCENT_1) {
return option_name(question, wording, _PERCENT_1);

}), value))};

break;
case "range":
return types.plain_decimal(value);

break;
default:
return value};

};
var confidence_row_BANG_ = function (id) {
const decision_1 = `${id??''}-confidence`;
const row_2 = el_BANG_("span", ({"class": "hc-iv-confidence", "data-ask": "off", "role": "group", "aria-label": "How sure are you?"}), "How sure? ");
for (let G__3 of squint_core.iterable(["high", "medium", "low"])) {
const level_4 = G__3;
const b_5 = el_BANG_("button", ({"type": "button", "data-decision": decision_1, "data-choice": level_4}), level_4);
b_5.classList.toggle("chosen", squint_core._EQ_(level_4, kept_value(decision_1)));
row_2.append(b_5)
};
return row_2;

};
var line_BANG_ = function (p__94, wording, outcome) {
const map___1_3 = p__94;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const question_5 = map___1_4;
const id_6 = squint_core.get(map___1_4, "id");
const note_7 = note_of(id_6);
const skipped_QMARK__8 = ("skipped" === outcome);
return el_BANG_("div", ({"class": "hc-iv-line"}), el_BANG_("span", ({"class": "hc-iv-asked"}), number_BANG_(question_5), " ", squint_core.get(wording, "text")), el_BANG_("span", ({"class": `hc-iv-answer${((skipped_QMARK__8) ? (" hc-iv-skipped") : (null))??''}`}), ((!skipped_QMARK__8) ? (answer_text(question_5, wording, squint_core.get_in(squint_core.deref(state), ["visit", "answers", id_6]))) : (((squint_core.truth_(note_7)) ? ("Answered in a note") : ((("else") ? ("Skipped") : (null))))))), ((squint_core.truth_(note_7)) ? (el_BANG_("span", ({"class": "hc-iv-said"}), `${"“"}${note_7??''}${"”"}`)) : (null)), el_BANG_("span", ({"class": "hc-iv-replies"})), ((squint_core.truth_((() => {
const and_9_10 = squint_core.get(squint_core.deref(state), "confidence");
if (squint_core.truth_(and_9_10)) {
return !skipped_QMARK__8} else {
return and_9_10};

})())) ? (confidence_row_BANG_(id_6)) : (null)), button_BANG_("hc-iv-change", "Change", (function (_) {
return change_BANG_(id_6);

})));

};
var option_buttons_BANG_ = function (question, wording, entry) {
const group_1 = el_BANG_("div", ({"class": "hc-iv-options", "role": "group", "aria-label": squint_core.get(wording, "text")}));
for (let G__2 of squint_core.iterable(squint_core.map_indexed(squint_core.vector, squint_core.get(question, "options")))) {
const vec___3_8 = G__2;
const i_9 = squint_core.nth(vec___3_8, 0, null);
const map___6_10 = squint_core.nth(vec___3_8, 1, null);
const map___6_11 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___6_10))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___6_10))) ? (map___6_10) : (squint_core.seq_to_map_for_destructuring(map___6_10)))) : (map___6_10));
const id_12 = squint_core.get(map___6_11, "id");
const detail_13 = squint_core.get(map___6_11, "detail");
const recommended_14 = squint_core.get(map___6_11, "recommended");
const b_15 = button_BANG_("hc-iv-option", option_name(question, wording, id_12), (function (_) {
return answer_now_BANG_(id_12);

}));
b_15.setAttribute("aria-pressed", `${squint_core._EQ_(id_12, entry)}`);
if (squint_core.truth_(recommended_14)) {
b_15.append(el_BANG_("span", ({"class": "hc-iv-recommended"}), " (recommended)"))};
const choice_16 = el_BANG_("div", ({"class": "hc-iv-choice"}), b_15, ((squint_core.truth_(detail_13)) ? (html_block_BANG_("hc-iv-detail", detail_13)) : (null)));
place_option_fold_BANG_(choice_16, b_15, question, wording, id_12);
group_1.append(choice_16)
};
return group_1;

};
var tick_boxes_BANG_ = function (question, wording, entry) {
const group_1 = el_BANG_("div", ({"class": "hc-iv-options", "role": "group", "aria-label": squint_core.get(wording, "text")}));
const most_2 = (() => {
const or_3_4 = squint_core.get(question, "max");
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
return squint_core.count(squint_core.get(question, "options"))};

})();
const boxes_5 = [];
const limit_BANG__6 = (function () {
const full_QMARK__7 = (squint_core.count(squint_core.filter((function (_PERCENT_1) {
return _PERCENT_1.checked;

}), boxes_5)) >= most_2);
for (let G__8 of squint_core.iterable(boxes_5)) {
const b_9 = G__8;
b_9.disabled = ((full_QMARK__7) ? (squint_core.not(b_9.checked)) : (full_QMARK__7))
}
return null;

});
for (let G__10 of squint_core.iterable(squint_core.get(question, "options"))) {
const map___11_13 = G__10;
const map___11_14 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___11_13))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___11_13))) ? (map___11_13) : (squint_core.seq_to_map_for_destructuring(map___11_13)))) : (map___11_13));
const id_15 = squint_core.get(map___11_14, "id");
const detail_16 = squint_core.get(map___11_14, "detail");
const recommended_17 = squint_core.get(map___11_14, "recommended");
const box_18 = el_BANG_("input", ({"type": "checkbox", "value": id_15}));
const label_19 = el_BANG_("label", ({}), box_18, " ", option_name(question, wording, id_15), ((squint_core.truth_(recommended_17)) ? (el_BANG_("span", ({"class": "hc-iv-recommended"}), " (recommended)")) : (null)));
const choice_20 = el_BANG_("div", ({"class": "hc-iv-choice"}), label_19, ((squint_core.truth_(detail_16)) ? (html_block_BANG_("hc-iv-detail", detail_16)) : (null)));
box_18.checked = squint_core.contains_QMARK_(((squint_core.truth_(entry)) ? (entry) : (squint_core.set([]))), id_15);
box_18.addEventListener("change", (function (_) {
const ticked_21 = squint_core.set(squint_core.map((function (_PERCENT_1) {
return _PERCENT_1.value;

}), squint_core.filter((function (_PERCENT_1) {
return _PERCENT_1.checked;

}), boxes_5)));
squint_core.swap_BANG_(state, squint_core.update, "visit", visit.enter, ticked_21);
return limit_BANG__6();

}));
boxes_5.push(box_18);
place_option_fold_BANG_(choice_20, label_19, question, wording, id_15);
group_1.append(choice_20)
};
limit_BANG__6();
return group_1;

};
var typed_field_BANG_ = function (question, wording, entry) {
const number_QMARK__1 = ("range" === squint_core.get(question, "type"));
const field_2 = el_BANG_(((number_QMARK__1) ? ("input") : ("textarea")), squint_core.merge(({"class": "hc-iv-field", "aria-label": squint_core.get(wording, "text")}), ((number_QMARK__1) ? (({"type": "text", "inputmode": "decimal", "autocomplete": "off"})) : (({"rows": "3"})))));
field_2.value = ((squint_core.truth_(entry)) ? (entry) : (""));
field_2.addEventListener("input", (function (_) {
return squint_core.swap_BANG_(state, squint_core.update, "visit", visit.enter, field_2.value);

}));
if (number_QMARK__1) {
field_2.addEventListener("keydown", (function (e) {
if (("Enter" === e.key)) {
return settle_BANG_("answer");
};

}))};
return field_2;

};
var card_BANG_ = function (p__95, wording) {
const map___1_3 = p__95;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const question_5 = map___1_4;
const id_6 = squint_core.get(map___1_4, "id");
const type_7 = squint_core.get(map___1_4, "type");
const evidence_8 = squint_core.get(map___1_4, "evidence");
const entry_9 = squint_core.get_in(squint_core.deref(state), ["visit", "entry"]);
const outcome_10 = ((squint_core.truth_(checking_QMARK_())) ? (null) : (standing(id_6)));
const choice_QMARK__11 = ("single-choice" === type_7);
const note_12 = el_BANG_("textarea", ({"class": "hc-iv-note", "rows": "2", "data-decision": note_id(id_6), "placeholder": "Note, or an answer in your own words", "aria-label": "Note, or an answer in your own words"}));
const skip_13 = button_BANG_("hc-iv-skip", "Skip", (function (_) {
return settle_BANG_("skip");

}));
const name_skip_BANG__14 = (function () {
return skip_13.textContent = ((squint_core.truth_(squint_core.seq(note_12.value.trim()))) ? ("Answer with the note only") : ("Skip"));

});
const section_15 = sections.get(id_6);
const hint_16 = ((choice_QMARK__11) ? (null) : (visit.hint(({"shown": id_6, "structure": ({"questions": [question_5]}), "inputs": squint_core.get_in(squint_core.deref(state), ["visit", "inputs"])}))));
note_12.value = (() => {
const or_17_18 = kept_value(note_id(id_6));
if (squint_core.truth_(or_17_18)) {
return or_17_18} else {
return ""};

})();
name_skip_BANG__14();
note_12.addEventListener("input", name_skip_BANG__14);
if (squint_core.truth_(((squint_core.truth_(evidence_8)) ? ((squint_core.get(section_15, "evidence") == null)) : (evidence_8)))) {
section_15.evidence = html_block_BANG_("hc-iv-evidence", evidence_8)};
return el_BANG_("div", ({"class": "hc-iv-card"}), el_BANG_("h2", ({"tabindex": "-1"}), number_BANG_(question_5), " ", squint_core.get(wording, "text")), squint_core.get(section_15, "evidence"), (() => {
const G__96_19 = type_7;
switch (G__96_19) {case "single-choice":
return option_buttons_BANG_(question_5, wording, entry_9);

break;
case "multi-choice":
return tick_boxes_BANG_(question_5, wording, entry_9);

break;
default:
return typed_field_BANG_(question_5, wording, entry_9)};

})(), ((squint_core.truth_(hint_16)) ? (el_BANG_("p", ({"class": "hc-iv-hint"}), hint_16)) : (null)), el_BANG_("p", ({"class": "hc-iv-problem", "role": "alert"})), note_12, el_BANG_("div", ({"class": "hc-iv-actions"}), ((choice_QMARK__11) ? (null) : (button_BANG_("hc-iv-next", ((squint_core.truth_(outcome_10)) ? ("Save") : ("Next")), (function (_) {
return settle_BANG_("answer");

})))), skip_13, button_BANG_("hc-iv-clear", "Clear", (function (_) {
return settle_BANG_("clear");

})), ((squint_core.truth_(outcome_10)) ? (button_BANG_("hc-iv-keep", "Leave it as it was", (function (_) {
return settle_BANG_("keep");

}))) : (null))));

};
var section_for_BANG_ = function (id) {
const or_1_2 = sections.get(id);
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
const body_3 = el_BANG_("div", ({"class": "hc-iv-body"}));
const undrawn_4 = el_BANG_("div", ({"hidden": ""}));
const section_5 = el_BANG_("section", ({"data-question": id, "class": "hc-iv-question"}), body_3, undrawn_4);
host().append(section_5);
sections.set(id, ({"section": section_5, "body": body_3, "undrawn": undrawn_4, "evidence": null, "drawn": null}));
asks.add_folds_within_BANG_(section_5);
return sections.get(id);
};

};
var arrange_BANG_ = function () {
const places_1 = squint_core.get(squint_core.deref(state), "places");
const ordered_2 = Array.from(sections.keys()).sort((function (a, b) {
return ((() => {
const or_3_4 = squint_core.get(places_1, a);
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
return 0};

})() - (() => {
const or_5_6 = squint_core.get(places_1, b);
if (squint_core.truth_(or_5_6)) {
return or_5_6} else {
return 0};

})());

}));
return squint_core.reduce((function (before, id) {
const map___7_9 = sections.get(id);
const map___7_10 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___7_9))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___7_9))) ? (map___7_9) : (squint_core.seq_to_map_for_destructuring(map___7_9)))) : (map___7_9));
const section_11 = squint_core.get(map___7_10, "section");
if ((before === section_11.previousElementSibling)) {
} else {
if (squint_core.truth_(before)) {
before.after(section_11)} else {
host().prepend(section_11)}};
return section_11;

}), null, ordered_2);

};
var draw_section_BANG_ = function (id, form) {
const question_3 = question_by_id(id);
const map___1_4 = section_for_BANG_(id);
const map___1_5 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_4))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_4))) ? (map___1_4) : (squint_core.seq_to_map_for_destructuring(map___1_4)))) : (map___1_4));
const section_6 = squint_core.get(map___1_5, "section");
const body_7 = squint_core.get(map___1_5, "body");
const drawn_8 = squint_core.get(map___1_5, "drawn");
const wording_9 = wording_of(question_3);
const depends_10 = JSON.stringify((() => {
const G__97_11 = form;
switch (G__97_11) {case "hidden":
return [form];

break;
case "card":
return [form, wording_9];

break;
default:
return [form, wording_9, squint_core.get_in(squint_core.deref(state), ["visit", "answers", id]), note_of(id)]};

})());
section_6.hidden = ("hidden" === form);
if (!squint_core._EQ_(depends_10, drawn_8)) {
sections.get(id).drawn = depends_10;
asks.named_fold_BANG_(id, `${squint_core.get(question_3, "number")??''}${". "}${squint_core.get(wording_9, "text")??''}`);
put_option_folds_away_BANG_(question_3, wording_9);
body_7.replaceChildren();
const G__98_13 = form;
switch (G__98_13) {case "hidden":

break;
case "card":
body_7.append(card_BANG_(question_3, wording_9));
squint_core.deref(rescan_block_BANG_)(body_7).catch((function (e) {
return core.report_error_BANG_("questions", `${"question "}${id??''}${": its evidence didn't draw: "}${e.message??''}`, null);

}));

break;
default:
body_7.append(line_BANG_(question_3, wording_9, form));
draw_option_replies_BANG_(id)};
return ("card" === form);
};

};
var pending_after_ms = 1000;
var show_pending_BANG_ = function () {
const late_QMARK__1 = (function (p__99) {
const map___2_4 = p__99;
const map___2_5 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___2_4))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___2_4))) ? (map___2_4) : (squint_core.seq_to_map_for_destructuring(map___2_4)))) : (map___2_4));
const at_6 = squint_core.get(map___2_5, "at");
return ((Date.now() - Date.parse(at_6)) > pending_after_ms);

});
const queued_7 = squint_core.set(squint_core.map("id", squint_core.filter(late_QMARK__1, squint_core.get(squint_core.deref(core.state), "queue"))));
for (let G__8 of squint_core.iterable(Array.from(sections.entries()))) {
const vec___9_14 = G__8;
const id_15 = squint_core.nth(vec___9_14, 0, null);
const map___12_16 = squint_core.nth(vec___9_14, 1, null);
const map___12_17 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___12_16))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___12_16))) ? (map___12_16) : (squint_core.seq_to_map_for_destructuring(map___12_16)))) : (map___12_16));
const section_18 = squint_core.get(map___12_17, "section");
section_18.classList.toggle("hc-iv-pending", squint_core.contains_QMARK_(queued_7, id_15))
}
return null;

};
var duration = function (ms) {
const s_1 = Math.round((ms / 1000));
if ((s_1 < 60)) {
return `${s_1??''}${" s"}`} else {
return `${Math.floor((s_1 / 60))??''}${" min "}${squint_core.mod(s_1, 60)??''}${" s"}`};

};
var status_parts = function () {
const map___1_3 = squint_core.deref(state);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const attendance_5 = squint_core.get(map___1_4, "attendance");
const visit_6 = squint_core.get(map___1_4, "visit");
const found_7 = squint_core.frequencies(squint_core.keep(standing, applicable()));
const answered_8 = (() => {
const or_9_10 = found_7["answered"];
if (squint_core.truth_(or_9_10)) {
return or_9_10} else {
return 0};

})();
const skipped_11 = (() => {
const or_12_13 = found_7["skipped"];
if (squint_core.truth_(or_12_13)) {
return or_12_13} else {
return 0};

})();
const end_QMARK__14 = ("end" === squint_core.get(visit_6, "shown"));
const working_QMARK__15 = ("working" === squint_core.get(attendance_5, "state"));
const counted_16 = `${answered_8??''}${" answered"}${(((skipped_11 > 0)) ? (`${", "}${skipped_11??''}${" skipped"}`) : (null))??''}${". "}`;
if (("done" === kept_value("status"))) {
return [`${counted_16}${"Done: the agent has your answers."}`, null]} else {
if (working_QMARK__15) {
return [`${counted_16}${((end_QMARK__14) ? ("No more questions for now. The agent is working on your answers and may add some, which open here by themselves: wait, or click Done to finish.") : ("The agent is working on your answers."))??''}`, duration(squint_core.get(attendance_5, "for_ms"))]} else {
if (("away" === squint_core.get(attendance_5, "state"))) {
return [`${counted_16}${((end_QMARK__14) ? ("That was the last question: click Done to finish. ") : (null))??''}${"No agent is listening right now. Your answers are saved for it."}`, null]} else {
if (end_QMARK__14) {
return [`${counted_16}${"That was the last question: click Done to finish."}`, null]} else {
if ("else") {
return [counted_16, null]} else {
return null}}}}};

};
var status_line_BANG_ = function () {
const or_1_2 = document.querySelector(".hc-iv-status");
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
const p_3 = el_BANG_("p", ({"class": "hc-iv-status"}), el_BANG_("span", ({"class": "hc-iv-status-text", "aria-live": "polite"})), el_BANG_("span", ({"class": "hc-iv-status-time"})));
host().after(p_3);
return p_3;
};

};
var draw_status_BANG_ = function () {
const vec___1_4 = status_parts();
const text_5 = squint_core.nth(vec___1_4, 0, null);
const time_6 = squint_core.nth(vec___1_4, 1, null);
const line_7 = status_line_BANG_();
const said_8 = line_7.querySelector(".hc-iv-status-text");
if (!squint_core._EQ_(text_5, said_8.textContent)) {
said_8.textContent = text_5};
return line_7.querySelector(".hc-iv-status-time").textContent = ((squint_core.truth_(time_6)) ? (`${" "}${time_6??''}`) : (""));

};
var draw_BANG_ = function (by_reader_QMARK_) {
const map___1_3 = squint_core.deref(state);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const v_5 = squint_core.get(map___1_4, "visit");
const places_6 = squint_core.get(map___1_4, "places");
const applies_7 = squint_core.set(applicable());
const shown_8 = squint_core.get(v_5, "shown");
const opened_9 = squint_core.atom(false);
for (let G__10 of squint_core.iterable(squint_core.get(squint_core.get(v_5, "structure"), "questions"))) {
const map___11_13 = G__10;
const map___11_14 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___11_13))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___11_13))) ? (map___11_13) : (squint_core.seq_to_map_for_destructuring(map___11_13)))) : (map___11_13));
const id_15 = squint_core.get(map___11_14, "id");
if (squint_core.truth_(squint_core.get(places_6, id_15))) {
if (squint_core.truth_(draw_section_BANG_(id_15, ((squint_core._EQ_(shown_8, id_15)) ? ("card") : (((squint_core.contains_QMARK_(applies_7, id_15)) ? ((() => {
const or_16_17 = standing(id_15);
if (squint_core.truth_(or_16_17)) {
return or_16_17} else {
return "hidden"};

})()) : ((("else") ? ("hidden") : (null))))))))) {
squint_core.reset_BANG_(opened_9, id_15)}}
};
arrange_BANG_();
draw_status_BANG_();
if (squint_core.truth_(by_reader_QMARK_)) {
if (("end" === shown_8)) {
return status_line_BANG_().scrollIntoView(({"block": "nearest"}))} else {
if (squint_core.truth_(squint_core.deref(opened_9))) {
const map___18_20 = sections.get(squint_core.deref(opened_9));
const map___18_21 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___18_20))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___18_20))) ? (map___18_20) : (squint_core.seq_to_map_for_destructuring(map___18_20)))) : (map___18_20));
const section_22 = squint_core.get(map___18_21, "section");
const body_23 = squint_core.get(map___18_21, "body");
body_23.querySelector("h2").focus(({"preventScroll": true}));
return section_22.scrollIntoView(({"block": "nearest"}));
}};
};

};
var record_step_BANG_ = function (id, before) {
const map___1_3 = squint_core.deref(state);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const v_5 = squint_core.get(map___1_4, "visit");
const places_6 = squint_core.get(map___1_4, "places");
const now_7 = (function (_PERCENT_1) {
return squint_core.vector(squint_core.get(squint_core.get(_PERCENT_1, "answers"), id), squint_core.get(squint_core.get(_PERCENT_1, "wordings"), id), squint_core.get(squint_core.get(_PERCENT_1, "skipped"), id));

});
if (squint_core._EQ_(now_7(before), now_7(v_5))) {
return null} else {
const value_8 = squint_core.get(squint_core.get(v_5, "answers"), id);
const skipped_9 = squint_core.get(squint_core.get(v_5, "skipped"), id);
const sure_10 = `${id??''}-confidence`;
core.record_BANG_(id, (((value_8 == null)) ? (null) : (value_8)), (() => {
const G__100_11 = ({"place": squint_core.get(places_6, id)});
const G__100_12 = ((!(value_8 == null)) ? (({...G__100_11,["wording"]:squint_core.get(squint_core.get(v_5, "wordings"), id)})) : (G__100_11));
if (!(skipped_9 == null)) {
return squint_core.assoc(G__100_12, "wording", skipped_9, "skipped", true)} else {
return G__100_12};

})());
if (!(kept_value(sure_10) == null)) {
return core.record_BANG_(sure_10, null);
};
};

};
var settle_BANG_ = function (step) {
const v_1 = squint_core.get(squint_core.deref(state), "visit");
const id_2 = squint_core.get(v_1, "shown");
const without_3 = (function (m) {
return squint_core.dissoc(((squint_core.truth_(m)) ? (m) : (({}))), id_2);

});
const after_4 = (() => {
const G__101_5 = step;
switch (G__101_5) {case "answer":
return visit.move_on(v_1);

break;
case "skip":
return visit.skip(v_1);

break;
case "clear":
return visit.resume(squint_core.get(v_1, "structure"), squint_core.assoc(held(v_1), "answers", without_3(squint_core.get(v_1, "answers")), "wordings", without_3(squint_core.get(v_1, "wordings")), "skipped", without_3(squint_core.get(v_1, "skipped")), "shown", id_2));

break;
case "keep":
return visit.resume(squint_core.get(v_1, "structure"), held(v_1));

break;
default:
throw (new Error(`${"No matching clause: "}${G__101_5??''}`))};

})();
if (((("answer" === step)) && (squint_core._EQ_(id_2, squint_core.get(after_4, "shown"))))) {
const map___7_9 = sections.get(id_2);
const map___7_10 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___7_9))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___7_9))) ? (map___7_9) : (squint_core.seq_to_map_for_destructuring(map___7_9)))) : (map___7_9));
const body_11 = squint_core.get(map___7_10, "body");
body_11.querySelector(".hc-iv-problem").textContent = (() => {
const or_12_13 = visit.hint(v_1);
if (squint_core.truth_(or_12_13)) {
return or_12_13} else {
return "Write an answer, or skip the question."};

})();
const G__102_14 = body_11.querySelector(".hc-iv-field, input[type=checkbox]");
if ((G__102_14 == null)) {
return null} else {
return G__102_14.focus()};
} else {
if (("clear" === step)) {
sections.get(id_2).drawn = null};
show_visit_BANG_(after_4);
record_step_BANG_(id_2, v_1);
return draw_BANG_(true);
};

};
var answer_now_BANG_ = function (option_id) {
squint_core.swap_BANG_(state, squint_core.update, "visit", visit.enter, option_id);
return settle_BANG_("answer");

};
var change_BANG_ = function (id) {
const map___1_3 = squint_core.get(squint_core.deref(state), "visit");
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const v_5 = map___1_4;
const shown_6 = squint_core.get(map___1_4, "shown");
const entry_7 = squint_core.get(map___1_4, "entry");
if (((!("end" === shown_6)) && ((((standing(shown_6) == null)) && (!(entry_7 == null)))))) {
squint_core.swap_BANG_(state, squint_core.assoc_in, ["drafts", shown_6], entry_7)};
show_visit_BANG_(visit.go_to(v_5, id));
return draw_BANG_(true);

};
var fetch_questions_BANG_ = async function () {
const or_1_2 = (await squint_core.get(squint_core.deref(core.transport), "questions")());
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
(await (new Promise((function (resolve) {
return setTimeout(resolve, core.poll_ms);

}))));
return (await fetch_questions_BANG_());
};

};
var add_questions_BANG_ = function (p__103) {
const map___1_3 = p__103;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const version_5 = squint_core.get(map___1_4, "version");
const additions_6 = squint_core.get(map___1_4, "additions");
for (let G__7 of squint_core.iterable(squint_core.map(from_json, additions_6))) {
const addition_8 = G__7;
const v_9 = squint_core.get(squint_core.deref(state), "visit");
if (squint_core._EQ_(squint_core.get(addition_8, "base"), squint_core.get_in(v_9, ["structure", "structure/version"]))) {
const map___10_12 = visit.add(v_9, addition_8);
const map___10_13 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___10_12))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___10_12))) ? (map___10_12) : (squint_core.seq_to_map_for_destructuring(map___10_12)))) : (map___10_12));
const grown_14 = squint_core.get(map___10_13, "visit");
const problem_15 = squint_core.get(map___10_13, "problem");
if (squint_core.truth_(grown_14)) {
show_visit_BANG_(grown_14)} else {
core.report_error_BANG_("questions", `${"an addition didn't apply: "}${problem_15??''}`, null)}}
};
squint_core.swap_BANG_(state, squint_core.assoc, "version", version_5);
return draw_BANG_(false);

};
var fetching = squint_core.atom(false);
var on_poll_BANG_ = async function (p__104) {
const map___1_3 = p__104;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const attendance_5 = squint_core.get(map___1_4, "attendance");
const sent_6 = squint_core.get(map___1_4, "questions");
squint_core.swap_BANG_(state, squint_core.assoc, "attendance", attendance_5);
draw_status_BANG_();
if ((((((squint_core.truth_(sent_6)) ? (sent_6) : (0)) > squint_core.get(squint_core.deref(state), "version"))) && (squint_core.not(squint_core.deref(fetching))))) {
squint_core.reset_BANG_(fetching, true);
try{
const temp__23314__auto___7 = (await squint_core.get(squint_core.deref(core.transport), "questions")());
if (squint_core.truth_(temp__23314__auto___7)) {
const qs_8 = temp__23314__auto___7;
return add_questions_BANG_(qs_8);
};
}
finally{
squint_core.reset_BANG_(fetching, false)}
;
};

};
var show_every_question_BANG_ = function () {
for (let G__1 of squint_core.iterable(questions())) {
const map___2_4 = G__1;
const map___2_5 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___2_4))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___2_4))) ? (map___2_4) : (squint_core.seq_to_map_for_destructuring(map___2_4)))) : (map___2_4));
const id_6 = squint_core.get(map___2_5, "id");
squint_core.swap_BANG_(state, squint_core.assoc_in, ["places", id_6], next_place());
draw_section_BANG_(id_6, "card")
};
arrange_BANG_();
return draw_status_BANG_();

};
var start_BANG_ = async function (p__105) {
const map___1_3 = p__105;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const rescan_BANG__5 = squint_core.get(map___1_4, "rescan!");
const decisions_6 = squint_core.get(map___1_4, "decisions");
squint_core.reset_BANG_(rescan_block_BANG_, rescan_BANG__5);
const map___7_9 = (await fetch_questions_BANG_());
const map___7_10 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___7_9))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___7_9))) ? (map___7_9) : (squint_core.seq_to_map_for_destructuring(map___7_9)))) : (map___7_9));
const version_11 = squint_core.get(map___7_10, "version");
const confidence_12 = squint_core.get(map___7_10, "confidence");
const structure_13 = squint_core.get(map___7_10, "structure");
const structure_14 = from_json(structure_13);
squint_core.swap_BANG_(state, squint_core.assoc, "version", version_11, "confidence", confidence_12, "visit", visit.start(structure_14));
if (squint_core.truth_(checking_QMARK_())) {
return show_every_question_BANG_()} else {
for (let G__15 of squint_core.iterable(squint_core.get(structure_14, "questions"))) {
const map___16_18 = G__15;
const map___16_19 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___16_18))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___16_18))) ? (map___16_18) : (squint_core.seq_to_map_for_destructuring(map___16_18)))) : (map___16_18));
const id_20 = squint_core.get(map___16_19, "id");
const place_21 = squint_core.get(squint_core.get(decisions_6, id_20), "place");
if (squint_core.truth_(place_21)) {
squint_core.swap_BANG_(state, squint_core.assoc_in, ["places", id_20], place_21)}
};
squint_core.swap_BANG_(state, squint_core.assoc_in, ["visit", "shown"], null);
show_visit_BANG_(visit.resume(structure_14, saved_answers(structure_14, decisions_6)));
draw_BANG_(false);
core.on_answers_shown_BANG_((function () {
sync_visit_BANG_();
return draw_BANG_(false);

}));
core.on_poll_BANG_(on_poll_BANG_);
asks.on_answers_changed_BANG_((function (anchor) {
return draw_option_replies_BANG_(squint_core.first(asks.split_anchor(anchor)));

}));
setInterval(show_pending_BANG_, pending_after_ms);
core.report_on_done_BANG_("moot", moot_report);
return core.add_to_done_BANG_((function () {
return ({"outcomes": outcomes()});

}));
};

};

export { saved_answers, fetching, raw_wording, status_parts, settle_BANG_, moot_report, put_option_folds_away_BANG_, html_block_BANG_, fetch_questions_BANG_, section_for_BANG_, draw_BANG_, host, sections, draw_status_BANG_, answer_now_BANG_, option_anchor, standing, button_BANG_, show_every_question_BANG_, option_buttons_BANG_, option_mark, held, status_line_BANG_, line_BANG_, tick_boxes_BANG_, kept_value, start_BANG_, answer_text, show_pending_BANG_, number_BANG_, draw_section_BANG_, rescan_block_BANG_, confidence_row_BANG_, on_poll_BANG_, sync_visit_BANG_, pending_after_ms, outcomes, duration, card_BANG_, note_id, question_by_id, state, place_option_fold_BANG_, from_json, el_BANG_, typed_field_BANG_, checking_QMARK_, option_name, change_BANG_, add_questions_BANG_, next_place, questions, show_visit_BANG_, wording_of, note_of, applicable, record_step_BANG_, draw_option_replies_BANG_, arrange_BANG_ }
