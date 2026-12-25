import * as squint_core from '../squint-core.js';
import { choice_controls } from './choice_controls.mjs';
import * as decide_DOT_choice_controls from './choice_controls.mjs';
import * as core from './core.mjs';
import * as decide_DOT_core from './core.mjs';
var rating_el = function (id) {
return document.querySelector(`${"[data-rate=\""}${CSS.escape(id)??''}${"\"]"}`);

};
var rating_of = function (id) {
const i_1 = id.lastIndexOf(".");
if ((i_1 > 0)) {
const rating_2 = squint_core.subs(id, 0, i_1);
if (squint_core.truth_(rating_el(rating_2))) {
return rating_2;
};
};

};
var item_controls_QMARK_ = function (el) {
return el.classList.contains("hc-rate-controls");

};
var words = function (s) {
return squint_core.vec(((squint_core.truth_(s)) ? (s) : ("")).trim().split(/\s+/).filter((function (_PERCENT_1) {
return (_PERCENT_1.length > 0);

})));

};
var items = function (el) {
return squint_core.vec(squint_core.filter((function (_PERCENT_1) {
return (el === _PERCENT_1.closest("[data-rate]"));

}), Array.from(el.querySelectorAll("[data-item]"))));

};
var key_of = function (item) {
return item.getAttribute("data-item");

};
var row_QMARK_ = function (el) {
return ("TR" === el.tagName);

};
var kit_node_QMARK_ = function (n) {
if ((1 === n.nodeType)) {
return n.hasAttribute("data-hc-kit")} else {
return false};

};
var item_name = function (item) {
const nodes_1 = squint_core.remove(kit_node_QMARK_, Array.from(((squint_core.truth_(row_QMARK_(item))) ? ((() => {
const or_2_3 = item.cells[0];
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
return item};

})()) : (item)).childNodes));
const text_4 = squint_core.into_array(squint_core.map((function (_PERCENT_1) {
return _PERCENT_1.textContent;

}), nodes_1)).join("");
return squint_core.into_array(words(text_4)).join(" ");

};
var repeated = function (xs) {
return squint_core.distinct(squint_core.filter((function (x) {
return (squint_core.count(squint_core.filter((function (_PERCENT_1) {
return squint_core._EQ_(x, _PERCENT_1);

}), xs)) > 1);

}), xs));

};
var listed = function (xs) {
return `${"\""}${squint_core.into_array(xs).join("\", \"")??''}${"\""}`;

};
var problem = function (el) {
const id_1 = el.getAttribute("data-rate").trim();
const q_2 = CSS.escape(id_1);
const scale_3 = words(el.getAttribute("data-scale"));
const ks_4 = squint_core.map(key_of, items(el));
const malformed_5 = squint_core.remove((function (_PERCENT_1) {
const and_6_7 = /^[a-z0-9-]+$/.test(_PERCENT_1);
if (squint_core.truth_(and_6_7)) {
return squint_core.not(/-note$/.test(_PERCENT_1))} else {
return and_6_7};

}), ks_4);
if (squint_core.empty_QMARK_(id_1)) {
return "a data-rate has no ID"} else {
if ((document.querySelectorAll(`${"[data-rate=\""}${q_2??''}${"\"], [data-diff=\""}${q_2??''}${"\"], [data-decision=\""}${q_2??''}${"\"]"}`).length > 1)) {
return "its ID is also used by another rating, diff or control"} else {
if ((el.closest(`${"[data-question=\""}${q_2??''}${"\"]"}`) == null)) {
return `${"it sits in no data-question=\""}${id_1??''}${"\" container, so its answers couldn't be kept over a revision"}`} else {
if ((squint_core.count(scale_3) < 2)) {
return "data-scale needs two or more values, separated by spaces"} else {
if (squint_core.truth_(squint_core.seq(repeated(scale_3)))) {
return `${"data-scale repeats "}${listed(repeated(scale_3))??''}`} else {
if (squint_core.empty_QMARK_(ks_4)) {
return "nothing in it has a data-item"} else {
if (squint_core.truth_(squint_core.seq(malformed_5))) {
return `${"data-item "}${listed(malformed_5)??''}${" must match [a-z0-9-]+ and not end in -note"}`} else {
if (squint_core.truth_(squint_core.seq(repeated(ks_4)))) {
return `${"data-item repeats "}${listed(repeated(ks_4))??''}`} else {
return null}}}}}}}};

};
var drop_controls_BANG_ = function (el, keep) {
for (let G__1 of squint_core.iterable(Array.from(el.querySelectorAll("[data-hc-kit]")))) {
const n_2 = G__1;
if (squint_core.not(keep.has(n_2))) {
n_2.remove()}
}
return null;

};
var holder_of = function (item) {
return squint_core.some((function (_PERCENT_1) {
if (squint_core.truth_(kit_node_QMARK_(_PERCENT_1))) {
return _PERCENT_1;
};

}), Array.from(item.children));

};
var fits_QMARK_ = function (holder, id, scale) {
const c_1 = ((squint_core.truth_(holder)) ? (holder.querySelector(".hc-rate-controls")) : (null));
if (!(c_1 == null)) {
if (squint_core._EQ_(id, c_1.dataset.question)) {
return squint_core._EQ_(scale.join(" "), Array.from(c_1.querySelectorAll("[data-choice]")).map((function (_PERCENT_1) {
return _PERCENT_1.dataset.choice;

})).join(" "))} else {
return false}} else {
return false};

};
var new_holder = function (item, id, scale) {
const holder_1 = document.createElement(((squint_core.truth_(row_QMARK_(item))) ? ("td") : ("div")));
const controls_2 = choice_controls(id, scale);
holder_1.setAttribute("data-hc-kit", "");
holder_1.classList.add("hc-rate-cell");
controls_2.classList.add("hc-rate-controls");
controls_2.setAttribute("data-question", id);
controls_2.setAttribute("role", "group");
holder_1.append(controls_2);
return holder_1;

};
var add_empty_cells_BANG_ = function (el) {
if (("TABLE" === el.tagName)) {
for (let G__1 of squint_core.iterable(Array.from(el.rows))) {
const r_2 = G__1;
if (((squint_core.not(r_2.hasAttribute("data-item"))) && ((holder_of(r_2) == null)))) {
const c_3 = document.createElement("td");
c_3.setAttribute("data-hc-kit", "");
r_2.append(c_3)}
}
return null;
};

};
var render_rating_BANG_ = function (el) {
const rating_1 = el.getAttribute("data-rate").trim();
const scale_2 = words(el.getAttribute("data-scale"));
const kept_3 = (new Set());
for (let G__4 of squint_core.iterable(items(el))) {
const item_5 = G__4;
const id_6 = `${rating_1??''}${"."}${key_of(item_5)??''}`;
const holder_7 = holder_of(item_5);
if (squint_core.truth_(fits_QMARK_(holder_7, id_6, scale_2))) {
kept_3.add(holder_7)}
};
drop_controls_BANG_(el, kept_3);
for (let G__8 of squint_core.iterable(items(el))) {
const item_9 = G__8;
const id_10 = `${rating_1??''}${"."}${key_of(item_9)??''}`;
if (squint_core.truth_(holder_of(item_9))) {
} else {
const holder_11 = new_holder(item_9, id_10, scale_2);
item_9.append(holder_11);
core.restore_within_BANG_(holder_11)};
item_9.append(holder_of(item_9));
const controls_12 = item_9.querySelector(".hc-rate-controls");
controls_12.setAttribute("aria-label", item_name(item_9));
for (let G__13 of squint_core.iterable(Array.from(controls_12.querySelectorAll(".hc-ask-bar, .hc-ask")))) {
const n_14 = G__13;
n_14.remove()
}
};
return add_empty_cells_BANG_(el);

};
var render_BANG_ = function (report_BANG_) {
for (let G__1 of squint_core.iterable(Array.from(document.querySelectorAll("[data-rate]")))) {
const el_2 = G__1;
const temp__23255__auto___3 = problem(el_2);
if (squint_core.truth_(temp__23255__auto___3)) {
const p_4 = temp__23255__auto___3;
const id_5 = el_2.getAttribute("data-rate");
drop_controls_BANG_(el_2, (new Set()));
report_BANG_("choice", `${"rating \""}${id_5??''}${"\": "}${p_4??''}`, id_5)} else {
render_rating_BANG_(el_2)}
}
return null;

};

export { listed, holder_of, rating_of, render_rating_BANG_, row_QMARK_, new_holder, repeated, fits_QMARK_, words, items, kit_node_QMARK_, key_of, add_empty_cells_BANG_, drop_controls_BANG_, rating_el, render_BANG_, item_controls_QMARK_, problem, item_name }
