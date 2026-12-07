import * as squint_core from '../squint-core.js';
var declared_libs = function () {
const G__144_1 = document.querySelector("meta[name=hc-libs]");
const G__144_2 = (((G__144_1 == null)) ? (null) : (G__144_1.getAttribute("content")));
const G__144_3 = (((G__144_2 == null)) ? (null) : (G__144_2.split(/[\s,]+/)));
if ((G__144_3 == null)) {
return null} else {
return G__144_3.filter((function (_PERCENT_1) {
return (_PERCENT_1.length > 0);

}))};

};
var import_adapter = function (lib) {
const G__145_1 = lib;
switch (G__145_1) {case "mermaid":
return import("../viz/mermaid.mjs");

break;
case "vega-lite":
return import("../viz/vega_lite.mjs");

break;
case "katex":
return import("../viz/katex.mjs");

break;
default:
return Promise.reject((new Error(`${"the kit has no adapter for \""}${lib??''}${"\""}`)))};

};
var notice_BANG_ = function (pre, text) {
const n_1 = document.createElement("div");
n_1.className = "hc-viz-error";
n_1.textContent = text;
return pre.after(n_1);

};
var block_failed_BANG_ = function (report_BANG_, lib, pre, i, message) {
const text_1 = `${lib??''}${" block "}${i??''}${": "}${message??''}`;
notice_BANG_(pre, text_1);
return report_BANG_("viz", text_1, `${lib??''}${"#"}${i??''}`);

};
var render_within_BANG_ = async function (report_BANG_, root) {
const declared_1 = (await (async () => {
const or_2_3 = declared_libs();
if (squint_core.truth_(or_2_3)) {
return or_2_3} else {
return []};

})());
const blocks_4 = Array.from(root.querySelectorAll("pre[data-viz], span[data-viz]"));
const by_lib_5 = squint_core.group_by((function (_PERCENT_1) {
return _PERCENT_1.dataset.viz;

}), blocks_4);
for (let G__6 of squint_core.iterable(by_lib_5)) {
const vec___7_10 = G__6;
const lib_11 = squint_core.nth(vec___7_10, 0, null);
const bs_12 = squint_core.nth(vec___7_10, 1, null);
if (squint_core.not(declared_1.includes(lib_11))) {
report_BANG_("undeclared", `${squint_core.count(bs_12)??''}${" <pre data-viz=\""}${lib_11??''}${"\"> block(s), but \""}${lib_11??''}${"\" isn't listed in <meta name=\"hc-libs\">"}`, lib_11)}
};
for (let G__13 of squint_core.iterable(declared_1)) {
const lib_14 = G__13;
const bs_15 = by_lib_5[lib_14];
if (squint_core.truth_(squint_core.seq(bs_15))) {
try{
const adapter_16 = (await import_adapter(lib_14));
(await adapter_16.render_BANG_(bs_15, (function (pre, i, message) {
return block_failed_BANG_(report_BANG_, lib_14, pre, i, message);

})))}
catch(e_17){
const why_18 = `${lib_14??''}${" didn't load, so its blocks show as source: "}${e_17.message??''}`;
for (let G__19 of squint_core.iterable(bs_15)) {
const pre_20 = G__19;
notice_BANG_(pre_20, why_18)
};
report_BANG_("viz", `${squint_core.count(bs_15)??''}${" "}${why_18}`, lib_14)}
}
}
return null;

};
var start_BANG_ = function (report_BANG_) {
return render_within_BANG_(report_BANG_, document);

};

export { declared_libs, import_adapter, notice_BANG_, block_failed_BANG_, render_within_BANG_, start_BANG_ }
