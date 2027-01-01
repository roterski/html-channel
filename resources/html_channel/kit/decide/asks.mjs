import * as squint_core from '../squint-core.js';
import * as core from './core.mjs';
import * as decide_DOT_core from './core.mjs';
import * as picks from './picks.mjs';
import * as decide_DOT_picks from './picks.mjs';
import * as rating from './rating.mjs';
import * as decide_DOT_rating from './rating.mjs';
var state = squint_core.atom(({"shown": 0, "file": null, "syncing": false, "started": false}));
var folds = (new Map());
var labels = (new Map());
var asks = (new Map());
var settle_ms = 1500;
var seen_ms = 1000;
var el_BANG_ = /* @__PURE__ */ (() => {
const impl6_1 = (function (tag, attrs, children) {
const e_2 = document.createElement(tag);
for (let G__3 of squint_core.iterable(Object.entries(((squint_core.truth_(attrs)) ? (attrs) : (({})))))) {
const vec___4_7 = G__3;
const k_8 = squint_core.nth(vec___4_7, 0, null);
const v_9 = squint_core.nth(vec___4_7, 1, null);
e_2.setAttribute(k_8, v_9)
};
for (let G__10 of squint_core.iterable(children)) {
const c_11 = G__10;
if (!(c_11 == null)) {
e_2.append(c_11)}
};
return e_2;

});
const f2 = (function (arg3, arg4, ...rest5) {
const self__23546__auto___12 = this;
return impl6_1.call(self__23546__auto___12, arg3, arg4, (((rest5.length === 0)) ? (null) : (rest5)));

});
(f2["squint$lang$variadic"] = impl6_1);
return f2;

})();
var report_BANG_ = function (message, source) {
return squint_core.get(squint_core.deref(state), "report!")("ask", message, source);

};
var text_of = function (el) {
return el.textContent.replace(/\s+/, " ").trim();

};
var split_anchor = function (anchor) {
const i_1 = anchor.indexOf("=");
if ((i_1 < 0)) {
return [anchor, null]} else {
return [squint_core.subs(anchor, 0, i_1), squint_core.subs(anchor, (i_1 + 1))]};

};
var store_key = function (what) {
return `${"html-channel:asks-"}${what??''}${":"}${location.pathname??''}`;

};
var stored_set = function (what) {
return (new Set((() => {
const or_3_4 = (() => {
try{
const G__7_1 = localStorage.getItem(store_key(what));
if ((G__7_1 == null)) {
return null} else {
return JSON.parse(G__7_1)};
}
catch(__2){
return null;
}

})();
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
return []};

})()));

};
var add_stored_BANG_ = function (what, k) {
const s_1 = stored_set(what);
s_1.add(k);
try{
return localStorage.setItem(store_key(what), JSON.stringify(Array.from(s_1)));
}
catch(__2){
return null;
}
;

};
var parse_html = function (html) {
const t_1 = document.createElement("template");
t_1.innerHTML = html;
return t_1.content;

};
var inline_QMARK_ = function (el) {
const d_1 = getComputedStyle(el).display;
const or_2_3 = d_1.startsWith("inline");
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
return ("contents" === d_1)};

};
var table_like_QMARK_ = function (el) {
const d_1 = getComputedStyle(el).display;
const or_2_3 = d_1.startsWith("table");
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
return ("list-item" === d_1)};

};
var never_asked_sel = ".hc-diff, .hc-ask, .hc-ask-earlier";
var off_QMARK_ = function (el) {
if (!(el.closest(never_asked_sel) == null)) {
return true} else {
return ("off" === (() => {
const G__8_1 = el.closest("[data-ask=off], [data-ask=on]");
if ((G__8_1 == null)) {
return null} else {
return G__8_1.getAttribute("data-ask")};

})())};

};
var container_for = function (id) {
return document.querySelector(`${"[data-question=\""}${CSS.escape(id)??''}${"\"]"}`);

};
var radio_label = function (input) {
const or_1_2 = input.closest("label");
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
const or_3_4 = ((squint_core.truth_(squint_core.seq(input.id))) ? (document.querySelector(`${"label[for=\""}${CSS.escape(input.id)??''}${"\"]"}`)) : (null));
if (squint_core.truth_(or_3_4)) {
return or_3_4} else {
return input};
};

};
var option_sel = function () {
return "button[data-decision][data-choice], input[type=radio][data-decision], input[type=checkbox][data-decision][value]";

};
var option_QMARK_ = function (el) {
const and_1_2 = el.matches(option_sel());
if (squint_core.truth_(and_1_2)) {
const and_3_4 = ((!("checkbox" === el.type)) || (picks.pick_box_QMARK_(el)));
if (squint_core.truth_(and_3_4)) {
if ((el.closest(".hc-rate-controls") == null)) {
if (!("status" === el.dataset.decision)) {
return squint_core.not(off_QMARK_(el))} else {
return false}} else {
return false}} else {
return and_3_4};
} else {
return and_1_2};

};
var option_anchor = function (el) {
return `${el.dataset.decision??''}${"="}${((("BUTTON" === el.tagName)) ? (el.dataset.choice) : (el.value))??''}`;

};
var option_for = function (id, value) {
return squint_core.some((function (el) {
if (squint_core.truth_((() => {
const and_1_2 = option_QMARK_(el);
if (squint_core.truth_(and_1_2)) {
return squint_core._EQ_(value, ((("BUTTON" === el.tagName)) ? (el.dataset.choice) : (el.value)))} else {
return and_1_2};

})())) {
return el;
};

}), Array.from(core.els_for(id)));

};
var first_heading = function (container) {
const or_1_2 = ((("DETAILS" === container.tagName)) ? (container.querySelector(":scope > summary")) : (null));
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return container.querySelector("h1, h2, h3, h4, h5, h6")};

};
var label_of = function (anchor) {
const or_1_2 = labels.get(anchor);
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
const vec___3_6 = split_anchor(anchor);
const id_7 = squint_core.nth(vec___3_6, 0, null);
const value_8 = squint_core.nth(vec___3_6, 1, null);
const el_9 = ((squint_core.truth_(value_8)) ? ((() => {
const G__9_10 = option_for(id_7, value_8);
if ((G__9_10 == null)) {
return null} else {
return (function (_PERCENT_1) {
if (("BUTTON" === _PERCENT_1.tagName)) {
return _PERCENT_1} else {
return radio_label(_PERCENT_1)};

})(G__9_10)};

})()) : ((() => {
const G__10_11 = container_for(id_7);
if ((G__10_11 == null)) {
return null} else {
return first_heading(G__10_11)};

})()));
const t_12 = (() => {
const or_15_16 = (() => {
const G__11_13 = el_9;
const G__11_14 = (((G__11_13 == null)) ? (null) : (text_of(G__11_13)));
if ((G__11_14 == null)) {
return null} else {
return squint_core.not_empty(G__11_14)};

})();
if (squint_core.truth_(or_15_16)) {
return or_15_16} else {
if (squint_core.truth_(value_8)) {
return null} else {
const G__12_17 = container_for(id_7);
if ((G__12_17 == null)) {
return null} else {
return G__12_17.getAttribute("aria-label")};
}};

})();
if (squint_core.truth_(squint_core.seq(t_12))) {
return t_12} else {
return anchor};
};

};
var context_of = function (anchor) {
const vec___1_4 = split_anchor(anchor);
const id_5 = squint_core.nth(vec___1_4, 0, null);
const value_6 = squint_core.nth(vec___1_4, 1, null);
const answer_7 = squint_core.get(squint_core.get(squint_core.deref(core.answers), id_5), "value");
const G__13_8 = ({"question": label_of(id_5)});
const G__13_9 = ((squint_core.truth_(value_6)) ? (({...G__13_8,["option"]:label_of(anchor)})) : (G__13_8));
if (!(answer_7 == null)) {
return squint_core.assoc(G__13_9, "answer", answer_7)} else {
return G__13_9};

};
var new_ask_id = function () {
return `ask-${Date.now().toString(36)??''}-${Math.random().toString(36).slice(2, 8)??''}`;

};
var ask_form = function (anchor) {
const text_1 = el_BANG_("textarea", ({"class": "hc-ask-text", "rows": "2", "placeholder": `${"Ask about "}${label_of(anchor)??''}${"…"}`, "aria-label": `${"Your question about "}${label_of(anchor)??''}`}));
const send_2 = el_BANG_("button", ({"type": "button", "class": "hc-ask-send"}), "Ask");
const more_3 = el_BANG_("button", ({"type": "button", "class": "hc-ask-more"}), "More detail");
send_2.addEventListener("click", (function (_) {
return send_ask_BANG_(anchor, "ask", text_1);

}));
more_3.addEventListener("click", (function (_) {
return send_ask_BANG_(anchor, "more", null);

}));
return el_BANG_("div", ({"class": "hc-ask-form"}), text_1, el_BANG_("div", ({"class": "hc-ask-actions"}), send_2, more_3));

};
var set_open_BANG_ = function (anchor, open_QMARK_) {
const temp__23314__auto___1 = folds.get(anchor);
if (squint_core.truth_(temp__23314__auto___1)) {
const map___2_4 = temp__23314__auto___1;
const map___2_5 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___2_4))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___2_4))) ? (map___2_4) : (squint_core.seq_to_map_for_destructuring(map___2_4)))) : (map___2_4));
const panel_6 = squint_core.get(map___2_5, "panel");
const toggle_7 = squint_core.get(map___2_5, "toggle");
panel_6.hidden = squint_core.not(open_QMARK_);
if (squint_core.truth_(toggle_7)) {
return toggle_7.setAttribute("aria-expanded", `${open_QMARK_??''}`);
};
};

};
var new_toggle = function (anchor, panel) {
const b_1 = el_BANG_("button", ({"type": "button", "class": "hc-ask-toggle", "aria-expanded": "false", "aria-label": `${"More about "}${label_of(anchor)??''}`}), "more…");
b_1.addEventListener("click", (function (_) {
const open_QMARK__2 = panel.hidden;
set_open_BANG_(anchor, open_QMARK__2);
if (squint_core.truth_(open_QMARK__2)) {
const G__14_3 = panel.querySelector(".hc-ask-text");
if ((G__14_3 == null)) {
return null} else {
return G__14_3.focus()};
};

}));
return b_1;

};
var after_option_line = function (node, el, stop) {
let n_1 = el;
while(true){
const p_2 = n_1.parentElement;
if ((((p_2 == null)) || ((((p_2 === stop)) || ((p_2 === document.body)))))) {
const end_3 = (() => {
let m_4 = n_1;
while(true){
const nx_5 = m_4.nextElementSibling;
if (squint_core.truth_(((squint_core.truth_(nx_5)) ? ((() => {
const and_6_7 = inline_QMARK_(nx_5);
if (squint_core.truth_(and_6_7)) {
return squint_core.not(nx_5.matches("[data-clear], textarea, select, input:not([type=radio]):not([type=checkbox]), .hc-ask"))} else {
return and_6_7};

})()) : (nx_5)))) {
let G__8 = nx_5;
m_4 = G__8;
continue;
} else {
return m_4};
;break;
}

})();
return end_3.after(node);
} else {
if (squint_core.truth_(inline_QMARK_(p_2))) {
let G__9 = p_2;
n_1 = G__9;
continue;
} else {
if (squint_core.truth_(table_like_QMARK_(p_2))) {
return p_2.append(node)} else {
if ("else") {
return p_2.after(node)} else {
return null}}}};
;break;
}
;

};
var new_fold_BANG_ = function (anchor) {
labels.set(anchor, label_of(anchor));
const share_QMARK__1 = squint_core.get(squint_core.deref(state), "share?");
const thread_2 = el_BANG_("div", ({"class": "hc-ask-thread"}));
const panel_3 = el_BANG_("div", ({"class": "hc-ask", "data-ask-panel": anchor}), thread_2);
const toggle_4 = ((squint_core.truth_(share_QMARK__1)) ? (null) : (new_toggle(anchor, panel_3)));
if (squint_core.truth_(share_QMARK__1)) {
} else {
panel_3.append(ask_form(anchor), el_BANG_("div", ({"class": "hc-ask-closed-note"}), "Done was clicked, so the agent isn't waiting: ask in chat."))};
panel_3.hidden = true;
folds.set(anchor, ({"panel": panel_3, "thread": thread_2, "toggle": toggle_4}));
return folds.get(anchor);

};
var named_fold_BANG_ = function (anchor, label) {
labels.set(anchor, label);
const map___1_3 = (() => {
const or_4_5 = folds.get(anchor);
if (squint_core.truth_(or_4_5)) {
return or_4_5} else {
return new_fold_BANG_(anchor)};

})();
const map___1_6 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const fold_7 = map___1_6;
const panel_8 = squint_core.get(map___1_6, "panel");
const toggle_9 = squint_core.get(map___1_6, "toggle");
const G__15_10 = toggle_9;
if ((G__15_10 == null)) {
} else {
G__15_10.setAttribute("aria-label", `${"More about "}${label??''}`)};
const temp__23314__auto___11 = panel_8.querySelector(".hc-ask-text");
if (squint_core.truth_(temp__23314__auto___11)) {
const text_12 = temp__23314__auto___11;
text_12.setAttribute("placeholder", `${"Ask about "}${label??''}${"…"}`);
text_12.setAttribute("aria-label", `${"Your question about "}${label??''}`)};
return fold_7;

};
var add_fold_BANG_ = function (anchor, container, option) {
if (squint_core.truth_(folds.has(anchor))) {
return null} else {
const map___1_3 = new_fold_BANG_(anchor);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const panel_5 = squint_core.get(map___1_4, "panel");
const toggle_6 = squint_core.get(map___1_4, "toggle");
const slot_7 = document.querySelector(`${"[data-ask-slot=\""}${CSS.escape(anchor)??''}${"\"]"}`);
if (squint_core.not(option)) {
if (squint_core.truth_(toggle_6)) {
container.append(el_BANG_("div", ({"class": "hc-ask-bar"}), toggle_6))};
container.append(panel_5)} else {
const host_8 = ((("BUTTON" === option.tagName)) ? (option) : (radio_label(option)));
if (squint_core.truth_(toggle_6)) {
host_8.after(toggle_6)};
if (squint_core.truth_(slot_7)) {
slot_7.append(panel_5)} else {
after_option_line(panel_5, host_8, ((squint_core.truth_(container)) ? (container) : (document.body)))}};
return folds.get(anchor);
};

};
var add_folds_within_BANG_ = function (root) {
const containers_1 = (() => {
const G__16_2 = Array.from(root.querySelectorAll("[data-question]"));
if (squint_core.truth_((() => {
const and_3_4 = root.matches;
if (squint_core.truth_(and_3_4)) {
return root.matches("[data-question]")} else {
return and_3_4};

})())) {
return G__16_2.concat([root])} else {
return G__16_2};

})();
for (let G__5 of squint_core.iterable(containers_1)) {
const c_6 = G__5;
if (squint_core.not(off_QMARK_(c_6))) {
add_fold_BANG_(c_6.dataset.question, c_6, null)}
};
for (let G__7 of squint_core.iterable(Array.from(root.querySelectorAll(option_sel())))) {
const o_8 = G__7;
if (squint_core.truth_(option_QMARK_(o_8))) {
const vec___9_12 = split_anchor(option_anchor(o_8));
const id_13 = squint_core.nth(vec___9_12, 0, null);
add_fold_BANG_(option_anchor(o_8), container_for(id_13), o_8)}
}
return null;

};
var fold_for = function (anchor) {
const or_1_2 = folds.get(anchor);
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
if (squint_core.truth_(squint_core.get(squint_core.deref(state), "share?"))) {
const vec___3_6 = split_anchor(anchor);
const id_7 = squint_core.nth(vec___3_6, 0, null);
const value_8 = squint_core.nth(vec___3_6, 1, null);
if (squint_core.truth_(value_8)) {
const temp__23314__auto___9 = option_for(id_7, value_8);
if (squint_core.truth_(temp__23314__auto___9)) {
const o_10 = temp__23314__auto___9;
return add_fold_BANG_(anchor, container_for(id_7), o_10);
};
} else {
const temp__23314__auto___11 = container_for(id_7);
if (squint_core.truth_(temp__23314__auto___11)) {
const c_12 = temp__23314__auto___11;
if (squint_core.truth_(off_QMARK_(c_12))) {
return null} else {
return add_fold_BANG_(anchor, c_12, null);
};
};
};
}};

};
var resolved_of = function (id) {
const G__17_1 = squint_core.get(squint_core.deref(state), "file");
const G__17_2 = (((G__17_1 == null)) ? (null) : (G__17_1.resolved));
if ((G__17_2 == null)) {
return null} else {
return G__17_2[id]};

};
var queued_QMARK_ = function (id) {
return squint_core.some((function (_PERCENT_1) {
if (("ask" === squint_core.get(_PERCENT_1, "id"))) {
return squint_core._EQ_(id, squint_core.get(squint_core.get(_PERCENT_1, "value"), "ask"))} else {
return false};

}), squint_core.get(squint_core.deref(core.state), "queue"));

};
var status_text = function (id) {
const r_1 = resolved_of(id);
if (squint_core.truth_(r_1)) {
if (squint_core.truth_(((squint_core.empty_QMARK_(squint_core.get(r_1, "by"))) && (squint_core.get(r_1, "note"))))) {
return `${"Declined: "}${squint_core.get(r_1, "note")??''}`} else {
if (squint_core.truth_(squint_core.get(r_1, "note"))) {
return `${"Answered. "}${squint_core.get(r_1, "note")??''}`} else {
if ("else") {
return "Answered"} else {
return null}}}} else {
if (squint_core.truth_(queued_QMARK_(id))) {
return "Waiting to send…"} else {
if ("else") {
return "Sent: the answer appears here"} else {
return null}}};

};
var ask_item = function (ask) {
const temp__23314__auto___1 = fold_for(squint_core.get(ask, "anchor"));
if (squint_core.truth_(temp__23314__auto___1)) {
const map___2_4 = temp__23314__auto___1;
const map___2_5 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___2_4))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___2_4))) ? (map___2_4) : (squint_core.seq_to_map_for_destructuring(map___2_4)))) : (map___2_4));
const thread_6 = squint_core.get(map___2_5, "thread");
const or_7_8 = thread_6.querySelector(`${"[data-ask-id=\""}${CSS.escape(squint_core.get(ask, "ask"))??''}${"\"]"}`);
if (squint_core.truth_(or_7_8)) {
return or_7_8} else {
const item_9 = el_BANG_("div", ({"class": "hc-ask-item", "data-ask-id": squint_core.get(ask, "ask")}), el_BANG_("div", ({"class": "hc-ask-q"}), ((("more" === squint_core.get(ask, "kind"))) ? ("You asked for more detail") : (`${"You asked: "}${squint_core.get(ask, "text")??''}`))), el_BANG_("div", ({"class": "hc-ask-status"})));
thread_6.append(item_9);
return item_9;
};
};

};
var refresh_statuses_BANG_ = function () {
for (let G__1 of squint_core.iterable(Array.from(asks.entries()))) {
const vec___2_5 = G__1;
const id_6 = squint_core.nth(vec___2_5, 0, null);
const ask_7 = squint_core.nth(vec___2_5, 1, null);
const temp__23314__auto___8 = ask_item(ask_7);
if (squint_core.truth_(temp__23314__auto___8)) {
const item_9 = temp__23314__auto___8;
item_9.querySelector(".hc-ask-status").textContent = status_text(id_6);
item_9.classList.toggle("hc-ask-resolved", !(resolved_of(id_6) == null))}
}
return null;

};
var send_ask_BANG_ = function (anchor, kind, textarea) {
const text_1 = ((squint_core.truth_(textarea)) ? (textarea.value.trim()) : (""));
if (squint_core.truth_(((("more" === kind)) || (squint_core.seq(text_1))))) {
const ask_2 = ({"ask": new_ask_id(), "anchor": anchor, "kind": kind, "text": text_1, "context": context_of(anchor)});
asks.set(ask_2["ask"], ask_2);
core.record_BANG_("ask", ask_2);
if (squint_core.truth_(textarea)) {
textarea.value = ""};
refresh_statuses_BANG_();
return update_toggle_BANG_(anchor);
};

};
var visible_since = (new Map());
var mark_seen_BANG_ = function (region) {
const temp__23314__auto___1 = region.getAttribute("data-ask-key");
if (squint_core.truth_(temp__23314__auto___1)) {
const k_2 = temp__23314__auto___1;
add_stored_BANG_("seen", k_2)};
region.removeAttribute("data-ask-badge");
const temp__23314__auto___3 = region.closest("[data-ask-panel]");
if (squint_core.truth_(temp__23314__auto___3)) {
const p_4 = temp__23314__auto___3;
return update_toggle_BANG_(p_4.getAttribute("data-ask-panel"));
};

};
var box_of = function (region) {
if (("contents" === getComputedStyle(region).display)) {
const or_1_2 = region.firstElementChild;
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return region};
} else {
return region};

};
var seen_observer = ((!(window.IntersectionObserver == null)) ? ((new IntersectionObserver((function (entries) {
for (let G__1 of squint_core.iterable(entries)) {
const e_2 = G__1;
const box_3 = e_2.target;
const region_4 = (() => {
const or_5_6 = box_3.closest("[data-ask-badge]");
if (squint_core.truth_(or_5_6)) {
return or_5_6} else {
return box_3};

})();
if (squint_core.truth_(e_2.isIntersecting)) {
visible_since.set(box_3, setTimeout((function () {
seen_observer.unobserve(box_3);
return mark_seen_BANG_(region_4);

}), seen_ms))} else {
const G__18_7 = visible_since.get(box_3);
if ((G__18_7 == null)) {
} else {
clearTimeout(G__18_7)};
visible_since.delete(box_3)}
}
return null;

}), ({"threshold": 0.5})))) : (null));
var badge_BANG_ = function (region, kind, k) {
region.setAttribute("data-ask-key", k);
if (squint_core.truth_((() => {
const or_1_2 = squint_core.get(squint_core.deref(state), "share?");
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return stored_set("seen").has(k)};

})())) {
return null} else {
region.setAttribute("data-ask-badge", kind);
const G__19_3 = seen_observer;
if ((G__19_3 == null)) {
return null} else {
return G__19_3.observe(box_of(region))};
};

};
var answers_in = function (anchor) {
const thread_1 = squint_core.get(folds.get(anchor), "thread");
return ({"answers": ((squint_core.truth_(thread_1)) ? (thread_1.querySelectorAll(".hc-ask-answer").length) : (0)), "unseen?": !((() => {
const G__20_2 = thread_1;
if ((G__20_2 == null)) {
return null} else {
return G__20_2.querySelector("[data-ask-badge]")};

})() == null)});

};
var answers_listeners = squint_core.atom([]);
var on_answers_changed_BANG_ = function (f) {
return squint_core.swap_BANG_(answers_listeners, squint_core.conj, f);

};
var update_toggle_BANG_ = function (anchor) {
const temp__23314__auto___1 = squint_core.get(folds.get(anchor), "toggle");
if (squint_core.truth_(temp__23314__auto___1)) {
const toggle_2 = temp__23314__auto___1;
const map___3_5 = answers_in(anchor);
const map___3_6 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___3_5))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___3_5))) ? (map___3_5) : (squint_core.seq_to_map_for_destructuring(map___3_5)))) : (map___3_5));
const answers_7 = squint_core.get(map___3_6, "answers");
const unseen_QMARK__8 = squint_core.get(map___3_6, "unseen?");
toggle_2.textContent = `${"more…"}${(((answers_7 > 0)) ? (`${" ("}${answers_7??''}${")"}`) : (null))??''}`;
toggle_2.classList.toggle("hc-ask-unseen", unseen_QMARK__8)};
for (let G__9 of squint_core.iterable(squint_core.deref(answers_listeners))) {
const f_10 = G__9;
f_10(anchor)
}
return null;

};
var earlier_list = function () {
const or_1_2 = document.getElementById("hc-ask-earlier");
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
const box_3 = el_BANG_("section", ({"id": "hc-ask-earlier", "class": "hc-ask-earlier"}), el_BANG_("h2", ({}), "Earlier answers"));
const done_4 = document.querySelector("[data-decision=status][data-choice=done]");
if (squint_core.truth_(done_4)) {
(() => {
const or_5_6 = done_4.closest("p, div, section, footer");
if (squint_core.truth_(or_5_6)) {
return or_5_6} else {
return done_4};

})().before(box_3)} else {
document.body.append(box_3)};
return box_3;
};

};
var answer_el = function (op, k, earlier_QMARK_) {
const a_1 = el_BANG_("div", ({"class": "hc-ask-answer"}));
if (squint_core.truth_(earlier_QMARK_)) {
a_1.append(el_BANG_("div", ({"class": "hc-ask-earlier-mark"}), "From an earlier version of this page"))};
a_1.append(parse_html(squint_core.get(op, "body")));
badge_BANG_(a_1, "new", k);
return a_1;

};
var apply_answer_BANG_ = function (op, k, earlier_QMARK_, inserted) {
const ask_1 = (() => {
const G__21_2 = squint_core.get(op, "ask");
if ((G__21_2 == null)) {
return null} else {
return asks.get(G__21_2)};

})();
const fold_3 = fold_for(squint_core.get(op, "anchor"));
const a_4 = answer_el(op, k, earlier_QMARK_);
if (squint_core.truth_(fold_3)) {
const temp__23255__auto___5 = (() => {
const G__22_6 = ask_1;
if ((G__22_6 == null)) {
return null} else {
return ask_item(G__22_6)};

})();
if (squint_core.truth_(temp__23255__auto___5)) {
const item_7 = temp__23255__auto___5;
const after_8 = (() => {
let n_9 = item_7;
while(true){
const nx_10 = n_9.nextElementSibling;
if (squint_core.truth_(((squint_core.truth_(nx_10)) ? (nx_10.classList.contains("hc-ask-answer")) : (nx_10)))) {
let G__11 = nx_10;
n_9 = G__11;
continue;
} else {
return n_9};
;break;
}

})();
after_8.after(a_4)} else {
squint_core.get(fold_3, "thread").append(a_4)};
squint_core.get(fold_3, "panel").hidden = (() => {
const and_12_13 = squint_core.get(fold_3, "panel").hidden;
if (squint_core.truth_(and_12_13)) {
return squint_core.not(squint_core.get(squint_core.deref(state), "share?"))} else {
return and_12_13};

})();
update_toggle_BANG_(squint_core.get(op, "anchor"))} else {
earlier_list().append(el_BANG_("div", ({"class": "hc-ask-earlier-item"}), el_BANG_("div", ({"class": "hc-ask-earlier-anchor"}), label_of(squint_core.get(op, "anchor"))), a_4))};
return inserted.push(a_4);

};
var apply_op_BANG_ = function (op, k, inserted) {
if (("answer" === squint_core.get(op, "op"))) {
return apply_answer_BANG_(op, k, (squint_core.get(op, "rev") < squint_core.get(squint_core.deref(core.state), "rev")), inserted);
};

};
var answers_file_QMARK_ = function (f) {
if (squint_core.truth_(f)) {
const and_1_2 = Number.isInteger(f.version);
if (squint_core.truth_(and_1_2)) {
const and_3_4 = Array.isArray(f.ops);
if (squint_core.truth_(and_3_4)) {
if (!(f.resolved == null)) {
return squint_core.not(Array.isArray(f.resolved))} else {
return false}} else {
return and_3_4};
} else {
return and_1_2};
} else {
return f};

};
var apply_file_BANG_ = async function (f) {
if (squint_core.not(answers_file_QMARK_(f))) {
return report_BANG_("the answers file isn't one: it needs version, ops and resolved", "answers-file")} else {
const shown_1 = squint_core.get(squint_core.deref(state), "shown");
const inserted_2 = [];
squint_core.swap_BANG_(state, squint_core.assoc, "file", f, "shown", f.version);
for (let G__3 of squint_core.iterable(Object.entries(f.resolved))) {
const vec___4_7 = G__3;
const id_8 = squint_core.nth(vec___4_7, 0, null);
const r_9 = squint_core.nth(vec___4_7, 1, null);
if (squint_core.not(asks.has(id_8))) {
asks.set(id_8, ({"ask": id_8, "anchor": squint_core.get(r_9, "anchor"), "kind": squint_core.get(r_9, "kind"), "text": squint_core.get(r_9, "text")}))}
};
for (let G__10 of squint_core.iterable(squint_core.map_indexed(squint_core.vector, f.ops))) {
const vec___11_14 = G__10;
const i_15 = squint_core.nth(vec___11_14, 0, null);
const op_16 = squint_core.nth(vec___11_14, 1, null);
if ((squint_core.get(op_16, "version") > shown_1)) {
try{
apply_op_BANG_(op_16, `${squint_core.get(op_16, "version")??''}${":"}${i_15??''}`, inserted_2)}
catch(e_17){
report_BANG_(`${"op "}${(i_15 + 1)}${" didn't apply: "}${e_17.message??''}`, "answers-file")}
}
};
refresh_statuses_BANG_();
for (let G__18 of squint_core.iterable(inserted_2)) {
const root_19 = G__18;
(await squint_core.get(squint_core.deref(state), "rescan!")(root_19))
}
return null;
};

};
var sync_BANG_ = async function (poll) {
if (squint_core.truth_(squint_core.get(squint_core.deref(state), "started"))) {
} else {
squint_core.swap_BANG_(state, squint_core.assoc, "started", true);
if (squint_core.truth_(squint_core.get(squint_core.deref(core.state), "done"))) {
close_asking_BANG_()};
for (let G__1 of squint_core.iterable((await (async () => {
const or_2_3 = squint_core.get(squint_core.deref(core.state), "open-asks");
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
return []};

})()))) {
const a_4 = G__1;
asks.set(squint_core.get(a_4, "ask"), a_4)
};
refresh_statuses_BANG_()};
if (squint_core.truth_((await (async () => {
const or_5_6 = squint_core.get(squint_core.deref(state), "syncing");
if (squint_core.truth_(or_5_6)) {
return or_5_6} else {
return !((await (async () => {
const or_7_8 = squint_core.get(poll, "asks");
if (squint_core.truth_(or_7_8)) {
return or_7_8} else {
return 0};

})()) > squint_core.get(squint_core.deref(state), "shown"))};

})()))) {
return refresh_statuses_BANG_()} else {
squint_core.swap_BANG_(state, squint_core.assoc, "syncing", true);
try{
const r_9 = (await squint_core.get(squint_core.deref(core.transport), "answers")());
if (squint_core.truth_(squint_core.get(r_9, "answers"))) {
return (await apply_file_BANG_(squint_core.get(r_9, "answers")))} else {
if (squint_core.truth_(squint_core.get(r_9, "error"))) {
return report_BANG_(`${"the answers file "}${squint_core.get(r_9, "error")??''}`, "answers-file")} else {
return null}};
}
finally{
squint_core.swap_BANG_(state, squint_core.assoc, "syncing", false)}
;
};

};
var open_asks = function () {
if (squint_core.truth_((() => {
const or_1_2 = squint_core.get(squint_core.deref(state), "share?");
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
if ((folds.size === 0)) {
return (asks.size === 0)} else {
return false}};

})())) {
return null} else {
return squint_core.vec(squint_core.lazy((function* () {
for (let G__3 of squint_core.iterable(Array.from(asks.entries()))) {
const vec___4_7 = G__3;
const id_8 = squint_core.nth(vec___4_7, 0, null);
const a_9 = squint_core.nth(vec___4_7, 1, null);
if ((resolved_of(id_8) == null)) {
yield squint_core.select_keys(a_9, ["ask", "anchor", "kind", "text"]);}
}
return null;

})));
};

};
var note_id_re = /-note$/;
var report_bare_questions_BANG_ = function () {
const ids_1 = squint_core.distinct(squint_core.lazy((function* () {
for (let G__2 of squint_core.iterable(Array.from(document.querySelectorAll("[data-decision]")))) {
const el_3 = G__2;
const id_4 = el_3.dataset.decision;
if (((squint_core.not(off_QMARK_(el_3))) && (((!("status" === id_4)) && (((!("notes" === id_4)) && (((squint_core.not(note_id_re.test(id_4))) && (((squint_core.not(core.report_only_ids.has(id_4))) && (squint_core.not(core.request_ids.has(id_4))))))))))))) {
yield id_4;}
}
return null;

})));
for (let G__5 of squint_core.iterable(ids_1)) {
const id_6 = G__5;
if ((container_for(id_6) == null)) {
report_BANG_(`${"question \""}${id_6??''}${"\" has no data-question container, so it gets no \"more…\" fold: "}${"wrap its heading, evidence and controls in <section data-question=\""}${id_6??''}${"\">, "}${"or, if it asks about an answer (such as how sure the reader is), put data-ask=\"off\" on it"}`, id_6)}
}
return null;

};
var close_asking_BANG_ = function () {
return document.documentElement.classList.add("hc-asks-closed");

};
var kept_folds = squint_core.atom(({}));
var before_morph_BANG_ = function () {
return squint_core.reset_BANG_(kept_folds, squint_core.into(({}), squint_core.lazy((function* () {
for (let G__1 of squint_core.iterable(Array.from(folds.entries()))) {
const vec___2_7 = G__1;
const anchor_8 = squint_core.nth(vec___2_7, 0, null);
const map___5_9 = squint_core.nth(vec___2_7, 1, null);
const map___5_10 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___5_9))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___5_9))) ? (map___5_9) : (squint_core.seq_to_map_for_destructuring(map___5_9)))) : (map___5_9));
const panel_11 = squint_core.get(map___5_10, "panel");
const text_12 = (yield* (function* () {
const G__23_13 = panel_11.querySelector(".hc-ask-text");
if ((G__23_13 == null)) {
return null} else {
return G__23_13.value};

})());
yield [anchor_8, ({"text": text_12, "open": squint_core.not(panel_11.hidden)})];
}
return null;

}))));

};
var after_morph_BANG_ = async function () {
if (squint_core.truth_(squint_core.get(squint_core.deref(state), "share?"))) {
return null} else {
folds.clear();
labels.clear();
document.documentElement.classList.remove("hc-asks-closed");
add_folds_within_BANG_(document.body);
for (let G__1 of squint_core.iterable(squint_core.deref(kept_folds))) {
const vec___2_7 = G__1;
const anchor_8 = squint_core.nth(vec___2_7, 0, null);
const map___5_9 = squint_core.nth(vec___2_7, 1, null);
const map___5_10 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___5_9))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___5_9))) ? (map___5_9) : (squint_core.seq_to_map_for_destructuring(map___5_9)))) : (map___5_9));
const text_11 = squint_core.get(map___5_10, "text");
const open_12 = squint_core.get(map___5_10, "open");
const fold_13 = folds.get(anchor_8);
if (squint_core.truth_(fold_13)) {
const temp__23314__auto___14 = squint_core.get(fold_13, "panel").querySelector(".hc-ask-text");
if (squint_core.truth_(temp__23314__auto___14)) {
const t_15 = temp__23314__auto___14;
t_15.value = ((squint_core.truth_(text_11)) ? (text_11) : (""))};
if (squint_core.truth_(open_12)) {
squint_core.get(fold_13, "panel").hidden = false;
const G__24_16 = squint_core.get(fold_13, "toggle");
if ((G__24_16 == null)) {
} else {
G__24_16.setAttribute("aria-expanded", "true")}}}
};
squint_core.reset_BANG_(kept_folds, ({}));
const temp__23314__auto___17 = squint_core.get(squint_core.deref(state), "file");
if (squint_core.truth_(temp__23314__auto___17)) {
const f_18 = temp__23314__auto___17;
squint_core.swap_BANG_(state, squint_core.assoc, "shown", 0);
(await apply_file_BANG_(f_18))};
return refresh_statuses_BANG_();
};

};
var start_BANG_ = function (p__25) {
const map___1_3 = p__25;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const report_BANG__5 = squint_core.get(map___1_4, "report!");
const rescan_BANG__6 = squint_core.get(map___1_4, "rescan!");
squint_core.swap_BANG_(state, squint_core.assoc, "report!", report_BANG__5, "rescan!", rescan_BANG__6, "share?", ("share" === squint_core.get(squint_core.deref(core.transport), "mode")));
if (squint_core.truth_(squint_core.get(squint_core.deref(state), "share?"))) {
} else {
add_folds_within_BANG_(document.body);
core.report_on_done_BANG_("asks", open_asks);
core.on_record_BANG_((function (id, value) {
if (((("status" === id)) && (("done" === value)))) {
return close_asking_BANG_();
};

}));
const later_7 = (function () {
return setTimeout(report_bare_questions_BANG_, settle_ms);

});
if (("complete" === document.readyState)) {
later_7()} else {
window.addEventListener("load", later_7)}};
return core.on_poll_BANG_(sync_BANG_);

};

export { answers_listeners, context_of, container_for, set_open_BANG_, seen_observer, parse_html, close_asking_BANG_, answers_file_QMARK_, on_answers_changed_BANG_, store_key, off_QMARK_, ask_item, kept_folds, sync_BANG_, ask_form, apply_op_BANG_, report_bare_questions_BANG_, new_fold_BANG_, radio_label, answer_el, after_morph_BANG_, asks, table_like_QMARK_, apply_answer_BANG_, first_heading, option_for, visible_since, never_asked_sel, add_stored_BANG_, refresh_statuses_BANG_, split_anchor, option_anchor, add_fold_BANG_, badge_BANG_, apply_file_BANG_, text_of, queued_QMARK_, folds, fold_for, labels, answers_in, start_BANG_, update_toggle_BANG_, mark_seen_BANG_, settle_ms, earlier_list, option_QMARK_, open_asks, report_BANG_, before_morph_BANG_, note_id_re, inline_QMARK_, state, seen_ms, el_BANG_, resolved_of, add_folds_within_BANG_, new_toggle, send_ask_BANG_, option_sel, status_text, stored_set, after_option_line, label_of, new_ask_id, named_fold_BANG_, box_of }
