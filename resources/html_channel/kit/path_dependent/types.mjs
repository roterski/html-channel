import * as squint_core from '../squint-core.js';
import * as str from '../squint-string.js';
import * as clojure_DOT_string from '../squint-string.js';
var Options = ["vector", ({"min": 1}), ["map", ["id", "keyword"], ["label", ["ref", "path-dependent.structure/text"]]]];
var option_ids = function (question) {
return squint_core.mapv("id", squint_core.get(question, "options"));

};
var whole_QMARK_ = function (n) {
return (n === Math.floor(n));

};
var double_spacing = 2.220446049250313e-16;
var steps_lost_to_rounding = function (p__254, v) {
const map___1_3 = p__254;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const min_5 = squint_core.get(map___1_4, "min");
const step_6 = squint_core.get(map___1_4, "step");
if (squint_core.truth_((() => {
const and_7_8 = whole_QMARK_(min_5);
if (squint_core.truth_(and_7_8)) {
return whole_QMARK_(step_6)} else {
return and_7_8};

})())) {
return 1e-9} else {
return squint_core.max(1e-9, ((4 * double_spacing * squint_core.max(squint_core.abs(min_5), squint_core.abs(v))) / step_6))};

};
var on_step_QMARK_ = function (p__255, v) {
const map___1_3 = p__255;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const question_5 = map___1_4;
const min_6 = squint_core.get(map___1_4, "min");
const step_7 = squint_core.get(map___1_4, "step");
if ((step_7 == null)) {
return true} else {
const k_8 = ((v - min_6) / step_7);
return (squint_core.abs((k_8 - Math.round(squint_core.double$(k_8)))) < steps_lost_to_rounding(question_5, v));
};

};
var written_QMARK_ = function (text) {
return !(squint_core.re_find(/[^ \t\r\n]/, text) == null);

};
var default_registry = ({"single-choice": ({"question-keys": [["options", Options]], "answer-schema": (function (q) {
return squint_core.into(["enum"], option_ids(q));

}), "value-type": (function (q) {
return ["option", squint_core.get(q, "id")];

}), "ops": (new Set (["is", "in"]))}), "multi-choice": ({"question-keys": [["options", Options], ["min", ({"optional": true}), squint_core.nat_int_QMARK_], ["max", ({"optional": true}), squint_core.pos_int_QMARK_]], "answer-schema": (function (p__256) {
const map___1_3 = p__256;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const q_5 = map___1_4;
const min_6 = squint_core.get(map___1_4, "min", 1);
const max_7 = squint_core.get(map___1_4, "max");
const ids_8 = option_ids(q_5);
return ["and", ["vector", (() => {
const G__257_9 = ({"min": min_6});
if (squint_core.truth_(max_7)) {
return ({...G__257_9,["max"]:max_7})} else {
return G__257_9};

})(), squint_core.into(["enum"], ids_8)], ["fn", ({"error/message": "options must be distinct and in the question's order"}), (function (v) {
return squint_core._EQ_(v, squint_core.filterv(squint_core.set(v), ids_8));

})]];

}), "value-type": (function (q) {
return ["options", squint_core.get(q, "id")];

}), "ops": (new Set (["contains-any", "contains-all", "contains-none"])), "invariants": [["multi-choice :min must not exceed :max", (function (p__258) {
const map___10_12 = p__258;
const map___10_13 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___10_12))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___10_12))) ? (map___10_12) : (squint_core.seq_to_map_for_destructuring(map___10_12)))) : (map___10_12));
const min_14 = squint_core.get(map___10_13, "min", 1);
const max_15 = squint_core.get(map___10_13, "max");
if ((max_15 == null)) {
return true} else {
return (min_14 <= max_15)};

})], ["multi-choice :min must not exceed the number of options", (function (p__259) {
const map___16_18 = p__259;
const map___16_19 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___16_18))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___16_18))) ? (map___16_18) : (squint_core.seq_to_map_for_destructuring(map___16_18)))) : (map___16_18));
const min_20 = squint_core.get(map___16_19, "min", 1);
const options_21 = squint_core.get(map___16_19, "options");
return (min_20 <= squint_core.count(options_21));

})]]}), "range": ({"question-keys": [["min", squint_core.number_QMARK_], ["max", squint_core.number_QMARK_], ["step", ({"optional": true}), ["and", squint_core.number_QMARK_, squint_core.pos_QMARK_]]], "answer-schema": (function (p__260) {
const map___22_24 = p__260;
const map___22_25 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___22_24))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___22_24))) ? (map___22_24) : (squint_core.seq_to_map_for_destructuring(map___22_24)))) : (map___22_24));
const q_26 = map___22_25;
const min_27 = squint_core.get(map___22_25, "min");
const max_28 = squint_core.get(map___22_25, "max");
return ["and", squint_core.number_QMARK_, [">=", min_27], ["<=", max_28], ["fn", ({"error/message": "must be min plus a whole number of steps"}), squint_core.partial(on_step_QMARK_, q_26)]];

}), "value-type": squint_core.constantly("number"), "ops": (new Set ([])), "invariants": [["range :min must not exceed :max", (function (p__261) {
const map___29_31 = p__261;
const map___29_32 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___29_31))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___29_31))) ? (map___29_31) : (squint_core.seq_to_map_for_destructuring(map___29_31)))) : (map___29_31));
const min_33 = squint_core.get(map___29_32, "min");
const max_34 = squint_core.get(map___29_32, "max");
return (min_33 <= max_34);

})]]}), "free-text": ({"question-keys": [], "answer-schema": squint_core.constantly(["and", "string", ["fn", ({"error/message": "must not be blank"}), written_QMARK_]]), "value-type": squint_core.constantly("string"), "ops": (new Set ([]))})});
var answer_schema = function (registry, question) {
return squint_core.get_in(registry, [squint_core.get(question, "type"), "answer-schema"])(question);

};
var value_type = function (registry, question) {
return squint_core.get_in(registry, [squint_core.get(question, "type"), "value-type"])(question);

};
var option_label = function (question, id) {
return squint_core.some((function (_PERCENT_1) {
if (squint_core._EQ_(id, squint_core.get(_PERCENT_1, "id"))) {
return squint_core.get(_PERCENT_1, "label");
};

}), squint_core.get(question, "options"));

};
var decimal_parts = function (text) {
const temp__23314__auto___1 = squint_core.re_matches(/([+-]?)(\d*)\.?(\d*)(?:[eE]([+-]?\d+))?/, text);
if (squint_core.truth_(temp__23314__auto___1)) {
const vec___2_5 = temp__23314__auto___1;
const __6 = squint_core.nth(vec___2_5, 0, null);
const sign_7 = squint_core.nth(vec___2_5, 1, null);
const whole_8 = squint_core.nth(vec___2_5, 2, null);
const fraction_9 = squint_core.nth(vec___2_5, 3, null);
const exponent_10 = squint_core.nth(vec___2_5, 4, null);
const digits_11 = str.replace(`${whole_8??''}${fraction_9??''}`, /^0+/, "");
const significant_12 = str.replace(digits_11, /0+$/, "");
if (squint_core._EQ_("", significant_12)) {
return [false, "", 0]} else {
const temp__23314__auto___13 = squint_core.parse_long(((squint_core.truth_(exponent_10)) ? (exponent_10) : ("0")));
if (squint_core.truth_(temp__23314__auto___13)) {
const power_14 = temp__23314__auto___13;
return [("-" === sign_7), significant_12, (power_14 + (-(squint_core.count(fraction_9))) + (squint_core.count(digits_11) - squint_core.count(significant_12)))];
};
};
};

};
var plain_decimal = function (n) {
const written_1 = `${n??''}`;
const temp__23255__auto___2 = decimal_parts(written_1);
if (squint_core.truth_(temp__23255__auto___2)) {
const vec___3_6 = temp__23255__auto___2;
const negative_QMARK__7 = squint_core.nth(vec___3_6, 0, null);
const digits_8 = squint_core.nth(vec___3_6, 1, null);
const exponent_9 = squint_core.nth(vec___3_6, 2, null);
const zeros_10 = (function (how_many) {
return squint_core.apply(squint_core.str, squint_core.repeat(how_many, "0"));

});
const before_point_11 = (squint_core.count(digits_8) + exponent_9);
return `${((squint_core.truth_(negative_QMARK__7)) ? ("-") : (""))??''}${((squint_core._EQ_("", digits_8)) ? ("0") : ((((0 <= exponent_9)) ? (`${digits_8??''}${zeros_10(exponent_9)??''}`) : ((((0 < before_point_11)) ? (`${squint_core.subs(digits_8, 0, before_point_11)}${"."}${squint_core.subs(digits_8, before_point_11)}`) : ((("else") ? (`${"0."}${zeros_10((-(before_point_11)))??''}${digits_8??''}`) : (null))))))))??''}`;
} else {
return written_1};

};
var render = function (registry, question_by_id, t, value) {
if (("number" === t)) {
return plain_decimal(value)} else {
if (("string" === t)) {
return value} else {
if (("boolean" === t)) {
return `${value??''}`} else {
if ("else") {
const vec___1_4 = t;
const k_5 = squint_core.nth(vec___1_4, 0, null);
const q_6 = squint_core.nth(vec___1_4, 1, null);
const question_7 = question_by_id(q_6);
const G__262_8 = k_5;
switch (G__262_8) {case "option":
return option_label(question_7, value);

break;
case "options":
return str.join(", ", squint_core.map((function (_PERCENT_1) {
return option_label(question_7, _PERCENT_1);

}), value));

break;
default:
return squint_core.get_in(registry, [k_5, "render"])(question_7, value)};
} else {
return null}}}};

};

export { option_ids, plain_decimal, written_QMARK_, on_step_QMARK_, decimal_parts, value_type, render, default_registry, answer_schema, Options }
