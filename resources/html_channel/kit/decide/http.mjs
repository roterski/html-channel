import * as squint_core from '../squint-core.js';
var page_context = function () {
const parts_1 = location.pathname.split("/");
const file_2 = parts_1.pop();
return ({"base": `${(new URL(import.meta.url)).origin??''}${parts_1.join("/")??''}`, "session": parts_1[(parts_1.length - 1)], "page": file_2.replace(/\.html?$/, "")});

};
var get_json = async function (url) {
try{
const r_1 = (await fetch(url, ({"cache": "no-store"})));
if (squint_core.truth_(r_1.ok)) {
return (await r_1.json());
};
}
catch(__2){
return null;
}
;

};
var post_entry = async function (url, entry) {
try{
const r_1 = (await fetch(url, ({"method": "POST", "body": JSON.stringify(entry)})));
const status_2 = r_1.status;
if (squint_core.truth_(r_1.ok)) {
return ({"outcome": "saved"})} else {
if ((((status_2 >= 400)) && ((status_2 < 500)))) {
return ({"outcome": "rejected", "reason": (await r_1.text())})} else {
if ("else") {
return ({"outcome": "unreachable"})} else {
return null}}};
}
catch(__3){
return ({"outcome": "unreachable"});
}
;

};
var get_answers = async function (url) {
try{
const r_1 = (await fetch(url, ({"cache": "no-store"})));
if ((404 === r_1.status)) {
return ({"missing": true})} else {
if (squint_core.not(r_1.ok)) {
return null} else {
if ("else") {
const text_2 = (await r_1.text());
try{
return ({"answers": JSON.parse(text_2)});
}
catch(e_3){
return ({"error": `${"it isn't JSON: "}${e_3.message??''}`});
}
;
} else {
return null}}};
}
catch(__4){
return null;
}
;

};
var events = function (url, rev, p__84) {
const map___1_3 = p__84;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const page_5 = squint_core.get(map___1_4, "page");
const open_6 = squint_core.get(map___1_4, "open");
const error_7 = squint_core.get(map___1_4, "error");
const es_8 = (new EventSource(`${url??''}${"&rev="}${rev??''}`));
es_8.addEventListener("open", (function (_) {
return open_6();

}));
es_8.addEventListener("error", (function (_) {
return error_7();

}));
es_8.addEventListener("page", (function (e) {
return page_5(JSON.parse(e.data));

}));
return function () {
return es_8.close();

};

};
var page_rev = function () {
const G__85_1 = document.querySelector("meta[name=hc-rev]");
const G__85_2 = (((G__85_1 == null)) ? (null) : (G__85_1.getAttribute("content")));
if ((G__85_2 == null)) {
return null} else {
return parseInt(G__85_2, 10)};

};
var transport = function () {
const map___1_3 = page_context();
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const base_5 = squint_core.get(map___1_4, "base");
const session_6 = squint_core.get(map___1_4, "session");
const page_7 = squint_core.get(map___1_4, "page");
const q_8 = `${"?page="}${encodeURIComponent(page_7)??''}`;
return ({"load": (function () {
return get_json(`${base_5??''}${"/_decisions"}${q_8}`);

}), "send!": (function (entry) {
return post_entry(`${base_5??''}${"/_decisions"}`, entry);

}), "questions": (function () {
return get_json(`${base_5??''}${"/_questions"}${q_8}`);

}), "events": (function (rev, handlers) {
return events(`${base_5??''}${"/_events"}${q_8}`, rev, handlers);

}), "mode": "served", "page": page_7, "poll": (function () {
return get_json(`${base_5??''}${"/_rev"}${q_8}`);

}), "answers": (function () {
return get_answers(`${base_5??''}${"/"}${encodeURIComponent(page_7)??''}${".asks.json"}`);

}), "page-rev": page_rev(), "session": session_6});

};

export { page_context, get_json, post_entry, get_answers, events, page_rev, transport }
