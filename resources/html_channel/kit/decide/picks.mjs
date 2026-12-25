import * as squint_core from '../squint-core.js';
var box_sel = "input[type=checkbox][data-decision]";
var boxes = function (id) {
return Array.from(document.querySelectorAll(`${"input[type=checkbox][data-decision=\""}${CSS.escape(id)??''}${"\"]"}`));

};
var multi_QMARK_ = function (id) {
return (squint_core.count(boxes(id)) > 1);

};
var pick_box_QMARK_ = function (el) {
if (("checkbox" === el.type)) {
return multi_QMARK_(el.dataset.decision)} else {
return false};

};
var value_of = function (box) {
return squint_core.not_empty(box.getAttribute("value"));

};
var none_box_QMARK_ = function (box) {
return box.hasAttribute("data-none");

};
var unusable_QMARK_ = function (bs, box) {
const v_1 = value_of(box);
if ((v_1 == null)) {
return true} else {
return (squint_core.count(squint_core.filter((function (_PERCENT_1) {
return squint_core._EQ_(v_1, value_of(_PERCENT_1));

}), bs)) > 1)};

};
var container = function (id) {
return squint_core.some((function (_PERCENT_1) {
return _PERCENT_1.closest(`${"[data-question=\""}${CSS.escape(id)??''}${"\"]"}`);

}), boxes(id));

};
var max_picks = function (id) {
const temp__23314__auto___1 = container(id);
if (squint_core.truth_(temp__23314__auto___1)) {
const c_2 = temp__23314__auto___1;
const s_3 = (() => {
const or_4_5 = c_2.getAttribute("data-max");
if (squint_core.truth_(or_4_5)) {
return or_4_5} else {
return ""};

})().trim();
if (squint_core.truth_(/^[1-9][0-9]*$/.test(s_3))) {
return Number(s_3);
};
};

};
var ranking_QMARK_ = function (id) {
return squint_core.boolean$((() => {
const G__110_1 = container(id);
if ((G__110_1 == null)) {
return null} else {
return G__110_1.hasAttribute("data-rank")};

})());

};
var as_list = function (v) {
if (squint_core.array_QMARK_(v)) {
return v} else {
if (squint_core.truth_(((squint_core.string_QMARK_(v)) && (squint_core.seq(v))))) {
return [v]} else {
if ("else") {
return []} else {
return null}}};

};
var picked_QMARK_ = function (box, v) {
return as_list(v).includes(value_of(box));

};
var shown = function (id) {
return squint_core.vec(squint_core.keep((function (_PERCENT_1) {
if (squint_core.truth_(_PERCENT_1.checked)) {
return value_of(_PERCENT_1);
};

}), boxes(id)));

};
var in_order = function (id, held) {
const now_1 = shown(id);
const before_2 = as_list(held);
if (squint_core.truth_(ranking_QMARK_(id))) {
return squint_core.vec(squint_core.concat(squint_core.filter((function (_PERCENT_1) {
return now_1.includes(_PERCENT_1);

}), before_2), squint_core.remove((function (_PERCENT_1) {
return before_2.includes(_PERCENT_1);

}), now_1)))} else {
return now_1};

};
var counted = function (id) {
return squint_core.count(squint_core.filter((function (_PERCENT_1) {
const and_1_2 = _PERCENT_1.checked;
if (squint_core.truth_(and_1_2)) {
return squint_core.not(none_box_QMARK_(_PERCENT_1))} else {
return and_1_2};

}), boxes(id)));

};
var take_change_BANG_ = function (box, held) {
const id_1 = box.dataset.decision;
const bs_2 = boxes(id_1);
const limit_3 = max_picks(id_1);
if (squint_core.truth_((() => {
const and_4_5 = box.checked;
if (squint_core.truth_(and_4_5)) {
const or_6_7 = unusable_QMARK_(bs_2, box);
if (squint_core.truth_(or_6_7)) {
return or_6_7} else {
if (squint_core.truth_(limit_3)) {
if (squint_core.not(none_box_QMARK_(box))) {
return (counted(id_1) > limit_3)} else {
return false}} else {
return limit_3}};
} else {
return and_4_5};

})())) {
box.checked = false;
return null;
} else {
if (squint_core.truth_(box.checked)) {
for (let G__8 of squint_core.iterable(bs_2)) {
const b_9 = G__8;
if (squint_core.truth_(((!(b_9 === box)) && ((() => {
const or_10_11 = none_box_QMARK_(box);
if (squint_core.truth_(or_10_11)) {
return or_10_11} else {
return none_box_QMARK_(b_9)};

})())))) {
b_9.checked = false}
}};
const answer_12 = in_order(id_1, held);
return ({"answer": ((squint_core.truth_(squint_core.seq(answer_12))) ? (answer_12) : (null))});
};

};
var state = squint_core.atom(null);
var set_blocked_BANG_ = function (box, blocked_QMARK_) {
if (squint_core.truth_(blocked_QMARK_)) {
if (squint_core.truth_(box.disabled)) {
return null} else {
box.disabled = true;
return box.setAttribute("data-hc-blocked", "");
}} else {
if (squint_core.truth_(box.hasAttribute("data-hc-blocked"))) {
box.disabled = false;
return box.removeAttribute("data-hc-blocked");
} else {
return null}};

};
var show_place_BANG_ = function (box, place) {
if (squint_core.truth_(place)) {
box.setAttribute("data-hc-place", `${place??''}`);
return box.setAttribute("aria-description", `${"ranked "}${place??''}`);
} else {
if (squint_core.truth_(box.hasAttribute("data-hc-place"))) {
box.removeAttribute("data-hc-place");
return box.removeAttribute("aria-description");
}};

};
var limit_text = function (n, limit) {
if ((n > limit)) {
return `${n??''}${" picked, at most "}${limit??''}`} else {
if (squint_core._EQ_(n, limit)) {
return `${n??''}${" of "}${limit??''}${" picked. Untick one to pick another."}`} else {
if ("else") {
return `${n??''}${" of "}${limit??''}${" picked"}`} else {
return null}}};

};
var ranking_text = function (id, ranked) {
if (squint_core.empty_QMARK_(ranked)) {
return "Tick in order, first place first"} else {
return squint_core.into_array(squint_core.map_indexed((function (i, v) {
return `${(i + 1)}${". "}${squint_core.get(squint_core.deref(state), "option-name")(id, v)??''}`;

}), ranked)).join(", ")};

};
var line_for = function (id) {
const c_1 = container(id);
const or_2_3 = c_1.querySelector(`${".hc-picks-line[data-hc-picks=\""}${CSS.escape(id)??''}${"\"]"}`);
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
const line_4 = document.createElement("div");
const clear_5 = c_1.querySelector(`${"[data-clear=\""}${CSS.escape(id)??''}${"\"]"}`);
line_4.className = "hc-picks-line";
line_4.setAttribute("data-hc-picks", id);
line_4.setAttribute("role", "status");
if (squint_core.truth_(clear_5)) {
clear_5.before(line_4)} else {
c_1.append(line_4)};
return line_4;
};

};
var update_question_BANG_ = function (id) {
const bs_1 = boxes(id);
const limit_2 = max_picks(id);
const ranking_3 = ranking_QMARK_(id);
const n_4 = counted(id);
const none_QMARK__5 = squint_core.some((function (_PERCENT_1) {
const and_6_7 = _PERCENT_1.checked;
if (squint_core.truth_(and_6_7)) {
return none_box_QMARK_(_PERCENT_1)} else {
return and_6_7};

}), bs_1);
const ranked_8 = ((squint_core.truth_(((squint_core.truth_(ranking_3)) ? (squint_core.not(none_QMARK__5)) : (ranking_3)))) ? (in_order(id, squint_core.get(squint_core.deref(state), "answer-of")(id))) : ([]));
for (let G__9 of squint_core.iterable(bs_1)) {
const b_10 = G__9;
set_blocked_BANG_(b_10, (() => {
const or_11_12 = unusable_QMARK_(bs_1, b_10);
if (squint_core.truth_(or_11_12)) {
return or_11_12} else {
if (!(limit_2 == null)) {
if ((n_4 >= limit_2)) {
if (squint_core.not(b_10.checked)) {
return squint_core.not(none_box_QMARK_(b_10))} else {
return false}} else {
return false}} else {
return false}};

})());
const i_13 = ((squint_core.truth_(b_10.checked)) ? (ranked_8.indexOf(value_of(b_10))) : (-1));
show_place_BANG_(b_10, (((i_13 >= 0)) ? ((i_13 + 1)) : (null)))
};
if (squint_core.truth_(((squint_core.truth_(limit_2)) ? (limit_2) : (ranking_3)))) {
const line_14 = line_for(id);
const text_15 = ((squint_core.truth_(none_QMARK__5)) ? ("") : (squint_core.into_array(squint_core.keep(squint_core.identity, [((squint_core.truth_(ranking_3)) ? (ranking_text(id, ranked_8)) : (null)), ((squint_core.truth_(limit_2)) ? (limit_text(n_4, limit_2)) : (null))])).join(". ")));
if (!squint_core._EQ_(text_15, line_14.textContent)) {
return line_14.textContent = text_15;
};
};

};
var ids = function () {
return squint_core.filter(multi_QMARK_, squint_core.distinct(squint_core.map((function (_PERCENT_1) {
return _PERCENT_1.dataset.decision;

}), Array.from(document.querySelectorAll(box_sel)))));

};
var update_BANG_ = function () {
for (let G__1 of squint_core.iterable(ids())) {
const id_2 = G__1;
update_question_BANG_(id_2)
}
return null;

};
var settle_ms = 1500;
var question_problems = function (id) {
const bs_1 = boxes(id);
const q_2 = `${"multi-choice \""}${id??''}${"\""}`;
const valueless_3 = squint_core.count(squint_core.remove(value_of, bs_1));
const repeated_4 = squint_core.distinct(squint_core.keep((function (_PERCENT_1) {
if (squint_core.truth_((() => {
const and_5_6 = value_of(_PERCENT_1);
if (squint_core.truth_(and_5_6)) {
return unusable_QMARK_(bs_1, _PERCENT_1)} else {
return and_5_6};

})())) {
return value_of(_PERCENT_1);
};

}), bs_1));
const others_7 = squint_core.remove((function (_PERCENT_1) {
return ("checkbox" === _PERCENT_1.type);

}), Array.from(document.querySelectorAll(`${"[data-decision=\""}${CSS.escape(id)??''}${"\"]"}`)));
const c_8 = container(id);
const G__111_9 = [];
const G__111_10 = (((valueless_3 > 0)) ? (squint_core.conj(G__111_9, `${q_2}${": "}${valueless_3??''}${" of its boxes have no value, so they're disabled: give every checkbox that shares an ID its own value"}`)) : (G__111_9));
const G__111_11 = ((squint_core.truth_(squint_core.seq(repeated_4))) ? (squint_core.conj(G__111_10, `${q_2}${": more than one box has the value \""}${squint_core.into_array(repeated_4).join("\", \"")??''}${"\", so they're disabled"}`)) : (G__111_10));
const G__111_12 = ((squint_core.truth_(squint_core.seq(others_7))) ? (squint_core.conj(G__111_11, `${q_2}${": another kind of control uses its ID too; give it an ID of its own"}`)) : (G__111_11));
const G__111_13 = (((squint_core.count(squint_core.filter(none_box_QMARK_, bs_1)) > 1)) ? (squint_core.conj(G__111_12, `${q_2}${": more than one box is marked data-none"}`)) : (G__111_12));
if (squint_core.truth_(((squint_core.truth_(c_8)) ? ((() => {
const and_14_15 = c_8.hasAttribute("data-max");
if (squint_core.truth_(and_14_15)) {
return (max_picks(id) == null)} else {
return and_14_15};

})()) : (c_8)))) {
return squint_core.conj(G__111_13, `${q_2}${": data-max=\""}${c_8.getAttribute("data-max")??''}${"\" isn't a whole number above 0, so there's no limit"}`)} else {
return G__111_13};

};
var stray_problems = function () {
return squint_core.concat(squint_core.lazy((function* () {
for (let G__1 of squint_core.iterable(Array.from(document.querySelectorAll("[data-question][data-max], [data-question][data-rank]")))) {
const c_2 = G__1;
const id_3 = c_2.dataset.question;
if (squint_core.not(multi_QMARK_(id_3))) {
yield [id_3, `${"question \""}${id_3??''}${"\" has data-max or data-rank, which only work on two or more checkboxes sharing the ID \""}${id_3??''}${"\""}`];}
}
return null;

})), squint_core.lazy((function* () {
for (let G__4 of squint_core.iterable(Array.from(document.querySelectorAll(`${box_sel??''}${"[data-none]"}`)))) {
const b_5 = G__4;
const id_6 = b_5.dataset.decision;
if (squint_core.not(multi_QMARK_(id_6))) {
yield [id_6, `${"checkbox \""}${id_6??''}${"\" has data-none, which only works on two or more checkboxes sharing an ID"}`];}
}
return null;

})));

};
var report_problems_BANG_ = function (report_BANG_) {
for (let G__1 of squint_core.iterable(ids())) {
const id_2 = G__1;
for (let G__3 of squint_core.iterable(question_problems(id_2))) {
const message_4 = G__3;
report_BANG_("choice", message_4, id_2)
}
};
for (let G__5 of squint_core.iterable(stray_problems())) {
const vec___6_9 = G__5;
const id_10 = squint_core.nth(vec___6_9, 0, null);
const message_11 = squint_core.nth(vec___6_9, 1, null);
report_BANG_("choice", message_11, id_10)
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
var start_BANG_ = function (p__112) {
const map___1_3 = p__112;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const answer_of_5 = squint_core.get(map___1_4, "answer-of");
const option_name_6 = squint_core.get(map___1_4, "option-name");
const on_answers_shown_BANG__7 = squint_core.get(map___1_4, "on-answers-shown!");
const report_BANG__8 = squint_core.get(map___1_4, "report!");
squint_core.reset_BANG_(state, ({"answer-of": answer_of_5, "option-name": option_name_6}));
on_answers_shown_BANG__7(update_BANG_);
update_BANG_();
return report_later_BANG_(report_BANG__8);

};

export { take_change_BANG_, as_list, boxes, unusable_QMARK_, update_BANG_, line_for, stray_problems, report_later_BANG_, ranking_QMARK_, ranking_text, pick_box_QMARK_, report_problems_BANG_, picked_QMARK_, shown, ids, start_BANG_, counted, limit_text, max_picks, settle_ms, multi_QMARK_, state, set_blocked_BANG_, question_problems, update_question_BANG_, box_sel, value_of, none_box_QMARK_, show_place_BANG_, container, in_order }
