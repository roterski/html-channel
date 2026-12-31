import * as squint_core from '../squint-core.js';
import * as set from '../squint-set.js';
import * as clojure_DOT_set from '../squint-set.js';
import * as walk from '../squint-walk.js';
import * as clojure_DOT_walk from '../squint-walk.js';
var comparators = (new Set (["<", "<=", ">", ">=", "=", "not="]));
var arg_kinds = ({"question": "a question id; resolves to its effective answer", "derived": "a derived-value name; resolves to its value", "expr": "an expression; resolves to its value", "question-ref": "a question id, literal; names the question without reading its answer, typed [:question q]", "option": "an option id, literal", "option-set": "a set of option ids, literal", "comparator": "one of `comparators`, literal", "index": "a non-negative integer, literal"});
var compare_values = function (op, a, b) {
const same_QMARK__1 = ((((squint_core.number_QMARK_(a)) && (squint_core.number_QMARK_(b)))) ? ((a === b)) : (squint_core._EQ_(a, b)));
const G__233_2 = op;
switch (G__233_2) {case "<":
return (a < b);

break;
case "<=":
return (a <= b);

break;
case ">":
return (a > b);

break;
case ">=":
return (a >= b);

break;
case "=":
return same_QMARK__1;

break;
case "not=":
return squint_core.not(same_QMARK__1);

break;
default:
throw (new Error(`${"No matching clause: "}${G__233_2??''}`))};

};
var kleene_and = function (vs) {
if (squint_core.truth_(squint_core.some(squint_core.false_QMARK_, vs))) {
return false} else {
if (squint_core.truth_(squint_core.some(squint_core.nil_QMARK_, vs))) {
return null} else {
if ("else") {
return true} else {
return null}}};

};
var kleene_or = function (vs) {
if (squint_core.truth_(squint_core.some(squint_core.true_QMARK_, vs))) {
return true} else {
if (squint_core.truth_(squint_core.some(squint_core.nil_QMARK_, vs))) {
return null} else {
if ("else") {
return false} else {
return null}}};

};
var table = ({"answered?": ({"args": ["question"], "missing": "total", "eval": squint_core.some_QMARK_, "sig": [["?t"], "boolean"], "doc": "the question has an effective answer; never unknown"}), "is": ({"args": ["question", "option"], "missing": "propagate", "per-type": true, "eval": (function (a, o) {
return squint_core._EQ_(a, o);

}), "sig": [[["option", "?q"], "_"], "boolean"], "doc": "the answer is the option; unknown when missing"}), "if": ({"args": ["expr", "expr", "expr"], "missing": "kleene", "eval": (function (c, a, b) {
const G__234_1 = c;
if ((true === G__234_1)) {
return a} else {
if ((false === G__234_1)) {
return b} else {
if ("else") {
return null} else {
return null}}};

}), "sig": [["boolean", "?t", "?t"], "?t"], "doc": "the second value when the first is true, the third when false; missing when the first is unknown"}), "cmp": ({"args": ["comparator", "expr", "expr"], "missing": "propagate", "eval": compare_values, "sig": squint_core.list("doto", ({}), squint_core.list("clojure.core/unchecked-set", (new Set (["<", "<=", ">", ">="])), [["_", "number", "number"], "boolean"]), squint_core.list("clojure.core/unchecked-set", (new Set (["=", "not="])), [["_", "?t", "?t"], "boolean"])), "doc": "compares two values; ordering needs numbers, equality the same type; unknown when either is missing"}), "-": ({"args": ["expr", "expr"], "missing": "propagate", "eval": squint_core._, "sig": [["number", "number"], "number"], "doc": "difference; missing when either is"}), "value": ({"args": ["derived"], "missing": "propagate", "eval": squint_core.identity, "sig": [["?t"], "?t"], "doc": "the derived value; nil when missing"}), "or": ({"args": ["expr"], "variadic": true, "missing": "kleene", "eval": /* @__PURE__ */ (() => {
const impl237_2 = (function (vs) {
return kleene_or(vs);

});
const f235 = (function (...rest236) {
const self__23546__auto___3 = this;
return impl237_2.call(self__23546__auto___3, (((rest236.length === 0)) ? (null) : (rest236)));

});
(f235["squint$lang$variadic"] = impl237_2);
return f235;

})(), "sig": [["boolean"], "boolean"], "doc": "true if any is true, else unknown if any is unknown, else false"}), "nth": ({"args": ["expr", "index"], "missing": "propagate", "eval": (function (v, i) {
return squint_core.nth(v, i, null);

}), "sig": [[["options", "?q"], "_"], ["option", "?q"]], "doc": "the option at a 0-based index; missing when the value is, or holds too few"}), "not": ({"args": ["expr"], "missing": "kleene", "eval": (function (v) {
if (!(v == null)) {
return squint_core.not(v);
};

}), "sig": [["boolean"], "boolean"], "doc": "negation; unknown stays unknown"}), "contains-all": ({"args": ["question", "option-set"], "missing": "propagate", "per-type": true, "eval": (function (a, os) {
return set.subset_QMARK_(os, squint_core.set(a));

}), "sig": [[["options", "?q"], "_"], "boolean"], "doc": "the answer holds every one of the options; unknown when missing"}), "option": ({"args": ["question-ref", "option"], "missing": "total", "eval": (function (_q, o) {
return o;

}), "sig": [[["question", "?q"], "_"], ["option", "?q"]], "doc": "option o of question q, as a value; never missing (checker 3.1: o is an option of q)"}), "contains-any": ({"args": ["question", "option-set"], "missing": "propagate", "per-type": true, "eval": (function (a, os) {
return squint_core.boolean$(squint_core.some(os, a));

}), "sig": [[["options", "?q"], "_"], "boolean"], "doc": "the answer holds at least one of the options; unknown when missing"}), "contains-none": ({"args": ["question", "option-set"], "missing": "propagate", "per-type": true, "eval": (function (a, os) {
return squint_core.not_any_QMARK_(os, a);

}), "sig": [[["options", "?q"], "_"], "boolean"], "doc": "the answer holds none of the options; unknown when missing"}), "+": ({"args": ["expr"], "variadic": true, "missing": "propagate", "eval": squint_core._PLUS_, "sig": [["number"], "number"], "doc": "sum; missing when any is"}), "missing?": ({"args": ["question"], "missing": "total", "eval": squint_core.nil_QMARK_, "sig": [["?t"], "boolean"], "doc": "the question has no effective answer; never unknown"}), "answer": ({"args": ["question"], "missing": "propagate", "eval": squint_core.identity, "sig": [["?t"], "?t"], "doc": "the question's effective answer; nil when missing"}), "count": ({"args": ["expr"], "missing": "propagate", "eval": squint_core.count, "sig": [[["options", "?q"]], "number"], "doc": "how many options a multi-choice value holds; missing when it is"}), "and": ({"args": ["expr"], "variadic": true, "missing": "kleene", "eval": /* @__PURE__ */ (() => {
const impl240_4 = (function (vs) {
return kleene_and(vs);

});
const f238 = (function (...rest239) {
const self__23546__auto___5 = this;
return impl240_4.call(self__23546__auto___5, (((rest239.length === 0)) ? (null) : (rest239)));

});
(f238["squint$lang$variadic"] = impl240_4);
return f238;

})(), "sig": [["boolean"], "boolean"], "doc": "false if any is false, else unknown if any is unknown, else true"}), "first": ({"args": ["expr"], "missing": "propagate", "eval": squint_core.first, "sig": [[["options", "?q"]], ["option", "?q"]], "doc": "the first option; missing when the value is missing or empty"}), "last": ({"args": ["expr"], "missing": "propagate", "eval": squint_core.peek, "sig": [[["options", "?q"]], ["option", "?q"]], "doc": "the last option; missing when the value is missing or empty"}), "in": ({"args": ["question", "option-set"], "missing": "propagate", "per-type": true, "eval": (function (a, os) {
return squint_core.contains_QMARK_(os, a);

}), "sig": [[["option", "?q"], "_"], "boolean"], "doc": "the answer is one of the options; unknown when missing"})});
var arg_kind_at = function (p__241, i) {
const map___1_3 = p__241;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const args_5 = squint_core.get(map___1_4, "args");
const variadic_6 = squint_core.get(map___1_4, "variadic");
if ((i < squint_core.count(args_5))) {
return squint_core.nth(args_5, i)} else {
if (squint_core.truth_(variadic_6)) {
return squint_core.peek(args_5)} else {
return null}};

};
var type_var_QMARK_ = function (x) {
if (squint_core.symbol_QMARK_(x)) {
return ("?" === squint_core.first(squint_core.name(x)))} else {
return false};

};
var same_type_QMARK_ = function (a, b) {
if (squint_core._EQ_(a, b)) {
return true} else {
if (squint_core.vector_QMARK_(a)) {
if (squint_core.vector_QMARK_(b)) {
if (squint_core._EQ_(squint_core.first(a), squint_core.first(b))) {
return squint_core.not(squint_core.get((new Set (["option", "options"])), squint_core.first(a)))} else {
return false}} else {
return false}} else {
return false}};

};
var match_type = function (bindings, pattern, t) {
if (("_" === pattern)) {
return bindings} else {
if (squint_core.truth_(type_var_QMARK_(pattern))) {
const temp__23255__auto___1 = squint_core.find(bindings, pattern);
if (squint_core.truth_(temp__23255__auto___1)) {
const vec___2_5 = temp__23255__auto___1;
const __6 = squint_core.nth(vec___2_5, 0, null);
const bound_7 = squint_core.nth(vec___2_5, 1, null);
if (squint_core.truth_(same_type_QMARK_(bound_7, t))) {
return bindings;
};
} else {
return squint_core.assoc(bindings, pattern, t)};
} else {
if (squint_core.vector_QMARK_(pattern)) {
if (((squint_core.vector_QMARK_(t)) && (squint_core._EQ_(squint_core.count(pattern), squint_core.count(t))))) {
return squint_core.reduce((function (b, p__242) {
const vec___8_11 = p__242;
const p_12 = squint_core.nth(vec___8_11, 0, null);
const x_13 = squint_core.nth(vec___8_11, 1, null);
const or_14_15 = match_type(b, p_12, x_13);
if (squint_core.truth_(or_14_15)) {
return or_14_15} else {
return squint_core.reduced(null)};

}), bindings, squint_core.map(squint_core.vector, pattern, t));
}} else {
if ("else") {
if (squint_core._EQ_(pattern, t)) {
return bindings;
}} else {
return null}}}};

};
var signature = function (p__243, args) {
const map___1_3 = p__243;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const sig_5 = squint_core.get(map___1_4, "sig");
if (squint_core.map_QMARK_(sig_5)) {
return squint_core.some((function (p__244) {
const vec___6_9 = p__244;
const comparators_10 = squint_core.nth(vec___6_9, 0, null);
const pair_11 = squint_core.nth(vec___6_9, 1, null);
if (squint_core.contains_QMARK_(comparators_10, squint_core.first(args))) {
return pair_11;
};

}), sig_5)} else {
return sig_5};

};
var pattern_at = function (p__245, patterns, i) {
const map___1_3 = p__245;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const variadic_5 = squint_core.get(map___1_4, "variadic");
if ((i < squint_core.count(patterns))) {
return squint_core.nth(patterns, i)} else {
if (squint_core.truth_(variadic_5)) {
return squint_core.peek(patterns);
}};

};
var typer = function (value_type_of, structure) {
const derived_1 = squint_core.volatile_BANG_(({}));
const derived_type_2 = (function (name) {
const temp__23255__auto___4 = squint_core.find(squint_core.deref(derived_1), name);
if (squint_core.truth_(temp__23255__auto___4)) {
const vec___5_8 = temp__23255__auto___4;
const __9 = squint_core.nth(vec___5_8, 0, null);
const t_10 = squint_core.nth(vec___5_8, 1, null);
return t_10;
} else {
const t_11 = squint_core.get(check_3(squint_core.get_in(structure, ["derive", name]), []), "type");
squint_core.vreset_BANG_(derived_1, squint_core.assoc(squint_core.deref(derived_1), name, t_11));
return t_11;
};

});
const check_3 = (function (expr, at) {
if (squint_core.number_QMARK_(expr)) {
return ({"type": "number", "errors": []})} else {
if (squint_core.string_QMARK_(expr)) {
return ({"type": "string", "errors": []})} else {
if ("else") {
const vec___12_21 = expr;
const seq___13_22 = squint_core.seq(vec___12_21);
const first___14_23 = squint_core.first(seq___13_22);
const seq___13_24 = squint_core.next(seq___13_22);
const op_25 = first___14_23;
const args_26 = seq___13_24;
const row_27 = squint_core.get(table, op_25);
const vec___15_28 = signature(row_27, args_26);
const patterns_29 = squint_core.nth(vec___15_28, 0, null);
const result_30 = squint_core.nth(vec___15_28, 1, null);
const typed_31 = squint_core.map_indexed((function (i, a) {
const G__246_32 = arg_kind_at(row_27, i);
switch (G__246_32) {case "question":
return ({"type": value_type_of(a), "errors": []});

break;
case "derived":
return ({"type": derived_type_2(a), "errors": []});

break;
case "question-ref":
return ({"type": ["question", a], "errors": []});

break;
case "expr":
return check_3(a, squint_core.conj(at, (i + 1)));

break;
};

}), args_26);
const inner_34 = squint_core.into([], squint_core.mapcat("errors"), typed_31);
const vec___18_35 = squint_core.reduce((function (p__247, p__248) {
const vec___36_44 = p__247;
const b_45 = squint_core.nth(vec___36_44, 0, null);
const errs_46 = squint_core.nth(vec___36_44, 1, null);
const vec___39_47 = p__248;
const i_48 = squint_core.nth(vec___39_47, 0, null);
const map___42_49 = squint_core.nth(vec___39_47, 1, null);
const map___42_50 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___42_49))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___42_49))) ? (map___42_49) : (squint_core.seq_to_map_for_destructuring(map___42_49)))) : (map___42_49));
const typed_arg_51 = map___42_50;
const t_52 = squint_core.get(map___42_50, "type");
const p_53 = pattern_at(row_27, patterns_29, i_48);
if ((((typed_arg_51 == null)) || ((t_52 == null)))) {
return [b_45, errs_46]} else {
if (squint_core.truth_(match_type(b_45, p_53, t_52))) {
return [match_type(b_45, p_53, t_52), errs_46]} else {
if ("else") {
return [b_45, squint_core.conj(errs_46, ({"at": squint_core.conj(at, (i_48 + 1)), "op": op_25, "expected": walk.postwalk_replace(b_45, p_53), "got": t_52}))]} else {
return null}}};

}), [({}), []], squint_core.map_indexed(squint_core.vector, typed_31));
const bindings_54 = squint_core.nth(vec___18_35, 0, null);
const errors_55 = squint_core.nth(vec___18_35, 1, null);
const result_type_56 = walk.postwalk_replace(bindings_54, result_30);
const clean_QMARK__57 = ((squint_core.empty_QMARK_(errors_55)) && (((squint_core.empty_QMARK_(inner_34)) && (squint_core.every_QMARK_((function (_PERCENT_1) {
if ((_PERCENT_1 == null)) {
return true} else {
return !(squint_core.get(_PERCENT_1, "type") == null)};

}), typed_31)))));
return ({"type": ((squint_core.truth_(((clean_QMARK__57) ? (squint_core.not_any_QMARK_(type_var_QMARK_, squint_core.flatten([result_type_56]))) : (clean_QMARK__57)))) ? (result_type_56) : (null)), "errors": squint_core.into(inner_34, errors_55)});
} else {
return null}}};

});
return function (expr) {
return check_3(expr, []);

};

};
var expr_type = function (value_type_of, structure, expr) {
return squint_core.get(typer(value_type_of, structure)(expr), "type");

};

export { comparators, arg_kinds, table, arg_kind_at, typer, expr_type }
