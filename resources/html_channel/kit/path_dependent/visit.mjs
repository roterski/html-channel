import * as squint_core from '../squint-core.js';
import * as engine from './engine.mjs';
import * as path_dependent_DOT_engine from './engine.mjs';
import * as growth from './growth.mjs';
import * as path_dependent_DOT_growth from './growth.mjs';
import * as input from './input.mjs';
import * as path_dependent_DOT_input from './input.mjs';
import * as types from './types.mjs';
import * as path_dependent_DOT_types from './types.mjs';
var shown_question = function (p__260) {
const map___1_3 = p__260;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const structure_5 = squint_core.get(map___1_4, "structure");
const shown_6 = squint_core.get(map___1_4, "shown");
return squint_core.some((function (_PERCENT_1) {
if (squint_core._EQ_(shown_6, squint_core.get(_PERCENT_1, "id"))) {
return _PERCENT_1;
};

}), squint_core.get(structure_5, "questions"));

};
var shown_input = function (visit) {
return squint_core.get(squint_core.get(visit, "inputs"), squint_core.get(shown_question(visit), "type"));

};
var standing_answers = function (p__261) {
const map___1_3 = p__261;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const registry_5 = squint_core.get(map___1_4, "registry");
const structure_6 = squint_core.get(map___1_4, "structure");
const answers_7 = squint_core.get(map___1_4, "answers");
const wordings_8 = squint_core.get(map___1_4, "wordings");
return engine.standing_answers(registry_5, structure_6, answers_7, wordings_8);

};
var shown_wording = function (p__262) {
const map___1_3 = p__262;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const visit_5 = map___1_4;
const registry_6 = squint_core.get(map___1_4, "registry");
const structure_7 = squint_core.get(map___1_4, "structure");
const shown_8 = squint_core.get(map___1_4, "shown");
if (("end" === shown_8)) {
return null} else {
return engine.wording(registry_6, structure_7, standing_answers(visit_5), shown_8);
};

};
var hint = function (visit) {
const temp__23314__auto___1 = shown_question(visit);
if (squint_core.truth_(temp__23314__auto___1)) {
const question_2 = temp__23314__auto___1;
return squint_core.get(shown_input(visit), "hint")(question_2);
};

};
var show = function (visit, id) {
const shown_1 = squint_core.assoc(visit, "shown", id);
return squint_core.assoc(shown_1, "entry", ((("end" === id)) ? (null) : (squint_core.get(shown_input(shown_1), "entry")(shown_question(shown_1), squint_core.get(standing_answers(visit), id)))));

};
var settled_QMARK_ = function (p__263) {
const map___1_3 = p__263;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const visit_5 = map___1_4;
const registry_6 = squint_core.get(map___1_4, "registry");
const structure_7 = squint_core.get(map___1_4, "structure");
const skipped_8 = squint_core.get(map___1_4, "skipped");
const answers_9 = standing_answers(visit_5);
return function (id) {
if (squint_core.contains_QMARK_(answers_9, id)) {
return true} else {
if (squint_core.contains_QMARK_(skipped_8, id)) {
return squint_core._EQ_(squint_core.get(skipped_8, id), engine.wording(registry_6, structure_7, answers_9, id))} else {
return false}};

};

};
var applicable = function (p__264) {
const map___1_3 = p__264;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const visit_5 = map___1_4;
const structure_6 = squint_core.get(map___1_4, "structure");
return squint_core.get(engine.path(structure_6, standing_answers(visit_5)), "applicable");

};
var next_shown = function (visit) {
const or_1_2 = squint_core.first(squint_core.remove(settled_QMARK_(visit), applicable(visit)));
if (squint_core.truth_(or_1_2)) {
return or_1_2} else {
return "end"};

};
var start = /* @__PURE__ */ (() => {
let f265_1 = null;
const impl268_2 = (function (structure) {
return start(structure, ({}));

});
const impl269_3 = (function (structure, p__271) {
const map___4_6 = p__271;
const map___4_7 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___4_6))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___4_6))) ? (map___4_6) : (squint_core.seq_to_map_for_destructuring(map___4_6)))) : (map___4_6));
const registry_8 = squint_core.get(map___4_7, "registry", types.default_registry);
const inputs_9 = squint_core.get(map___4_7, "inputs", input.default_inputs);
const visit_10 = ({"structure": structure, "registry": registry_8, "inputs": inputs_9, "answers": ({}), "wordings": ({}), "skipped": ({})});
return show(visit_10, next_shown(visit_10));

});
f265_1 = (function (...args266) {
const self270_11 = this;
const G__272_12 = args266.length;
switch (G__272_12) {case 1:
return impl268_2.call(self270_11, args266[0]);

break;
case 2:
return impl269_3.call(self270_11, args266[0], args266[1]);

break;
default:
throw (new Error(`${"Invalid arity: "}${args266.length??''}`))};

});
return f265_1;

})();
var resume = /* @__PURE__ */ (() => {
let f273_1 = null;
const impl276_2 = (function (structure, saved) {
return resume(structure, saved, ({}));

});
const impl277_3 = (function (structure, p__279, types) {
const map___4_6 = p__279;
const map___4_7 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___4_6))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___4_6))) ? (map___4_6) : (squint_core.seq_to_map_for_destructuring(map___4_6)))) : (map___4_6));
const answers_8 = squint_core.get(map___4_7, "answers");
const wordings_9 = squint_core.get(map___4_7, "wordings");
const skipped_10 = squint_core.get(map___4_7, "skipped");
const shown_11 = squint_core.get(map___4_7, "shown");
const visit_12 = squint_core.merge(start(structure, types), ({"answers": ((squint_core.truth_(answers_8)) ? (answers_8) : (({}))), "wordings": ((squint_core.truth_(wordings_9)) ? (wordings_9) : (({}))), "skipped": ((squint_core.truth_(skipped_10)) ? (skipped_10) : (({})))}));
return show(visit_12, ((squint_core.truth_(squint_core.some((function (_PERCENT_1) {
return squint_core._EQ_(shown_11, _PERCENT_1);

}), applicable(visit_12)))) ? (shown_11) : (next_shown(visit_12))));

});
f273_1 = (function (...args274) {
const self278_13 = this;
const G__280_14 = args274.length;
switch (G__280_14) {case 2:
return impl276_2.call(self278_13, args274[0], args274[1]);

break;
case 3:
return impl277_3.call(self278_13, args274[0], args274[1], args274[2]);

break;
default:
throw (new Error(`${"Invalid arity: "}${args274.length??''}`))};

});
return f273_1;

})();
var enter = function (visit, entry) {
return squint_core.assoc(visit, "entry", entry);

};
var entered_answer = function (p__281) {
const map___1_3 = p__281;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const visit_5 = map___1_4;
const entry_6 = squint_core.get(map___1_4, "entry");
const temp__23314__auto___7 = shown_question(visit_5);
if (squint_core.truth_(temp__23314__auto___7)) {
const question_8 = temp__23314__auto___7;
return squint_core.get(shown_input(visit_5), "answer")(question_8, entry_6);
};

};
var move_on = function (p__282) {
const map___1_3 = p__282;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const visit_5 = map___1_4;
const shown_6 = squint_core.get(map___1_4, "shown");
const answer_7 = entered_answer(visit_5);
if ((answer_7 == null)) {
return visit_5} else {
const answered_8 = squint_core.update(squint_core.assoc_in(squint_core.assoc_in(visit_5, ["wordings", shown_6], shown_wording(visit_5)), ["answers", shown_6], answer_7), "skipped", squint_core.dissoc, shown_6);
return show(answered_8, next_shown(answered_8));
};

};
var skip = function (p__283) {
const map___1_3 = p__283;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const visit_5 = map___1_4;
const shown_6 = squint_core.get(map___1_4, "shown");
if (("end" === shown_6)) {
return visit_5} else {
const left_open_7 = squint_core.update(squint_core.update(squint_core.assoc_in(visit_5, ["skipped", shown_6], shown_wording(visit_5)), "answers", squint_core.dissoc, shown_6), "wordings", squint_core.dissoc, shown_6);
return show(left_open_7, next_shown(left_open_7));
};

};
var go_to = function (visit, id) {
if (squint_core.truth_(squint_core.some((function (_PERCENT_1) {
return squint_core._EQ_(id, _PERCENT_1);

}), squint_core.filter(settled_QMARK_(visit), applicable(visit))))) {
return show(visit, id)} else {
return visit};

};
var previous = function (p__284) {
const map___1_3 = p__284;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const visit_5 = map___1_4;
const shown_6 = squint_core.get(map___1_4, "shown");
return squint_core.last(squint_core.filter(settled_QMARK_(visit_5), squint_core.take_while((function (_PERCENT_1) {
return !squint_core._EQ_(shown_6, _PERCENT_1);

}), applicable(visit_5))));

};
var go_back = function (visit) {
const id_1 = previous(visit);
if ((id_1 == null)) {
return visit} else {
return show(visit, id_1)};

};
var add = function (p__285, addition) {
const map___1_3 = p__285;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const visit_5 = map___1_4;
const structure_6 = squint_core.get(map___1_4, "structure");
const shown_7 = squint_core.get(map___1_4, "shown");
const map___8_10 = growth.add(structure_6, addition);
const map___8_11 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___8_10))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___8_10))) ? (map___8_10) : (squint_core.seq_to_map_for_destructuring(map___8_10)))) : (map___8_10));
const added_12 = map___8_11;
const grown_13 = squint_core.get(map___8_11, "structure");
if ((grown_13 == null)) {
return added_12} else {
const visit_14 = squint_core.assoc(visit_5, "structure", grown_13);
return ({"visit": ((("end" === shown_7)) ? (show(visit_14, next_shown(visit_14))) : (visit_14))});
};

};

export { skip, go_back, hint, go_to, shown_question, previous, start, shown_wording, move_on, add, entered_answer, enter, standing_answers, resume }
