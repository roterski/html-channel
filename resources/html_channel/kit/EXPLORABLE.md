# Explorable pages

An explorable explains a topic so that the reader understands it by doing, wherever doing helps.
It is a page, or the interactive views of a map (see In a sandboxed frame).
Everything in CONVENTION.md still applies; this file adds what an explorable needs on top.

For a worked example, read the source of `/_kit/example-explorable.html` on the server
(for example, `curl http://127.0.0.1:8787/_kit/example-explorable.html`), or `example-explorable.html` next to this file in the skill.

## When to read this

Read it before writing a page that explains a topic, system or idea, rather than one that asks for a decision.
Pages that only ask for decisions don't need it.

## Page kind

- Report-only by default: the page explains, and the agent doesn't wait.
- A decision page when the explanation leads to choices the reader should make, for example which option to adopt or which part to build first.
  Put each question right after the instrument or section it's about, as CONVENTION.md describes, and end with Done.
- Don't ask "what's still unclear?" on the page: the reader can say that in chat.

## Markup

```html
<meta name="hc-kind" content="explorable">
```

marks the page as an explorable. It turns on the structure lint and, during `check_page`, the interaction probe.

| Markup | Meaning |
|---|---|
| `data-instrument="ID"` on an element | one interactive demo. Its controls go inside it or point at it |
| `<span data-scrub="NAME" data-target="ID" data-min data-max data-step data-value>` | a number in the prose the reader drags sideways or steps with the arrow keys |
| `<a data-set="ID" data-state='{"k": 1}'>` | a link in the prose that puts a demo into a state |
| `<div data-timeline="ID" data-duration="SECONDS">` | play, pause, step, scrub and speed over time `t` |
| `<pre data-viz="katex">`, `<span data-viz="katex">` | display and inline math (`katex` in `hc-libs`) |

`ID` is the id of an element, or the value of its `data-instrument`.
The kit sends your demo DOM events; your code redraws:

| Event on the demo | `event.detail` | When |
|---|---|---|
| `hc-param` | `{name, value}` | a scrub's value, once at start and on every change |
| `hc-state` | the link's `data-state` object | a state link is clicked; a scrub whose name is a key moves too |
| `hc-time` | `{t, playing}` | a timeline's time, once at start and on every change |
| `hc-pause` (on `document`) | `{paused}` | the global pause toggles |

- Register listeners in an inline script at the end of `<body>`: the kit starts after it and sends the start values.
- The kit adds a global pause button. It starts paused under `prefers-reduced-motion`. Timelines follow it; your own animations must check `window.htmlChannel.paused` each frame.
- These controls never record answers. Answers still go only through `data-decision` controls.

## From goal to form

Decide in this order, for each part of the topic, before writing any of it:

1. **Goal.** What should the reader be able to do afterwards: predict an outcome, spot a failure, choose between two designs, build one?
2. **Activity.** What do they have to do to get there? Reading is one answer.
3. **Form.** What lets them do that? Prose, a table, a still picture, or something to drive.

A form that doesn't serve a goal goes, however good it looks.
Two parts with different goals rarely want the same form: when every part comes out as a slider under a plot, go back to the goals.

| Activity | Fits when | Pattern |
|---|---|---|
| Predict, then reveal | the reader's intuition is probably wrong, and seeing that is the point | `predict-then-reveal.html` |
| Attempt, then feedback | the goal is a skill, and each mistake can be told apart | `attempt-then-feedback.html` |
| Build and test | the parts are simple and the understanding is in how they combine | `build-and-test.html` |
| Break it | a limit or a failure explains the design | `break-it.html` |
| Compare with a baseline | the difference between two cases is the idea | `compare-with-baseline.html` |
| Explore freely | there is a rule to discover, and no single right path | `explore-freely.html` |
| Step through | the order of events is the idea | `step-through.html` |

The patterns are at `/_kit/patterns/` on the server, and in `patterns/` next to this file in the skill.
Read only the ones your goals call for. Take the mechanism, not the look, and combine them.
The list isn't complete: use any activity that serves the goal.
Copy the part between the `interactive: start` and `interactive: end` comments; it works on a page and in a frame.

## Shape

The topic sets the shape. There is no required number of sections, and a part needs no instrument.

- **Who leads.** Decide whether you or the reader sets the path, and say so in one line near the top.
  A mechanism whose parts build on each other often wants a path; a field of related ideas often wants free choice.
- **Build on what came before.** Introduce a term where it's first needed, and an instance before its abstraction.
- **One arc that works** when a design answers a problem:
  phenomenon → smallest faithful toy → naive model → its failure → fix → combine → payoff.
  The worked example follows it. Use it when the topic has that shape.
- **Name common misconceptions** and say why they're wrong.
- **State each simplification** where it's made.
- **Legend.** If color carries meaning, say so once near the top.
- **Closing:** **Limits** (where the explanation stops being true) and **Sources**, as headings that start with those words. **Further reading** when there is some.

## Instruments

An instrument is anything the reader acts on. It answers what they did with something they can name.

- **Every control matters.** The reader can say what each one changes.
- **Animate a change only when the change is the idea,** and then give it a timeline: pause, step and scrub, not just play. A still picture is better for a structure.
- **Numbers in the prose can be knobs.** Make a number a `data-scrub` when changing it teaches something.
- **Links set the demo.** "With 23 keys" becomes a `data-set` link that puts the demo there.
- **Let the reader break it.** Allow the inputs that produce the failure.
- **Hold a baseline.** When comparing, keep the old state visible next to the new one.
- **Reuse one model** where the parts are about the same thing, rather than teaching a new picture each time.
- **A statechart for modes and events.** When a concept is a set of modes and the events between them, the instrument can be a `<figure data-statechart>` (STATECHART.md). When a later section refines the chart, its "Notice that…" line names the state that was refined.
- Put controls that belong to a demo inside its `data-instrument`. Put scrubs and links in the prose, and timelines right after the instrument.

## Representation

- Pick the form from the question: a distribution, a flow, a hierarchy, a change over time. CONVENTION.md's table applies.
- Introduce encodings one at a time, and say what each one hides.
- Distort for legibility, but keep the ratio that matters, and say which ratio it is.
- Show the smallest instance that is still the real thing: numbers small enough to check by hand.
- Step between scales: one concrete case, then the curve over all cases, then back to a point on it.

## Locking text and picture together

- Say what to do with an instrument before it, and what to look for in it or after it, unless finding that out is the activity.
- Use the same color for a noun in the prose and the thing it names in the picture.

## Grounding

- Research the topic before writing.
- Every factual claim and every constant in a simulation either has an entry under Sources or is listed there as illustrative.
- Say when a formula assumes something the demo doesn't (a perfect hash, no friction, an ideal gas).

## Performance and accessibility

- Draw only what's on screen: start heavy demos with an `IntersectionObserver`.
- Respect the global pause and `prefers-reduced-motion`.
- Give every control an accessible name: a `<label>`, `aria-label` or visible text. The kit labels its own controls.
- Hit areas of at least 24 px; a small visible handle can have a larger invisible hit area.
- Work at phone width: SVG with a `viewBox` and `width: 100%`, controls that wrap.
- A WebGL canvas needs `preserveDrawingBuffer: true`, or the probe can't read it and reports it inert.

## Libraries

- Pick the medium from the form: plain HTML for choices, tables and puzzles; SVG for diagrams and curves; canvas for fields, many particles or pixels; WebGL when depth or 3D is the point; Web Audio when the topic is sound.
- The kit's scrubs, state links, timelines, statecharts, KaTeX, Mermaid and Vega-Lite need no library code of your own.
- D3 or Observable Plot for data-driven charts, Three.js for 3D, Matter.js for rigid bodies, or any other library that fits.
- Colors come from the `--hc-*` tokens, set with `style`. A canvas reads them with `getComputedStyle`.
- Libraries load from a CDN at an exact version, as CONVENTION.md says.

## In a sandboxed frame

Another tool can show an interactive inside its own page, in `<iframe sandbox="allow-scripts">`. concept-atlas does, for a map node's `interactive` view.
The frame loads `/_kit/frame.js` first in `<head>` and `/_kit/frame.mjs` last in `<body>`, in place of `boot.js` and `decide.mjs`.

- The scrubs, state links, timelines, statecharts and `data-viz` blocks work as on a page. Decisions, asks, code links, diffs and highlighting don't.
- The frame can't save an answer, read a file, use storage or reach any host but the CDN.
- Dark mode follows the reader's system. The frame grows with its content, and stops while it's hidden.
- Every control's value is kept when the reader leaves and comes back.
  A script that sets a control because of something the reader did should send its `input` event: `x.value = 7; x.dispatchEvent(new Event("input", {bubbles: true}))`. Without it, a change can be missed when it is made later than the reader's own event, as in an animation frame or a `scroll` or `toggle` handler, or by a `pointerenter` or `mouseenter` handler inside a shadow root.
  Don't send it for a change the view makes by itself, as on a timer: that would count as the reader's setting.
  A scrub that the view moves by itself, with `hc-state`, counts as the reader's setting too, once they have done anything in the view, even moved the mouse over it.
  For anything else the reader changes, call `htmlChannel.saveState?.(value)` and listen for `hc-restore` on `document` (`event.detail.state`).
  On a page `saveState` doesn't exist, hence the `?.`.
  It takes at most 12,000 characters as JSON. Save only null, texts, booleans, finite numbers, lists and plain objects. Anything else in it (a Set, a Date, a typed array, a class instance, a function, NaN, an unset list entry, a list with named fields), or a larger value, is reported as an error, and the last one is kept.
  `d3.csvParse`, `d3.bin` and `match()` return lists with named fields: save a plain copy with the fields apart, `{rows: [...list], columns: list.columns}`.
  It is copied: after changing the object, save it again.
- A view has one saved value, `htmlChannel.ownState`. So that parts can be combined, each adds its own under its name and reads only that back, as the patterns do:
  `htmlChannel.saveState?.({...htmlChannel.ownState, NAME: mine})`, then `if (event.detail.state.NAME) …`.
- The reader can use the view once the host has given the saved settings back, a moment after it loads. Until then neither its elements nor listeners on `document` and `window` get a click, key, paste, drop or focus: don't call `focus()` at its start.
- A text of many thousand characters typed into a control isn't kept, and is reported as an error; the other settings are.
  With thousands of controls none of their values is kept, which is reported too: use fewer, or `saveState`.
- Size with px or `aspect-ratio`, never `100vh`: the frame is as tall as its content, so each would make the other grow.
- The messages between the frame and its host are documented in `runtime/frame.js`.

## Checklist

`check_page` runs the lint and the probe. Their errors:

| Kind | Source | Meaning |
|---|---|---|
| `explorable` | `no-limits`, `no-sources` | no heading starting with Limits or Sources |
| `explorable` | `unlabeled-control` | a control in an instrument without an accessible name |
| `explorable` | `data-target`, `data-set`, `data-timeline`, `data-state` | a control points at no element, or its state isn't JSON |
| `inert` | the instrument | its controls were driven and it didn't change |
| `unprobed` | the instrument | it has no controls and a synthetic drag changed nothing: check it by hand |
| `probe-cut-off` | the page URL | the probe ran out of the check's time before the last instrument: fewer controls per instrument |

The probe drives every instrument, so `check_page`'s screenshots show the page after it, not as a reader first sees it.
It ignores changes to the kit's own controls (scrubs, timelines, state links) inside an instrument: the instrument itself has to change.
During a check, `requestAnimationFrame` runs on timers, so demos that redraw in a frame are probed like any other.
The lint runs half a second after the page loads; instruments built after that aren't counted.

Before giving the URL, also check what no tool can:

- Every part has a goal, and its form serves it.
- The reader does more than one kind of thing, unless one is all the topic needs.
- No term is used before it's introduced.
- Each simplification and each limit is stated.

## Golden references

ciechanow.ski sets the bar. Read the articles for how each demo earns its place; don't copy their text or assume their length.

- [GPS](https://ciechanow.ski/gps/): 15 sections and about 40 demos. A naive positioning system (tapes, then drones, then sound) is improved step by step; "This solution actually works well, but it has a fatal flaw." Inline links set a demo's state.
- [Mechanical Watch](https://ciechanow.ski/mechanical-watch/): each mechanism fixes the problem the previous one left. One model is assembled across sections, and the naive date mechanism sits next to the correct one.
- [Airfoil](https://ciechanow.ski/airfoil/): from wind in grass to arrows, from molecules to averages. Each encoding (arrows, markers, color, contour lines) comes with what it hides.
- Both GPS and Watch: a demo within the first few paragraphs, bold colored nouns as the legend, "Notice that…" after demos, a global pause, and a closing with further reading.
