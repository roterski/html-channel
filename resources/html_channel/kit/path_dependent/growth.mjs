import * as squint_core from '../squint-core.js';
var names = function (p__225) {
const map___1_3 = p__225;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const questions_5 = squint_core.get(map___1_4, "questions");
const derive_6 = squint_core.get(map___1_4, "derive");
return squint_core.concat(squint_core.map("id", questions_5), squint_core.keys(derive_6));

};
var name_in_use = function (structure, addition) {
const used_8 = squint_core.set(names(structure));
const G__4_9 = names(addition);
const vec___5_10 = G__4_9;
const seq___6_11 = squint_core.seq(vec___5_10);
const first___7_12 = squint_core.first(seq___6_11);
const seq___6_13 = squint_core.next(seq___6_11);
const id_14 = first___7_12;
const more_15 = seq___6_13;
const left_16 = vec___5_10;
let used_17 = used_8;
let G__4_18 = G__4_9;
while(true){
const used_22 = used_17;
const vec___19_23 = G__4_18;
const seq___20_24 = squint_core.seq(vec___19_23);
const first___21_25 = squint_core.first(seq___20_24);
const seq___20_26 = squint_core.next(seq___20_24);
const id_27 = first___21_25;
const more_28 = seq___20_26;
const left_29 = vec___19_23;
if (squint_core.empty_QMARK_(left_29)) {
return null} else {
if (squint_core.contains_QMARK_(used_22, id_27)) {
return id_27} else {
if ("else") {
let G__30 = squint_core.conj(used_22, id_27);
let G__31 = more_28;
used_17 = G__30;
G__4_18 = G__31;
continue;
} else {
return null}}};
;break;
}
;

};
var unplaced = function (structure, questions) {
const known_12 = squint_core.into((new Set (["start"])), squint_core.map("id"), squint_core.get(structure, "questions"));
const G__6_13 = questions;
const vec___7_14 = G__6_13;
const seq___8_15 = squint_core.seq(vec___7_14);
const first___9_16 = squint_core.first(seq___8_15);
const seq___8_17 = squint_core.next(seq___8_15);
const map___10_18 = first___9_16;
const map___10_19 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___10_18))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___10_18))) ? (map___10_18) : (squint_core.seq_to_map_for_destructuring(map___10_18)))) : (map___10_18));
const question_20 = map___10_19;
const id_21 = squint_core.get(map___10_19, "id");
const after_22 = squint_core.get(map___10_19, "after");
const more_23 = seq___8_17;
let known_24 = known_12;
let G__6_25 = G__6_13;
while(true){
const known_31 = known_24;
const vec___26_32 = G__6_25;
const seq___27_33 = squint_core.seq(vec___26_32);
const first___28_34 = squint_core.first(seq___27_33);
const seq___27_35 = squint_core.next(seq___27_33);
const map___29_36 = first___28_34;
const map___29_37 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___29_36))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___29_36))) ? (map___29_36) : (squint_core.seq_to_map_for_destructuring(map___29_36)))) : (map___29_36));
const question_38 = map___29_37;
const id_39 = squint_core.get(map___29_37, "id");
const after_40 = squint_core.get(map___29_37, "after");
const more_41 = seq___27_35;
if ((question_38 == null)) {
return null} else {
if (((squint_core.contains_QMARK_(question_38, "after")) && (!squint_core.contains_QMARK_(known_31, after_40)))) {
return question_38} else {
if ("else") {
let G__42 = squint_core.conj(known_31, id_39);
let G__43 = more_41;
known_24 = G__42;
G__6_25 = G__43;
continue;
} else {
return null}}};
;break;
}
;

};
var in_place = function (structure, new$) {
const followed_1 = (function (question) {
return squint_core.cons(squint_core.dissoc(question, "after"), followers_2(question));

});
const followers_2 = (function (p__226) {
const map___4_6 = p__226;
const map___4_7 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___4_6))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___4_6))) ? (map___4_6) : (squint_core.seq_to_map_for_destructuring(map___4_6)))) : (map___4_6));
const id_8 = squint_core.get(map___4_7, "id");
if (!("start" === id_8)) {
return placed_at_3(id_8);
};

});
const placed_at_3 = (function (place) {
return squint_core.mapcat(followed_1, squint_core.filter((function (_PERCENT_1) {
if (squint_core.contains_QMARK_(_PERCENT_1, "after")) {
return squint_core._EQ_(place, squint_core.get(_PERCENT_1, "after"))} else {
return false};

}), new$));

});
return squint_core.vec(squint_core.concat(placed_at_3("start"), squint_core.mapcat((function (question) {
return squint_core.cons(question, followers_2(question));

}), squint_core.get(structure, "questions")), squint_core.mapcat(followed_1, squint_core.remove((function (_PERCENT_1) {
return squint_core.contains_QMARK_(_PERCENT_1, "after");

}), new$))));

};
var add = function (structure, p__227) {
const map___1_3 = p__227;
const map___1_4 = ((squint_core.truth_(squint_core.sequential_QMARK_(map___1_3))) ? (((squint_core.truth_(squint_core.vector_QMARK_(map___1_3))) ? (map___1_3) : (squint_core.seq_to_map_for_destructuring(map___1_3)))) : (map___1_3));
const addition_5 = map___1_4;
const base_6 = squint_core.get(map___1_4, "base");
const version_7 = squint_core.get(map___1_4, "version");
const derive_8 = squint_core.get(map___1_4, "derive");
const questions_9 = squint_core.get(map___1_4, "questions");
const taken_10 = name_in_use(structure, addition_5);
const misplaced_11 = unplaced(structure, questions_9);
if (!squint_core._EQ_(base_6, squint_core.get(structure, "structure/version"))) {
return ({"problem": "another-version"})} else {
if (!(taken_10 == null)) {
return ({"problem": "name-in-use", "name": taken_10})} else {
if (!(misplaced_11 == null)) {
return ({"problem": "unknown-place", "question": squint_core.get(misplaced_11, "id"), "after": squint_core.get(misplaced_11, "after")})} else {
if ("else") {
return ({"structure": (() => {
const G__228_12 = squint_core.assoc(structure, "structure/version", version_7, "questions", in_place(structure, questions_9));
if (squint_core.truth_(squint_core.seq(derive_8))) {
return squint_core.update(G__228_12, "derive", squint_core.merge, derive_8)} else {
return G__228_12};

})()})} else {
return null}}}};

};

export { add }
