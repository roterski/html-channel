import * as squint_core from '../squint-core.js';
import * as ops from './ops.mjs';
import * as path_dependent_DOT_ops from './ops.mjs';
import * as template from './template.mjs';
import * as path_dependent_DOT_template from './template.mjs';
import * as types from './types.mjs';
import * as path_dependent_DOT_types from './types.mjs';
var arg_reader = function (compile_expr, kind, a) {
const G__186_1 = kind;
switch (G__186_1) {case "question":
return function (effective, _) {
return squint_core.get(effective, a);

};

break;
case "derived":
return function (_, derived_value) {
return derived_value(a);

};

break;
case "expr":
return compile_expr(a);

break;
default:
return function (_, __3) {
return a;

}};

};
var compile_expr = function (expr) {
if (((squint_core.number_QMARK_(expr)) || (squint_core.string_QMARK_(expr)))) {
return function (_, __1) {
return expr;

}} else {
const vec___2_7 = expr;
const seq___3_8 = squint_core.seq(vec___2_7);
const first___4_9 = squint_core.first(seq___3_8);
const seq___3_10 = squint_core.next(seq___3_8);
const op_11 = first___4_9;
const args_12 = seq___3_10;
const map___5_13 = squint_core.get(ops.table, op_11);
const map___5_14 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___5_13))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___5_13))) ? (map___5_13) : (squint_core.seq_to_map_for_destructuring(map___5_13)))) : (map___5_13));
const row_15 = map___5_14;
const missing_16 = squint_core.get(map___5_14, "missing");
const compute_17 = squint_core.get(map___5_14, "eval");
const readers_18 = squint_core.vec(squint_core.map_indexed((function (i, a) {
return arg_reader(compile_expr, ops.arg_kind_at(row_15, i), a);

}), args_12));
const propagate_QMARK__19 = ("propagate" === missing_16);
const G__187_20 = squint_core.count(readers_18);
switch (G__187_20) {case 1:
const vec___22_25 = readers_18;
const r0_26 = squint_core.nth(vec___22_25, 0, null);
return function (e, d) {
const x0_27 = r0_26(e, d);
if (squint_core.truth_(((propagate_QMARK__19) ? ((x0_27 == null)) : (propagate_QMARK__19)))) {
return null} else {
return compute_17(x0_27);
};

};

break;
case 2:
const vec___28_31 = readers_18;
const r0_32 = squint_core.nth(vec___28_31, 0, null);
const r1_33 = squint_core.nth(vec___28_31, 1, null);
return function (e, d) {
const x0_34 = r0_32(e, d);
const x1_35 = r1_33(e, d);
if (squint_core.truth_(((propagate_QMARK__19) ? ((((x0_34 == null)) || ((x1_35 == null)))) : (propagate_QMARK__19)))) {
return null} else {
return compute_17(x0_34, x1_35);
};

};

break;
case 3:
const vec___36_39 = readers_18;
const r0_40 = squint_core.nth(vec___36_39, 0, null);
const r1_41 = squint_core.nth(vec___36_39, 1, null);
const r2_42 = squint_core.nth(vec___36_39, 2, null);
return function (e, d) {
const x0_43 = r0_40(e, d);
const x1_44 = r1_41(e, d);
const x2_45 = r2_42(e, d);
if (squint_core.truth_(((propagate_QMARK__19) ? ((((x0_43 == null)) || ((((x1_44 == null)) || ((x2_45 == null)))))) : (propagate_QMARK__19)))) {
return null} else {
return compute_17(x0_43, x1_44, x2_45);
};

};

break;
default:
return function (e, d) {
const xs_46 = squint_core.mapv((function (_PERCENT_1) {
return _PERCENT_1(e, d);

}), readers_18);
if (squint_core.truth_(((propagate_QMARK__19) ? (squint_core.some(squint_core.nil_QMARK_, xs_46)) : (propagate_QMARK__19)))) {
return null} else {
return squint_core.apply(compute_17, xs_46);
};

}};
};

};
var compile_variant = function (structure, test, text) {
return ({"test": ((!(test == null)) ? (compile_expr(test)) : (null)), "text": text, "placeholders": squint_core.mapv((function (name) {
const expr_1 = template.placeholder_expr(structure, name);
return ({"name": name, "expr": expr_1, "read": compile_expr(expr_1), "literals": template.option_literals(structure, expr_1)});

}), template.placeholders(text))});

};
var compile_text = function (structure, text) {
return squint_core.mapv((function (p__188) {
const vec___1_4 = p__188;
const test_5 = squint_core.nth(vec___1_4, 0, null);
const s_6 = squint_core.nth(vec___1_4, 1, null);
return compile_variant(structure, test_5, s_6);

}), template.variants(text));

};
var changing_labels = function (structure, p__189) {
const map___1_3 = p__189;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const id_5 = squint_core.get(map___1_4, "id");
const options_6 = squint_core.get(map___1_4, "options");
return squint_core.into(({}), squint_core.lazy((function* () {
for (let G__7 of squint_core.iterable(options_6)) {
const o_8 = G__7;
if (squint_core.truth_(template.changing_QMARK_(squint_core.get(o_8, "label")))) {
yield [[id_5, squint_core.get(o_8, "id")], compile_text(structure, squint_core.get(o_8, "label"))];}
}
return null;

})));

};
var compile_question = function (structure, p__190) {
const map___1_3 = p__190;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const question_5 = map___1_4;
const guard_6 = squint_core.get(map___1_4, "when");
const text_7 = squint_core.get(map___1_4, "text");
const labels_8 = squint_core.vec(squint_core.keys(changing_labels(structure, question_5)));
return ({"question": question_5, "guard": (() => {
const G__191_9 = guard_6;
if ((G__191_9 == null)) {
return null} else {
return compile_expr(G__191_9)};

})(), "variants": compile_text(structure, text_7), "labels": labels_8, "changing?": (() => {
const or_10_11 = template.changing_QMARK_(text_7);
if (squint_core.truth_(or_10_11)) {
return or_10_11} else {
return squint_core.boolean$(squint_core.seq(labels_8))};

})()});

};
var compile_structure = function (structure) {
return ({"derive": squint_core.update_vals(squint_core.get(structure, "derive", ({})), compile_expr), "questions": squint_core.mapv(squint_core.partial(compile_question, structure), squint_core.get(structure, "questions")), "labels": squint_core.into(({}), squint_core.map(squint_core.partial(changing_labels, structure)), squint_core.get(structure, "questions"))});

};
var last_compiled = squint_core.atom(null);
var compiled = function (structure) {
const vec___1_4 = squint_core.deref(last_compiled);
const s_5 = squint_core.nth(vec___1_4, 0, null);
const c_6 = squint_core.nth(vec___1_4, 1, null);
if ((s_5 === structure)) {
return c_6} else {
const c_7 = compile_structure(structure);
squint_core.reset_BANG_(last_compiled, [structure, c_7]);
return c_7;
};

};
var no_derived_values = (function (name) {
throw squint_core.ex_info("no derived values", ({"name": name}));

});
var derived_reader = function (compiled_derive, effective) {
if (squint_core.empty_QMARK_(compiled_derive)) {
return no_derived_values} else {
const cache_1 = squint_core.volatile_BANG_(({}));
return function derived_value (name) {
const temp__23255__auto___2 = squint_core.find(squint_core.deref(cache_1), name);
if (squint_core.truth_(temp__23255__auto___2)) {
const vec___3_6 = temp__23255__auto___2;
const __7 = squint_core.nth(vec___3_6, 0, null);
const v_8 = squint_core.nth(vec___3_6, 1, null);
return v_8;
} else {
const v_9 = squint_core.get(compiled_derive, name)(effective, derived_value);
squint_core.vreset_BANG_(cache_1, squint_core.assoc(squint_core.deref(cache_1), name, v_9));
return v_9;
};

};
};

};
var evaluate = function (structure, effective, expr) {
return compile_expr(expr)(effective, derived_reader(squint_core.get(compiled(structure), "derive"), effective));

};
var present_QMARK_ = function (v) {
if (!(v == null)) {
return !((squint_core.coll_QMARK_(v)) && (squint_core.empty_QMARK_(v)))} else {
return false};

};
var complete_variant = function (labels, variants, effective, derived_value) {
const temp__23314__auto___1 = squint_core.some((function (p__192) {
const map___2_4 = p__192;
const map___2_5 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___2_4))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___2_4))) ? (map___2_4) : (squint_core.seq_to_map_for_destructuring(map___2_4)))) : (map___2_4));
const v_6 = map___2_5;
const test_7 = squint_core.get(map___2_5, "test");
if ((((test_7 == null)) || (squint_core.true_QMARK_(test_7(effective, derived_value))))) {
return v_6;
};

}), variants);
if (squint_core.truth_(temp__23314__auto___1)) {
const v_8 = temp__23314__auto___1;
if (squint_core.every_QMARK_((function (p__193) {
const map___9_11 = p__193;
const map___9_12 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___9_11))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___9_11))) ? (map___9_11) : (squint_core.seq_to_map_for_destructuring(map___9_11)))) : (map___9_11));
const read_13 = squint_core.get(map___9_12, "read");
const literals_14 = squint_core.get(map___9_12, "literals");
const value_15 = read_13(effective, derived_value);
const and_16_17 = present_QMARK_(value_15);
if (squint_core.truth_(and_16_17)) {
return squint_core.every_QMARK_((function (p__194) {
const vec___18_21 = p__194;
const __22 = squint_core.nth(vec___18_21, 0, null);
const option_23 = squint_core.nth(vec___18_21, 1, null);
const literal_24 = vec___18_21;
if (!squint_core._EQ_(option_23, value_15)) {
return true} else {
if (!squint_core.contains_QMARK_(labels, literal_24)) {
return true} else {
return complete_variant(labels, squint_core.get(labels, literal_24), effective, derived_value)}};

}), literals_14)} else {
return and_16_17};

}), squint_core.get(v_8, "placeholders"))) {
return v_8;
};
};

};
var shown_variant = function (all_labels, p__195, effective, derived_value) {
const map___1_3 = p__195;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const guard_5 = squint_core.get(map___1_4, "guard");
const variants_6 = squint_core.get(map___1_4, "variants");
const labels_7 = squint_core.get(map___1_4, "labels");
if ((((guard_5 == null)) || (squint_core.true_QMARK_(guard_5(effective, derived_value))))) {
const temp__23314__auto___8 = complete_variant(all_labels, variants_6, effective, derived_value);
if (squint_core.truth_(temp__23314__auto___8)) {
const v_9 = temp__23314__auto___8;
if (squint_core.every_QMARK_((function (_PERCENT_1) {
return complete_variant(all_labels, squint_core.get(all_labels, _PERCENT_1), effective, derived_value);

}), labels_7)) {
return v_9;
};
};
};

};
var walk = function (p__196, answers, stop_id, stands_QMARK_) {
const map___1_3 = p__196;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const derive_5 = squint_core.get(map___1_4, "derive");
const questions_6 = squint_core.get(map___1_4, "questions");
const labels_7 = squint_core.get(map___1_4, "labels");
return squint_core.reduce((function (acc, p__197) {
const map___8_10 = p__197;
const map___8_11 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___8_10))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___8_10))) ? (map___8_10) : (squint_core.seq_to_map_for_destructuring(map___8_10)))) : (map___8_10));
const cq_12 = map___8_11;
const question_13 = squint_core.get(map___8_11, "question");
const id_14 = squint_core.get(question_13, "id");
const effective_15 = squint_core.get(acc, "effective");
if (squint_core._EQ_(id_14, stop_id)) {
return squint_core.reduced(acc)} else {
if ((shown_variant(labels_7, cq_12, effective_15, derived_reader(derive_5, effective_15)) == null)) {
return acc} else {
if ("else") {
const answered_QMARK__16 = ((squint_core.contains_QMARK_(answers, id_14)) && (stands_QMARK_(cq_12, effective_15)));
const G__198_17 = squint_core.update(acc, "applicable", squint_core.conj, id_14);
const G__198_18 = ((squint_core.truth_(answered_QMARK__16)) ? (squint_core.assoc_in(G__198_17, ["effective", id_14], squint_core.get(answers, id_14))) : (G__198_17));
if (((("end" === squint_core.get(acc, "next"))) && (squint_core.not(answered_QMARK__16)))) {
return squint_core.assoc(G__198_18, "next", id_14)} else {
return G__198_18};
} else {
return null}}};

}), ({"applicable": [], "effective": ({}), "next": "end"}), questions_6);

};
var every_answer_stands = squint_core.constantly(true);
var path = function (structure, answers) {
const map___1_3 = walk(compiled(structure), answers, null, every_answer_stands);
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const walked_5 = map___1_4;
const effective_6 = squint_core.get(map___1_4, "effective");
return squint_core.assoc(walked_5, "moot", squint_core.into((new Set ([])), squint_core.remove((function (_PERCENT_1) {
return squint_core.contains_QMARK_(effective_6, _PERCENT_1);

})), squint_core.keys(answers)));

};
var next_question = function (structure, answers) {
const id_1 = squint_core.get(path(structure, answers), "next");
if (("end" === id_1)) {
return "end"} else {
return squint_core.some((function (_PERCENT_1) {
if (squint_core._EQ_(id_1, squint_core.get(_PERCENT_1, "id"))) {
return _PERCENT_1;
};

}), squint_core.get(structure, "questions"))};

};
var wording_reader = function (registry, structure, p__199) {
const map___1_3 = p__199;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const derive_5 = squint_core.get(map___1_4, "derive");
const labels_6 = squint_core.get(map___1_4, "labels");
const question_by_id_7 = squint_core.into(({}), squint_core.map(squint_core.juxt("id", squint_core.identity)), squint_core.get(structure, "questions"));
const type_of_8 = ops.typer((function (_PERCENT_1) {
return types.value_type(registry, squint_core.get(question_by_id_7, _PERCENT_1));

}), structure);
return function (p__200, effective) {
const map___9_11 = p__200;
const map___9_12 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___9_11))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___9_11))) ? (map___9_11) : (squint_core.seq_to_map_for_destructuring(map___9_11)))) : (map___9_11));
const cq_13 = map___9_12;
const question_14 = squint_core.get(map___9_12, "question");
const derived_value_15 = derived_reader(derive_5, effective);
const fill_16 = (function (p__201) {
const map___19_21 = p__201;
const map___19_22 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___19_21))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___19_21))) ? (map___19_21) : (squint_core.seq_to_map_for_destructuring(map___19_21)))) : (map___19_21));
const text_23 = squint_core.get(map___19_22, "text");
const placeholders_24 = squint_core.get(map___19_22, "placeholders");
const by_name_25 = squint_core.into(({}), squint_core.map(squint_core.juxt("name", squint_core.identity)), placeholders_24);
return template.fill(text_23, (function (name) {
const map___26_28 = squint_core.get(by_name_25, name);
const map___26_29 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___26_28))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___26_28))) ? (map___26_28) : (squint_core.seq_to_map_for_destructuring(map___26_28)))) : (map___26_28));
const expr_30 = squint_core.get(map___26_29, "expr");
const read_31 = squint_core.get(map___26_29, "read");
return show_18(squint_core.get(type_of_8(expr_30), "type"), read_31(effective, derived_value_15));

}));

});
const complete_option_17 = (function (question_id, option) {
return ({"id": squint_core.get(option, "id"), "label": (() => {
const temp__23255__auto___32 = squint_core.get(labels_6, [question_id, squint_core.get(option, "id")]);
if (squint_core.truth_(temp__23255__auto___32)) {
const variants_33 = temp__23255__auto___32;
return fill_16(complete_variant(labels_6, variants_33, effective, derived_value_15));
} else {
return squint_core.get(option, "label")};

})()});

});
const show_18 = (function (t, value) {
const quoted_QMARK__34 = ((squint_core.truth_(((squint_core.vector_QMARK_(t)) && (squint_core.get((new Set (["option", "options"])), squint_core.first(t)))))) ? (squint_core.comp(squint_core.set(((squint_core.coll_QMARK_(value)) ? (value) : ([value]))), "id")) : (squint_core.constantly(true)));
return types.render(registry, (function (q) {
const question_35 = squint_core.get(question_by_id_7, q);
const G__202_36 = question_35;
if (squint_core.truth_(squint_core.get(question_35, "options"))) {
return squint_core.update(G__202_36, "options", (function (_PERCENT_1) {
return squint_core.into([], squint_core.comp(squint_core.filter(quoted_QMARK__34), squint_core.map(squint_core.partial(complete_option_17, q))), _PERCENT_1);

}))} else {
return G__202_36};

}), t, value);

});
const temp__23314__auto___37 = shown_variant(labels_6, cq_13, effective, derived_value_15);
if (squint_core.truth_(temp__23314__auto___37)) {
const variant_38 = temp__23314__auto___37;
return ({"text": fill_16(variant_38), "options": squint_core.mapv(squint_core.partial(complete_option_17, squint_core.get(question_14, "id")), squint_core.get(question_14, "options"))});
};

};

};
var wording = /* @__PURE__ */ (() => {
let f203_1 = null;
const impl206_2 = (function (structure, answers, id) {
return wording(types.default_registry, structure, answers, id);

});
const impl207_3 = (function (registry, structure, answers, id) {
const map___4_6 = compiled(structure);
const map___4_7 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___4_6))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___4_6))) ? (map___4_6) : (squint_core.seq_to_map_for_destructuring(map___4_6)))) : (map___4_6));
const c_8 = map___4_7;
const questions_9 = squint_core.get(map___4_7, "questions");
const temp__23314__auto___10 = squint_core.some((function (_PERCENT_1) {
if (squint_core._EQ_(id, squint_core.get(squint_core.get(_PERCENT_1, "question"), "id"))) {
return _PERCENT_1;
};

}), questions_9);
if (squint_core.truth_(temp__23314__auto___10)) {
const cq_11 = temp__23314__auto___10;
return wording_reader(registry, structure, c_8)(cq_11, squint_core.get(walk(c_8, answers, id, every_answer_stands), "effective"));
};

});
f203_1 = (function (...args204) {
const self208_12 = this;
const G__209_13 = args204.length;
switch (G__209_13) {case 3:
return impl206_2.call(self208_12, args204[0], args204[1], args204[2]);

break;
case 4:
return impl207_3.call(self208_12, args204[0], args204[1], args204[2], args204[3]);

break;
default:
throw (new Error(`${"Invalid arity: "}${args204.length??''}`))};

});
return f203_1;

})();
var standing_answers = function (registry, structure, answers, wordings) {
const c_3 = compiled(structure);
const wording_of_4 = wording_reader(registry, structure, c_3);
const stands_QMARK__5 = (function (p__210, effective) {
const map___6_8 = p__210;
const map___6_9 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___6_8))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___6_8))) ? (map___6_8) : (squint_core.seq_to_map_for_destructuring(map___6_8)))) : (map___6_8));
const cq_10 = map___6_9;
const question_11 = squint_core.get(map___6_9, "question");
const changing_QMARK__12 = squint_core.get(map___6_9, "changing?");
if (squint_core.not(changing_QMARK__12)) {
return true} else {
return squint_core._EQ_(squint_core.get(wordings, squint_core.get(question_11, "id")), wording_of_4(cq_10, effective))};

});
const map___1_13 = walk(c_3, answers, null, stands_QMARK__5);
const map___1_14 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_13))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_13))) ? (map___1_13) : (squint_core.seq_to_map_for_destructuring(map___1_13)))) : (map___1_13));
const applicable_15 = squint_core.get(map___1_14, "applicable");
const effective_16 = squint_core.get(map___1_14, "effective");
return squint_core.reduce((function (standing, id) {
if (squint_core.contains_QMARK_(effective_16, id)) {
return standing} else {
return squint_core.dissoc(standing, id)};

}), answers, applicable_15);

};
var question_text = /* @__PURE__ */ (() => {
let f211_1 = null;
const impl214_2 = (function (structure, answers, id) {
return question_text(types.default_registry, structure, answers, id);

});
const impl215_3 = (function (registry, structure, answers, id) {
return squint_core.get(wording(registry, structure, answers, id), "text");

});
f211_1 = (function (...args212) {
const self216_4 = this;
const G__217_5 = args212.length;
switch (G__217_5) {case 3:
return impl214_2.call(self216_4, args212[0], args212[1], args212[2]);

break;
case 4:
return impl215_3.call(self216_4, args212[0], args212[1], args212[2], args212[3]);

break;
default:
throw (new Error(`${"Invalid arity: "}${args212.length??''}`))};

});
return f211_1;

})();
var options = /* @__PURE__ */ (() => {
let f218_1 = null;
const impl221_2 = (function (structure, answers, id) {
return options(types.default_registry, structure, answers, id);

});
const impl222_3 = (function (registry, structure, answers, id) {
return squint_core.get(wording(registry, structure, answers, id), "options");

});
f218_1 = (function (...args219) {
const self223_4 = this;
const G__224_5 = args219.length;
switch (G__224_5) {case 3:
return impl221_2.call(self223_4, args219[0], args219[1], args219[2]);

break;
case 4:
return impl222_3.call(self223_4, args219[0], args219[1], args219[2], args219[3]);

break;
default:
throw (new Error(`${"Invalid arity: "}${args219.length??''}`))};

});
return f218_1;

})();

export { evaluate, path, next_question, wording, standing_answers, question_text, options }
