import * as squint_core from '../squint-core.js';
import * as types from './types.mjs';
import * as path_dependent_DOT_types from './types.mjs';
var default_inputs = ({"single-choice": ({"entry": (function (_, answer) {
return answer;

}), "answer": (function (question, entry) {
return squint_core.some((new Set ([entry])), types.option_ids(question));

}), "hint": squint_core.constantly(null)}), "multi-choice": ({"entry": (function (_, answer) {
return squint_core.set(answer);

}), "answer": (function (p__229, entry) {
const map___1_3 = p__229;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const question_5 = map___1_4;
const min_6 = squint_core.get(map___1_4, "min", 1);
const max_7 = squint_core.get(map___1_4, "max");
if ((((entry == null)) || (squint_core.set_QMARK_(entry)))) {
const ticked_8 = squint_core.filterv((function (_PERCENT_1) {
return squint_core.contains_QMARK_(entry, _PERCENT_1);

}), types.option_ids(question_5));
if (squint_core.truth_(((squint_core._EQ_(squint_core.count(entry), squint_core.count(ticked_8))) && (((min_6 <= squint_core.count(ticked_8)) && (squint_core.count(ticked_8) <= ((squint_core.truth_(max_7)) ? (max_7) : (squint_core.count(ticked_8))))))))) {
return ticked_8;
};
};

}), "hint": (function (p__230) {
const map___9_11 = p__230;
const map___9_12 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___9_11))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___9_11))) ? (map___9_11) : (squint_core.seq_to_map_for_destructuring(map___9_11)))) : (map___9_11));
const min_13 = squint_core.get(map___9_12, "min", 1);
const max_14 = squint_core.get(map___9_12, "max");
const options_15 = squint_core.get(map___9_12, "options");
return `${"Pick "}${min_13??''}${" to "}${((squint_core.truth_(max_14)) ? (max_14) : (squint_core.count(options_15)))??''}${"."}`;

})}), "range": ({"entry": (function (_, answer) {
if ((answer == null)) {
return ""} else {
return types.plain_decimal(answer)};

}), "answer": (function (p__231, entry) {
const map___16_18 = p__231;
const map___16_19 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___16_18))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___16_18))) ? (map___16_18) : (squint_core.seq_to_map_for_destructuring(map___16_18)))) : (map___16_18));
const question_20 = map___16_19;
const min_21 = squint_core.get(map___16_19, "min");
const max_22 = squint_core.get(map___16_19, "max");
const temp__23314__auto___23 = squint_core.parse_double(entry);
if (squint_core.truth_(temp__23314__auto___23)) {
const n_24 = temp__23314__auto___23;
if (squint_core.truth_((() => {
const and_25_26 = ((min_21 <= n_24) && (n_24 <= max_22));
if (squint_core.truth_(and_25_26)) {
const and_27_28 = types.on_step_QMARK_(question_20, n_24);
if (squint_core.truth_(and_27_28)) {
return squint_core._EQ_(types.decimal_parts(entry), types.decimal_parts(`${n_24??''}`))} else {
return and_27_28};
} else {
return and_25_26};

})())) {
return n_24;
};
};

}), "hint": (function (p__232) {
const map___29_31 = p__232;
const map___29_32 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___29_31))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___29_31))) ? (map___29_31) : (squint_core.seq_to_map_for_destructuring(map___29_31)))) : (map___29_31));
const min_33 = squint_core.get(map___29_32, "min");
const max_34 = squint_core.get(map___29_32, "max");
const step_35 = squint_core.get(map___29_32, "step");
return `${"From "}${types.plain_decimal(min_33)??''}${" to "}${types.plain_decimal(max_34)??''}${((squint_core.truth_(((squint_core.truth_(step_35)) ? (!(1 === step_35)) : (step_35)))) ? (`${", in steps of "}${types.plain_decimal(step_35)??''}`) : (null))??''}${"."}`;

})}), "free-text": ({"entry": (function (_, answer) {
if (squint_core.truth_(answer)) {
return answer} else {
return ""};

}), "answer": (function (_, entry) {
if (squint_core.truth_(((squint_core.string_QMARK_(entry)) && (types.written_QMARK_(entry))))) {
return entry;
};

}), "hint": squint_core.constantly(null)})});

export { default_inputs }
