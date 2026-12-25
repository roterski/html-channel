import * as squint_core from '../squint-core.js';
var choice_label = function (choice) {
return `${squint_core.subs(choice, 0, 1).toUpperCase()??''}${squint_core.subs(choice, 1)}`;

};
var button = function (attrs, text) {
const b_1 = document.createElement("button");
b_1.type = "button";
for (let G__2 of squint_core.iterable(Object.entries(attrs))) {
const vec___3_6 = G__2;
const k_7 = squint_core.nth(vec___3_6, 0, null);
const v_8 = squint_core.nth(vec___3_6, 1, null);
b_1.setAttribute(k_7, v_8)
};
b_1.textContent = text;
return b_1;

};
var choice_controls = function (id, choices) {
const d_1 = document.createElement("div");
const note_2 = document.createElement("textarea");
d_1.className = "hc-item-choice";
for (let G__3 of squint_core.iterable(choices)) {
const c_4 = G__3;
d_1.append(button(({"data-decision": id, "data-choice": c_4}), choice_label(c_4)))
};
d_1.append(button(({"data-clear": id, "class": "hc-item-clear"}), "Clear"));
note_2.setAttribute("rows", "2");
note_2.setAttribute("data-decision", `${id??''}-note`);
note_2.setAttribute("placeholder", "Another answer, or a comment");
d_1.append(note_2);
return d_1;

};

export { choice_label, button, choice_controls }
