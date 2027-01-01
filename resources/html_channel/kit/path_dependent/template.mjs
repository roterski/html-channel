import * as squint_core from '../squint-core.js';
import * as str from '../squint-string.js';
import * as clojure_DOT_string from '../squint-string.js';
var placeholder = /\{\{\s*([^{}\s]+)\s*\}\}/;
var placeholders = function (s) {
return squint_core.mapv(squint_core.comp(squint_core.keyword, squint_core.second), squint_core.re_seq(placeholder, s));

};
var fill = function (s, text_of) {
return str.replace(s, placeholder, (function (m) {
return text_of(squint_core.keyword(squint_core.second(squint_core.re_find(placeholder, ((squint_core.string_QMARK_(m)) ? (m) : (squint_core.first(m)))))));

}));

};
var variants = function (text) {
if (squint_core.string_QMARK_(text)) {
return [[null, text]]} else {
return squint_core.mapv((function (p__252) {
const vec___1_4 = p__252;
const c_5 = squint_core.nth(vec___1_4, 0, null);
const s_6 = squint_core.nth(vec___1_4, 1, null);
return [((("else" === c_5)) ? (null) : (c_5)), s_6];

}), squint_core.partition(2, squint_core.rest(text)))};

};
var placeholder_expr = function (structure, name) {
if (squint_core.contains_QMARK_(squint_core.get(structure, "derive"), name)) {
return ["value", name]} else {
return ["answer", name]};

};
var changing_QMARK_ = function (text) {
if (!squint_core.string_QMARK_(text)) {
return true} else {
return squint_core.boolean$(squint_core.seq(placeholders(text)))};

};
var option_literals = function (structure, expr) {
if (!squint_core.vector_QMARK_(expr)) {
return (new Set ([]))} else {
const vec___1_4 = expr;
const op_5 = squint_core.nth(vec___1_4, 0, null);
const a_6 = squint_core.nth(vec___1_4, 1, null);
const b_7 = squint_core.nth(vec___1_4, 2, null);
const c_8 = squint_core.nth(vec___1_4, 3, null);
const G__253_9 = op_5;
switch (G__253_9) {case "option":
return (new Set ([[a_6, b_7]]));

break;
case "value":
return option_literals(structure, squint_core.get_in(structure, ["derive", a_6]));

break;
case "if":
return squint_core.into(option_literals(structure, b_7), option_literals(structure, c_8));

break;
default:
return (new Set ([]))};
};

};

export { placeholders, fill, variants, placeholder_expr, changing_QMARK_, option_literals }
