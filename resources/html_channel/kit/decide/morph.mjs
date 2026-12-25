import * as squint_core from '../squint-core.js';
import * as core from './core.mjs';
import * as decide_DOT_core from './core.mjs';
var state = squint_core.atom(({"before-morph!": null, "after-morph!": null, "applying": false, "waiting": null, "close": null}));
var idiomorph_promise = squint_core.atom(null);
var idiomorph_BANG_ = function () {
const or_1_2 = squint_core.deref(idiomorph_promise);
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return squint_core.reset_BANG_(idiomorph_promise, import("../vendor/idiomorph.mjs").then((function (_PERCENT_1) {
return _PERCENT_1.Idiomorph;

})))};

};
var kit_node_QMARK_ = function (n) {
if ((1 === n.nodeType)) {
return n.hasAttribute("data-hc-kit")} else {
return false};

};
var kit_attributes = (new Set (["data-state"]));
var readers_attribute_QMARK_ = function (attr, node) {
if (squint_core.contains_QMARK_(kit_attributes, attr)) {
return true} else {
if (("open" === attr)) {
return ("DETAILS" === node.tagName)} else {
return false}};

};
var morph_options = ({"morphStyle": "innerHTML", "ignoreActiveValue": true, "callbacks": ({"beforeNodeRemoved": (function (n) {
return squint_core.not(kit_node_QMARK_(n));

}), "beforeAttributeUpdated": (function (attr, node, mutation) {
return squint_core.not(((("remove" === mutation)) && (readers_attribute_QMARK_(attr, node))));

})})});
var morph_BANG_ = function (Idiomorph, html) {
const doc_1 = (new DOMParser()).parseFromString(html, "text/html");
Idiomorph.morph(document.head, doc_1.head.innerHTML, morph_options);
return Idiomorph.morph(document.body, doc_1.body.innerHTML, morph_options);

};
var place = function () {
const walker_1 = document.createTreeWalker(document.body, NodeFilter.SHOW_ELEMENT);
const h_2 = innerHeight;
let out_3 = [];
while(true){
const el_4 = walker_1.nextNode();
if ((((el_4 == null)) || ((squint_core.count(out_3) >= 20)))) {
return out_3} else {
const r_5 = el_4.getBoundingClientRect();
let G__6 = (((((r_5.top >= 0)) && ((((r_5.top < h_2)) && ((((r_5.height > 0)) && ((el_4.closest("[data-hc-kit]") == null)))))))) ? (squint_core.conj(out_3, [el_4, r_5.top])) : (out_3));
out_3 = G__6;
continue;
};
;break;
}
;

};
var keep_place_BANG_ = function (p) {
const temp__23314__auto___1 = squint_core.first(squint_core.filter((function (_PERCENT_1) {
return squint_core.first(_PERCENT_1).isConnected;

}), p));
if (squint_core.truth_(temp__23314__auto___1)) {
const vec___2_5 = temp__23314__auto___1;
const el_6 = squint_core.nth(vec___2_5, 0, null);
const top_7 = squint_core.nth(vec___2_5, 1, null);
const moved_8 = (el_6.getBoundingClientRect().top - top_7);
if ((moved_8 === 0)) {
return null} else {
return window.scrollBy(0, moved_8);
};
};

};
var report_mismatches_BANG_ = function () {
for (let G__1 of squint_core.iterable(core.shown_mismatches())) {
const id_2 = G__1;
core.report_error_BANG_("morph", `${"after a morph, the controls of "}${JSON.stringify(id_2)??''}${" don't show the answer the page holds for it"}`, id_2)
}
return null;

};
var apply_event_BANG_ = async function (ev) {
if (("morph" === squint_core.get(ev, "mode"))) {
(await core.flush_BANG_());
const Idiomorph_1 = (await idiomorph_BANG_());
const p_2 = place();
squint_core.get(squint_core.deref(state), "before-morph!")();
morph_BANG_(Idiomorph_1, squint_core.get(ev, "html"));
core.set_revision_BANG_(squint_core.get(ev, "rev"));
core.show_answers_BANG_();
core.show_online_BANG_();
(await squint_core.get(squint_core.deref(state), "after-morph!")());
(await core.reload_answers_BANG_());
keep_place_BANG_(p_2);
return report_mismatches_BANG_();
} else {
(await core.flush_BANG_());
return location.reload();
};

};
var on_page_BANG_ = async function (ev) {
if (squint_core.truth_(squint_core.get(squint_core.deref(state), "applying"))) {
return squint_core.swap_BANG_(state, squint_core.assoc, "waiting", ev)} else {
if ((squint_core.get(ev, "rev") > (await (async () => {
const or_1_2 = squint_core.get(squint_core.deref(core.state), "rev");
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return 0};

})()))) {
squint_core.swap_BANG_(state, squint_core.assoc, "applying", true);
try{
(await apply_event_BANG_(ev))}
catch(e_3){
core.report_error_BANG_("morph", `${"revision "}${squint_core.get(ev, "rev")??''}${" didn't apply: "}${(await (async () => {
const or_4_5 = e_3.message;
if (squint_core.truth_(or_4_5)) {
return or_4_5} else {
return e_3};

})())??''}`, null)}
finally{
squint_core.swap_BANG_(state, squint_core.assoc, "applying", false)}
;
const temp__23314__auto___6 = squint_core.get(squint_core.deref(state), "waiting");
if (squint_core.truth_(temp__23314__auto___6)) {
const next_7 = temp__23314__auto___6;
squint_core.swap_BANG_(state, squint_core.assoc, "waiting", null);
return (await on_page_BANG_(next_7));
};
}};

};
var subscribe_BANG_ = function () {
const temp__23314__auto___1 = squint_core.get(squint_core.deref(core.transport), "events");
if (squint_core.truth_(temp__23314__auto___1)) {
const events_2 = temp__23314__auto___1;
return squint_core.swap_BANG_(state, squint_core.assoc, "close", events_2(squint_core.get(squint_core.deref(core.state), "rev"), ({"page": on_page_BANG_, "open": (function () {
return squint_core.swap_BANG_(core.state, squint_core.assoc, "stream-open", true);

}), "error": (function () {
return squint_core.swap_BANG_(core.state, squint_core.assoc, "stream-open", false);

})})));
};

};
var on_visibility_BANG_ = function (_) {
if (("hidden" === document.visibilityState)) {
const temp__23314__auto___1 = squint_core.get(squint_core.deref(state), "close");
if (squint_core.truth_(temp__23314__auto___1)) {
const close_2 = temp__23314__auto___1;
close_2();
squint_core.swap_BANG_(state, squint_core.assoc, "close", null);
return squint_core.swap_BANG_(core.state, squint_core.assoc, "stream-open", false, "stream-paused", true);
};
} else {
if (squint_core.truth_(squint_core.get(squint_core.deref(state), "close"))) {
return null} else {
squint_core.swap_BANG_(core.state, squint_core.assoc, "stream-paused", false);
return subscribe_BANG_();
}};

};
var follow_BANG_ = function () {
document.addEventListener("visibilitychange", on_visibility_BANG_);
if (("hidden" === document.visibilityState)) {
return null} else {
return subscribe_BANG_();
};

};
var checking_QMARK_ = function () {
return !((new URLSearchParams(location.search)).get("_check") == null);

};
var subscribe_after_load_BANG_ = function () {
if (("complete" === document.readyState)) {
return follow_BANG_()} else {
return window.addEventListener("load", follow_BANG_, ({"once": true}))};

};
var start_BANG_ = function (p__105) {
const map___1_3 = p__105;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const before_morph_BANG__5 = squint_core.get(map___1_4, "before-morph!");
const after_morph_BANG__6 = squint_core.get(map___1_4, "after-morph!");
squint_core.swap_BANG_(state, squint_core.assoc, "before-morph!", before_morph_BANG__5, "after-morph!", after_morph_BANG__6);
if (squint_core.truth_(checking_QMARK_())) {
return null} else {
return core.on_loaded_BANG_(subscribe_after_load_BANG_);
};

};

export { idiomorph_BANG_, kit_attributes, morph_BANG_, readers_attribute_QMARK_, place, keep_place_BANG_, on_visibility_BANG_, morph_options, start_BANG_, kit_node_QMARK_, follow_BANG_, apply_event_BANG_, idiomorph_promise, state, on_page_BANG_, subscribe_BANG_, subscribe_after_load_BANG_, checking_QMARK_, report_mismatches_BANG_ }
