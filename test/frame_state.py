"""What a sandboxed frame gives back after a reload, one case per way of keeping state,
and what it tells the host about the reader's settings.
The host keeps the state as JSON, as concept-atlas does in the browser's storage.

  .venv/bin/python test/frame_state.py

Each failure is listed. A case marked with a finding's id reproduces that finding of the review.
Those of SKIPPED are left out, because their finding waits for the user's decision.
"""
from playwright.sync_api import sync_playwright
from frame import FRAME, HOST, errors, fragment, last
from support import REPO, Sandbox, fail, run, wait_for, write_page

PORT = 18792

# finding: why its cases don't run
SKIPPED = {"settings-lost-on-return": "open: the user chooses between 9A, harden the restore, and 9B, stop restoring"}

SLIDER = '<label>speed <input id="x" type="range" min="0" max="9" value="1"></label>'


def view(inner, js):
    return '<div data-instrument="d">%s<output id="o"></output></div><script>const $ = i => document.getElementById(i);%s</script>' % (inner, js)


def own(start, change, show="n", restore="n = e.detail.state"):
    """A view whose button changes `n`, which it keeps with saveState."""
    return view('<button id="b" type="button">change</button>',
                "let n = %s; const show = () => $('o').textContent = %s; show();"
                "$('b').onclick = () => { %s; htmlChannel.saveState(n); show(); };"
                "document.addEventListener('hc-restore', e => { %s; show(); });" % (start, show, change, restore))


def pattern(name):
    return fragment(REPO / ("examples/patterns/%s.html" % name))


def drag(f):
    """Drags the right wave source."""
    f.locator("canvas").evaluate("""c => { const r = c.getBoundingClientRect(), x = n => r.left + n * r.width / 200, y = n => r.top + n * r.height / 130;
      const send = (type, a, b) => c.dispatchEvent(new PointerEvent(type, {clientX: x(a), clientY: y(b), pointerId: 1, bubbles: true}));
      send("pointerdown", 130, 65); send("pointermove", 150, 20); send("pointerup", 150, 20); }""")


picture = lambda f: f.locator("canvas").evaluate("c => c.toDataURL()")

click = lambda f: f.locator("#b").click()
shown = lambda f: f.locator("#o").inner_text()

# name: (finding or None, the view, what the reader does, what must be the same after a reload)
CASES = {
    "a number": (None, own("5", "n = 7"), click, shown),
    "zero": (None, own("5", "n = 0"), click, shown),
    "an empty text": (None, own("'abc'", "n = ''"), click, shown),
    "a state of exactly 12,000 characters": (None, own("''", "n = 's'.repeat(11998)", "n.length"), click, shown),
    "radio buttons": (None, view('<label><input type="radio" name="m" value="a" checked> A</label><label><input id="b" type="radio" name="m" value="b"> B</label>',
                                 "document.querySelectorAll('input').forEach(r => r.onchange = () => $('o').textContent = r.value)"), click, shown),
    "an emptied field": (None, view('<input id="b" aria-label="t" value="abc">', ""), lambda f: f.locator("#b").fill(""),
                         lambda f: f.locator("#b").input_value()),
    "false": ("false-state-lost", own("true", "n = false"), click, shown),
    "null over a default": ("null-state-lost", own("'a'", "n = null"), click, shown),
    "a slider next to a saved list that grew past the limit": (
        "refused-state-kept",
        view(SLIDER + '<button id="b" type="button">draw</button>',
             "const s = []; $('b').onclick = () => { for (let i = 0; i < 1500; i++) s.push(123); htmlChannel.saveState(s); };"),
        lambda f: (click(f), click(f), click(f), f.locator("#x").fill("8")), lambda f: f.locator("#x").input_value()),
    "a list that goes on growing in the object given back": (
        "refused-state-kept",
        view(SLIDER + '<button id="b" type="button">draw</button>',
             "let s = []; $('b').onclick = () => { for (let i = 0; i < 1500; i++) s.push(123); htmlChannel.saveState(s); $('o').textContent = s.length; };"
             "document.addEventListener('hc-restore', e => { s = e.detail.state; for (let i = 0; i < 9000; i++) s.push(1); htmlChannel.saveState(s); });"),
        lambda f: (click(f), f.locator("#x").fill("8")), lambda f: (f.locator("#x").input_value(), f.evaluate("htmlChannel.ownState.length"))),
    "attempt-then-feedback in its second round": (
        "pattern-state-wrong", pattern("attempt-then-feedback"),
        lambda f: (f.locator(".next").click(), f.locator("[data-instrument=bits] input").nth(3).check()),
        lambda f: f.locator("[data-instrument=bits]").inner_text()),
    "explore-freely, dragged, then its slider": (
        "pattern-state-wrong", pattern("explore-freely"),
        lambda f: (drag(f), f.locator("[name=distance]").fill("100")), picture),
    "explore-freely, its slider, then dragged": (
        "pattern-state-wrong", pattern("explore-freely"),
        lambda f: (f.locator("[name=distance]").fill("100"), drag(f)), picture),
    "two patterns in one view": (
        "pattern-state-wrong", pattern("compare-with-baseline") + pattern("predict-then-reveal"),
        lambda f: (f.locator("[data-instrument=throw] button").click(), f.locator("[data-scrub]").press("End"),
                   f.locator("[data-guess='1']").click()),
        lambda f: f.locator("[data-instrument=throw] .say").inner_text() + f.locator(".answer").inner_text()),
    "a slider next to a text too long to keep": (
        "long-text-dropped", view(SLIDER + '<textarea id="t" aria-label="notes"></textarea>', ""),
        lambda f: (f.locator("#x").fill("3"), f.locator("#t").fill("s" * 17000), f.locator("#x").fill("8")),
        lambda f: f.locator("#x").input_value()),
    "a slider and a large state next to a text": (
        "long-text-dropped",
        view(SLIDER + '<textarea id="t" aria-label="notes"></textarea><button id="b" type="button">save</button>',
             "let n = ''; const show = () => $('o').textContent = n.length; show();"
             "$('b').onclick = () => { n = 's'.repeat(11988); htmlChannel.saveState(n); show(); };"
             "document.addEventListener('hc-restore', e => { n = e.detail.state; show(); });"),
        lambda f: (click(f), f.locator("#t").fill("s" * 4500), f.locator("#x").fill("8")),
        lambda f: (f.locator("#x").input_value(), shown(f))),
    "a scrub on a demo that also has state links": (
        "settings-lost-on-return",
        '<p><span id="b" data-scrub="n" data-target="d" data-min="0" data-max="9" data-value="4">4</span> '
        '<a data-set="d" data-state=\'{"mode": "fast", "n": 8}\'>fast</a></p>'
        + view("", "const speeds = {slow: {f: 1}, fast: {f: 2}}; let mode = 'slow', n = 4;"
                   "const d = document.querySelector('[data-instrument=d]'), show = () => $('o').textContent = mode + ' ' + n * speeds[mode].f;"
                   "d.addEventListener('hc-param', e => { n = e.detail.value; show(); });"
                   "d.addEventListener('hc-state', e => { mode = e.detail.mode; show(); });"),
        lambda f: f.locator("#b").press("ArrowRight"), shown),
    "an <input type=button> that names what it does next": (
        "settings-lost-on-return",
        view('<input id="b" type="button" value="Play">' + SLIDER,
             "let on = false; const show = () => $('o').textContent = on ? 'playing' : 'stopped'; show();"
             "$('b').onclick = () => { on = !on; $('b').value = on ? 'Stop' : 'Play'; show(); };"),
        lambda f: (click(f), f.locator("#x").fill("5")),
        lambda f: (f.locator("#b").input_value() == "Stop") == (shown(f) == "playing")),
}

# JSON would change these without a word: {what the state holds: the expression}
REFUSED = {"a Set": "new Set(['a'])", "a Map": "({picks: new Map()})", "Infinity": "({best: Infinity})", "NaN": "[1, NaN]"}
# as REFUSED, of the finding typed-array-changed
CHANGED = {"Float32Array": "new Float32Array([1, 2])", "Date": "({at: new Date(5)})"}

# as REFUSED, of the finding other-values-changed
EMPTIED = {"a RegExp": "({rule: /a+/})", "an ArrayBuffer": "new ArrayBuffer(4)", "a function": "() => 1", "an unset entry in a list": "new Array(3)",
           "a Symbol": "Symbol('a')", "a Guess": "new (class Guess { #right = 1; })()"}

# as REFUSED: what these hold beyond a plain list or object is dropped. d3.csvParse and d3.bin return such lists
DROPPED = {"a list with named fields": "Object.assign([1], {columns: ['x']})", "a list of a class": "new (class Deck extends Array {})(1, 2, 3)",
           "a list with a field named 01": "Object.assign([1], {'01': 5})",
           "an object with toJSON": "({a: 1, toJSON() { return {z: 1}; }})", "a field named by a Symbol": "({[Symbol('a')]: 1, b: 2})"}

NUMBERS = "".join('<label>Parameter %d <input type="number" value="123456"></label>' % i for i in range(1, 81))
# name: (finding, the view, what the settings in words must be)
WORDS = {
    "short settings": (None, view(SLIDER, "htmlChannel.saveState({a: [1, 2]})"), lambda s: s == 'speed = 1, {"a":[1,2]}'),
    "80 number fields": ("settings-cut", view(NUMBERS, ""),
                         lambda s: len(s) <= 1000 and s.endswith(" = 123456, …") and s.count("123456") == s.count("Parameter")),
    "a saved list of 80 numbers": ("settings-cut", view("", "htmlChannel.saveState(Array(80).fill(123456))"),
                                   lambda s: len(s) <= 200 and s.endswith(",123456,…")),
    "a value with an emoji where it is cut": ("settings-cut", view('<input aria-label="t" value="%s">' % ("a" * 78 + "\U0001F600" + "b" * 9), ""),
                                              lambda s: s == "t = " + "a" * 78 + "…"),
}


def main():
    sb = Sandbox(PORT)
    try:
        root = sb.project("proj")
        write_page(root, "s", "host", HOST)
        for i, (_, body, _, _) in enumerate(CASES.values()):
            write_page(root, "s", "frames/c%d" % i, FRAME % body)
        write_page(root, "s", "frames/refused", FRAME % own("0", "n++"))
        for i, (_, body, _) in enumerate(WORDS.values()):
            write_page(root, "s", "frames/w%d" % i, FRAME % body)
        write_page(root, "s", "frames/tall", FRAME % ("<style>html, body { height: 100% }</style>" + view('<div style="height:900px"></div>', "")))
        write_page(root, "s", "frames/many", FRAME % view(SLIDER + '<div id="g"></div>', "$('g').innerHTML = '<input type=checkbox>'.repeat(3000);"))
        write_page(root, "s", "frames/sized", FRAME % ("<style>body { height: 420px; position: relative } #a { position: absolute; inset: 0 }</style>"
                                                       '<div id="a" data-instrument="d"><button type="button">go</button></div>'))
        sb.serve(root)
        broken = []
        with sync_playwright() as pw:
            browser = pw.chromium.launch()
            page = browser.new_page()
            page.set_default_timeout(5000)
            page.goto(sb.url(root, "s", "host"))

            def show(name, state):
                page.evaluate("n => show(`frames/${n}.html`)", name)
                wait_for(lambda: last(page, "ready"), 15, "%s never became ready" % name)
                page.evaluate("s => host(false, s)", state)
                page.wait_for_timeout(250)
                return page.frames[1]

            def case(finding, name, ok, seen):
                print("%s  %s%s" % ("ok  " if ok else "FAIL", name, "" if ok else ": %s [%s]" % (seen, finding)))
                if not ok:
                    broken.append(name)

            for i, (name, (finding, _, act, read)) in enumerate(CASES.items()):
                if finding in SKIPPED:
                    print("skip  %s [%s, %s]" % (name, finding, SKIPPED[finding]))
                    continue
                frame = show("c%d" % i, None)
                act(frame)
                page.wait_for_timeout(250)
                before = read(frame)
                # as the host keeps it: JSON, in storage, and nothing of a message over 16,384 characters
                kept = page.evaluate("""JSON.parse(JSON.stringify(got.filter(m => m.hcFrame === 'state' &&
                  JSON.stringify({hcFrame: m.hcFrame, state: m.state, settings: m.settings}).length <= 16384).at(-1)?.state ?? null))""")
                after = read(show("c%d" % i, kept))
                case(finding, name, before == after, "%.200r came back as %.200r" % (before, after))

            for what, js in {**REFUSED, **CHANGED}.items():
                frame = show("refused", None)
                click(frame)                              # saves 1
                frame.evaluate("htmlChannel.saveState(%s)" % js)
                page.wait_for_timeout(250)
                said, kept = errors(page), last(page, "state")["state"]["own"]
                case("typed-array-changed" if what in CHANGED else "non-json-state", "%s is refused aloud" % what, len(said) == 1 and what in said[0] and kept == 1, "%s, kept %r" % (said, kept))
            for what, js in EMPTIED.items():
                frame = show("refused", None)
                click(frame)                              # saves 1
                frame.evaluate("htmlChannel.saveState(%s)" % js)
                page.wait_for_timeout(250)
                said, kept = errors(page), last(page, "state")["state"]["own"]
                case("other-values-changed", "%s is refused aloud" % what, len(said) == 1 and what in said[0] and kept == 1, "%s, kept %r" % (said, kept))
            for what, js in DROPPED.items():
                frame = show("refused", None)
                click(frame)                              # saves 1
                frame.evaluate("htmlChannel.saveState(%s)" % js)
                page.wait_for_timeout(250)
                said, kept = errors(page), last(page, "state")["state"]["own"]
                case("other-values-changed", "%s is refused aloud" % what, len(said) == 1 and kept == 1, "%s, kept %r" % (said, kept))
            frame = show("refused", None)
            frame.evaluate("htmlChannel.saveState({a: undefined, b: 2, c: [null, false, 'x', Object.create(null)]})")
            page.wait_for_timeout(250)
            kept = last(page, "state")["state"]["own"]
            case("non-json-state", "an undefined field is no reason to refuse", not errors(page) and kept == {"b": 2, "c": [None, False, "x", {}]}, "%s, kept %s" % (errors(page), kept))
            frame.evaluate("htmlChannel.saveState(undefined)")
            page.wait_for_timeout(250)
            kept = last(page, "state")["state"]
            case("other-values-changed", "saveState(undefined) means that nothing is saved", not errors(page) and not kept["ownSaved"], "%s, kept %s" % (errors(page), kept))

            frame = show("refused", None)
            frame.evaluate("const s = {best: 1}; htmlChannel.saveState(s); s.best = Infinity; htmlChannel.saveState(s); htmlChannel.stateChanged()")
            page.wait_for_timeout(250)
            kept = last(page, "state")["state"]["own"]
            case("refused-state-kept", "after a refusal the last accepted state is kept", kept == {"best": 1}, kept)

            frame = show("c%d" % list(CASES).index("null over a default"), {"controls": [], "own": None})
            case("null-state-lost", "a null stored without the mark counts as nothing saved", shown(frame) == "a", shown(frame))

            # EXPLORABLE.md: "after changing the object, save it again"
            frame = show("refused", None)
            frame.evaluate("htmlChannel.saveState({n: 1}); htmlChannel.ownState.n = 2; htmlChannel.saveState(htmlChannel.ownState)")
            page.wait_for_timeout(250)
            kept = last(page, "state")["state"]["own"]
            case("own-state-edit-lost", "a change made in htmlChannel.ownState itself is saved", kept == {"n": 2}, kept)
            frame.evaluate("""htmlChannel.ownState.n = 3; htmlChannel.stateChanged();
              const old = htmlChannel.ownState; old.big = 'x'.repeat(20000); htmlChannel.saveState(old)""")
            page.wait_for_timeout(250)
            kept, copy = last(page, "state")["state"]["own"], frame.evaluate("htmlChannel.ownState")
            case("own-state-edit-lost", "a change in it that wasn't saved, or was refused, isn't reported", kept == copy == {"n": 2}, "kept %.80s, ownState %.80s" % (kept, copy))

            frame = show("many", None)
            frame.locator("#x").fill("8")
            frame.evaluate("htmlChannel.saveState({a: 1})")
            page.wait_for_timeout(1500)   # thousands of controls take their time on a busy machine
            said, state = errors(page), last(page, "state")
            case("many-controls-lost", "too many controls are reported, the rest is sent",
                 len(said) == 1 and "3001 controls" in said[0] and state["state"]["own"] == {"a": 1} and state["state"]["controls"] == []
                 and state["settings"].startswith("speed = 8, "), "%s, %.200s" % (said, state))

            for i, (name, (finding, _, right)) in enumerate(WORDS.items()):
                frame = show("w%d" % i, None)
                frame.evaluate("htmlChannel.stateChanged()")
                page.wait_for_timeout(250)
                words = last(page, "state")["settings"]
                case(finding, name + " in words", right(words), repr(words[-60:]))

            frame = show("c%d" % list(CASES).index("a slider next to a text too long to keep"), None)
            for text in ("s" * 17000, "s" * 17001):
                frame.locator("#t").fill(text)
            page.wait_for_timeout(400)
            case("long-text-dropped", "a text left out is reported once, by its control's name",
                 len(errors(page)) == 1 and '"notes"' in errors(page)[0], errors(page))

            show("tall", None)
            height = last(page, "height")["height"]
            case("full-height-stuck", "html and body at 100% leave the frame its content's height", height >= 900, "%d px" % height)

            show("sized", None)
            height = last(page, "height")["height"]
            case("px-height-ignored", "a body of 420 px gives a frame of that height", height >= 420, "%d px" % height)

            frame = show("refused", None)
            case("reduced-motion-stuck", "no pause button where nothing starts paused", frame.locator("#hc-pause").count() == 0, "a button")
            page.emulate_media(reduced_motion="reduce")
            frame = show("refused", None)
            button = frame.locator("#hc-pause")
            if button.count():
                button.click()
            case("reduced-motion-stuck", "with reduced motion, a button starts the view's own animation",
                 frame.evaluate("htmlChannel.paused") is False, "no button, or it does nothing")
            browser.close()
        if broken:
            fail("%d cases: %s" % (len(broken), "; ".join(broken)))
    finally:
        sb.close()


if __name__ == "__main__":
    run(main)
