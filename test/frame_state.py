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


RADIOS = '<label><input type="radio" name="m" value="a" checked> A</label><label><input id="r" type="radio" name="m" value="b"> B</label>'


def pattern(name):
    return fragment(REPO / ("examples/patterns/%s.html" % name))


def drag(f):
    """Drags the right wave source."""
    f.locator("canvas").evaluate("""c => { const r = c.getBoundingClientRect(), x = n => r.left + n * r.width / 200, y = n => r.top + n * r.height / 130;
      const send = (type, a, b) => c.dispatchEvent(new PointerEvent(type, {clientX: x(a), clientY: y(b), pointerId: 1, bubbles: true}));
      send("pointerdown", 130, 65); send("pointermove", 150, 20); send("pointerup", 150, 20); }""")


def pull(f, end):
    """Presses the mouse on the canvas, drags to its right side and lets go at height `end`."""
    box, mouse = f.locator("#c").bounding_box(), f.page.mouse
    mouse.move(box["x"] + 30, box["y"] + 50)
    mouse.down()
    mouse.move(box["x"] + 230, box["y"] + 50, steps=5)
    mouse.move(box["x"] + 230, box["y"] + end, steps=3)
    mouse.up()
    f.page.wait_for_timeout(1200)


# a drag on the canvas moves the slider, which sends no event
DRAGGED = view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
               "const c = $('c'); let on = false; c.onpointerdown = e => { on = true; c.setPointerCapture(e.pointerId); };"
               "c.onpointermove = e => { if (on) $('x').value = Math.round(e.offsetX / 33); }; c.onpointerup = () => on = false;"
               "c.onwheel = e => { e.preventDefault(); $('x').value = 6; };")

def drag_text(page, types):
    """Sends these events of a text dragged from elsewhere, over the upper left of the frame."""
    box = page.locator("iframe").bounding_box()
    mouse = page.context.new_cdp_session(page)
    for type in types:
        mouse.send("Input.dispatchDragEvent", {"type": type, "x": box["x"] + 100, "y": box["y"] + 60,
                                               "data": {"items": [{"mimeType": "text/plain", "data": "a"}], "dragOperationsMask": 1}})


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
    "a slider that Play moves on a timer": (
        "later-changes-missed",
        view(SLIDER + '<button id="b" type="button">Play</button>',
             "$('b').onclick = () => { const t = setInterval(() => { if (++$('x').valueAsNumber >= 7) clearInterval(t); }, 40); };"),
        lambda f: (f.locator("#x").fill("3"), click(f), f.page.wait_for_timeout(1200)), lambda f: f.locator("#x").input_value()),
    "a slider that the arrow keys move from the canvas": (
        "later-changes-missed",
        view(SLIDER + '<canvas id="c" tabindex="0" width="50" height="50"></canvas>', "$('c').onkeydown = () => { $('x').valueAsNumber++; };"),
        lambda f: (f.locator("#c").press("ArrowRight"), f.page.wait_for_timeout(1200)), lambda f: f.locator("#x").input_value()),
    "a slider that a drag on the canvas moves": ("drag-not-counted", DRAGGED, lambda f: pull(f, 50), lambda f: f.locator("#x").input_value()),
    "a slider that a drag moves, let go outside the frame": (
        "drag-not-counted", DRAGGED, lambda f: pull(f, 900), lambda f: f.locator("#x").input_value()),
    "a slider that the wheel moves from the canvas": (
        "drag-not-counted", DRAGGED, lambda f: (f.locator("#c").hover(), f.page.mouse.wheel(0, 100), f.page.wait_for_timeout(1200)),
        lambda f: f.locator("#x").input_value()),
    "a slider that the mouse moves by passing over the canvas": (
        "drag-not-counted", view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>', "$('c').onmousemove = () => { $('x').value = 6; };"),
        lambda f: (f.locator("#c").hover(), f.page.wait_for_timeout(300)), lambda f: f.locator("#x").input_value()),
    **{"a slider that the mouse moves by coming onto the canvas, read from %s" % event: (
        "drag-not-counted", view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>', "$('c').on%s = () => { $('x').value = 6; };" % event),
        lambda f: (f.locator("#c").hover(), f.page.wait_for_timeout(1200)), lambda f: f.locator("#x").input_value())
       for event in ("mouseenter", "mouseover", "pointerenter")},
    "a slider that something dragged over the canvas moves": (
        "drag-not-counted", view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>', "$('c').ondragover = () => { $('x').value = 6; };"),
        lambda f: (drag_text(f.page, ("dragEnter", "dragOver")), f.page.wait_for_timeout(300)), lambda f: f.locator("#x").input_value()),
    "a slider that scrolling a box moves, with its input event": (
        "scroll-not-counted", view(SLIDER + '<div id="c" style="height:100px;overflow:auto"><div style="height:900px">text</div></div>',
                                 "$('c').onscroll = () => { $('x').value = Math.min(9, Math.round($('c').scrollTop / 20)); $('x').dispatchEvent(new Event('input', {bubbles: true})); };"),
        lambda f: (f.locator("#c").hover(), f.page.mouse.wheel(0, 400), f.page.wait_for_timeout(1300)), lambda f: f.locator("#x").input_value()),
    "a slider that the mouse moves by coming onto a canvas in a shadow root, with its input event": (
        "shadow-enter-missed", view(SLIDER + '<div id="c" style="width:300px;height:100px"></div>',
                                 "const r = $('c').attachShadow({mode: 'open'}); r.innerHTML = '<canvas width=300 height=100></canvas>';"
                                 "r.firstChild.onpointerenter = () => { $('x').value = 6; $('x').dispatchEvent(new Event('input', {bubbles: true})); };"),
        lambda f: (f.locator("#c").hover(), f.page.wait_for_timeout(1300)), lambda f: f.locator("#x").input_value()),
    "a slider that the wheel moves, in a view that sends a wheel event of its own": (
        "drag-not-counted", view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                 "$('c').onwheel = () => { $('o').dispatchEvent(new WheelEvent('wheel', {bubbles: true})); $('x').value = 6; };"),
        lambda f: (f.locator("#c").hover(), f.page.mouse.wheel(0, 100), f.page.wait_for_timeout(1200)), lambda f: f.locator("#x").input_value()),
    "a slider that the wheel moves, in a view that stops the event": (
        "drag-not-counted", view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>', "$('c').onwheel = e => { e.stopImmediatePropagation(); $('x').value = 6; };"),
        lambda f: (f.locator("#c").hover(), f.page.mouse.wheel(0, 100), f.page.wait_for_timeout(300)), lambda f: f.locator("#x").input_value()),
    "a box that the view's script ticks at its start with click()": (
        "early-guess-wrong", view('<label><input id="b" type="checkbox"> grid</label>', "$('b').onchange = () => $('o').textContent = $('b').checked; $('b').click();"),
        click, lambda f: f.locator("#b").is_checked()),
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
    "a slider that a button puts back": (
        "script-changes-missed",
        view(SLIDER + '<button id="b" type="button">Reset</button>', "$('b').onclick = e => { e.stopPropagation(); $('x').value = 1; };"),
        lambda f: (f.locator("#x").fill("7"), f.page.wait_for_timeout(250), click(f)), lambda f: f.locator("#x").input_value()),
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
        # its script draws the first picture by sending the slider's event, which isn't the reader's doing
        write_page(root, "s", "frames/early", FRAME % view(SLIDER + RADIOS, "$('x').dispatchEvent(new Event('input', {bubbles: true}))"))
        write_page(root, "s", "frames/preset", FRAME % view(SLIDER + '<button id="b" type="button">fast</button>',
                                                            "$('b').onclick = () => { $('x').value = 8; htmlChannel.saveState({mode: 'fast'}); };"))
        # listen on the document, which being inert doesn't stop
        write_page(root, "s", "frames/keyed", FRAME % view(SLIDER, "document.onkeydown = e => { if (e.key === 'a') $('x').value = 8; };"))
        write_page(root, "s", "frames/pressed", FRAME % view(SLIDER, "document.onpointerdown = () => { $('x').value = 8; htmlChannel.saveState({hits: 1}); };"))
        write_page(root, "s", "frames/pasted", FRAME % view(SLIDER, "document.onpaste = () => { $('x').value = 8; htmlChannel.saveState({hits: 1}); };"))
        write_page(root, "s", "frames/dropped", FRAME % view(SLIDER, "document.ondragover = e => e.preventDefault();"
                                                             "document.ondrop = e => { e.preventDefault(); $('x').value = 8; htmlChannel.saveState({hits: 1}); };"))
        # as EXPLORABLE.md asks of a script that sets a control
        write_page(root, "s", "frames/announced", FRAME % view(SLIDER, "setInterval(() => { $('x').value = 1 + (+$('x').value) % 9;"
                                                               "$('x').dispatchEvent(new Event('input', {bubbles: true})); }, 300)"))
        write_page(root, "s", "frames/file", FRAME % view('<input type="file" aria-label="f"><button id="b" type="button">go</button>',
                                                          "$('b').onclick = () => $('o').textContent = 'pressed';"))
        # moves by itself, and is tall enough to scroll past
        write_page(root, "s", "frames/passing", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas><div style="height:2000px"></div>',
                                                             "setInterval(() => { $('x').value = 1 + (+$('x').value) % 9; }, 300)"))
        write_page(root, "s", "frames/racing", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas><div style="height:2000px"></div>',
                                                            "(function move() { $('x').value = 1 + (+$('x').value) % 9; requestAnimationFrame(move); })()"))
        write_page(root, "s", "frames/stopping", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas><div style="height:2000px"></div>',
                                                              "$('c').onwheel = e => e.stopPropagation();"
                                                              "(function move() { $('x').value = 1 + (+$('x').value) % 9; requestAnimationFrame(move); })()"))
        write_page(root, "s", "frames/hovered", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                                             "$('c').onmousemove = e => e.stopPropagation();"
                                                             "(function move() { $('x').value = 1 + (+$('x').value) % 9; requestAnimationFrame(move); })()"))
        write_page(root, "s", "frames/ticking", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                                             "$('c').onmousemove = e => e.stopPropagation();"
                                                             "setInterval(() => { $('x').value = 1 + (+$('x').value) % 9; }, 16)"))
        write_page(root, "s", "frames/animated", FRAME % ("<style>@keyframes k { to { opacity: .9 } } #o { animation: k 30ms infinite }</style>"
                                                          + view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                                                 "$('c').onmousemove = e => e.stopPropagation();"
                                                                 "$('o').onanimationiteration = () => { $('x').value = 1 + (+$('x').value) % 9; }")))
        write_page(root, "s", "frames/messaged", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                                              "$('c').onmousemove = e => e.stopImmediatePropagation();"
                                                              "const ch = new MessageChannel();"
                                                              "ch.port1.onmessage = () => { $('x').value = 1 + (+$('x').value) % 9; ch.port2.postMessage(0); };"
                                                              "ch.port2.postMessage(0);"))
        write_page(root, "s", "frames/caught", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                                            "window.addEventListener('mousemove', e => e.stopPropagation(), true);"
                                                            "const ch = new MessageChannel();"
                                                            "ch.port1.onmessage = () => { $('x').value = 1 + (+$('x').value) % 9; ch.port2.postMessage(0); };"
                                                            "ch.port2.postMessage(0);"))
        write_page(root, "s", "frames/caught-old", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                                                "window.addEventListener('mousemove', e => { e.cancelBubble = true; }, true);"
                                                                "const ch = new MessageChannel();"
                                                                "ch.port1.onmessage = () => { $('x').value = 1 + (+$('x').value) % 9; ch.port2.postMessage(0); };"
                                                                "ch.port2.postMessage(0);"))
        # its handler sends a mousemove of its own, inside the reader's
        write_page(root, "s", "frames/caught-resent", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                                                   "window.addEventListener('mousemove', e => { e.stopPropagation();"
                                                                   "  if (e.isTrusted) $('c').dispatchEvent(new MouseEvent('mousemove', {bubbles: true})); }, true);"
                                                                   "const ch = new MessageChannel();"
                                                                   "ch.port1.onmessage = () => { $('x').value = 1 + (+$('x').value) % 9; ch.port2.postMessage(0); };"
                                                                   "ch.port2.postMessage(0);"))
        write_page(root, "s", "frames/caught-shared", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                                                   "window.addEventListener('mousemove', e => e.stopPropagation(), true);"
                                                                   "window.addEventListener('mousemove', () => { $('x').value = 6; }, true);"))
        # one listener stops the event, a second one on the same element sets the slider
        write_page(root, "s", "frames/shared", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                                            "$('c').addEventListener('mousemove', e => e.stopPropagation());"
                                                            "$('c').addEventListener('mousemove', () => { $('x').value = 6; });"))
        # `focused` sends the input event that EXPLORABLE.md asks for, `focused-silent` doesn't
        for name, send in (("focused", "$('x').dispatchEvent(new Event('input', {bubbles: true}));"), ("focused-silent", "")):
            write_page(root, "s", "frames/" + name, FRAME % view('<canvas id="c" tabindex="0" width="300" height="100"></canvas>' + SLIDER,
                                                                 "$('c').onfocus = () => { $('x').value = 6; %s };" % send))
        # the kit's own timeline moves the kit's own scrub
        write_page(root, "s", "frames/played", FRAME % (
            '<p>n = <span data-scrub="n" data-target="d" data-min="0" data-max="99">0</span></p>'
            + view("", "const d = document.querySelector('[data-instrument=d]'); d.addEventListener('hc-param', e => $('o').textContent = e.detail.value);"
                       "d.addEventListener('hc-time', e => d.dispatchEvent(new CustomEvent('hc-state', {detail: {n: Math.floor(e.detail.t * 5)}})));")
            + '<div data-timeline="d" data-duration="60"></div>'))
        write_page(root, "s", "frames/quick", FRAME % view(SLIDER + '<canvas id="c" tabindex="0" width="300" height="100"></canvas>',
                                                           "$('c').onkeydown = () => { $('x').value = 6; }; $('c').onwheel = e => { e.preventDefault(); $('x').value = 6; };"))
        write_page(root, "s", "frames/dragged", FRAME % ("<style>canvas { touch-action: none }</style>" + DRAGGED))
        # as the views above, without preventDefault; `offered` is for the wheel, `followed` for a finger,
        # whose swipe to the right Chromium would otherwise take as Back and leave the page
        write_page(root, "s", "frames/offered", FRAME % view(SLIDER + '<canvas id="c" width="300" height="100"></canvas>', "$('c').onwheel = () => { $('x').value = 6; };"))
        write_page(root, "s", "frames/followed", FRAME % view("<style>html { overscroll-behavior: none }</style>" + SLIDER + '<canvas id="c" width="300" height="100"></canvas>',
                                                              "$('c').addEventListener('touchmove', e => { $('x').value = 7; });"))
        write_page(root, "s", "frames/many", FRAME % view(SLIDER + '<div id="g"></div>', "$('g').innerHTML = '<input type=checkbox>'.repeat(3000);"))
        write_page(root, "s", "frames/moving", FRAME % view(SLIDER + '<button id="b" type="button">go</button>',
                                                            "setInterval(() => { $('x').value = 1 + (+$('x').value) % 9; }, 300)"))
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
                # off the frame: Chromium may send a view that appears under a resting mouse an event, which counts as the reader's
                page.mouse.move(1, 1)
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

            # The reader is quicker than the kit, which starts after the whole document has loaded: the
            # document is inert until then. Real mouse and keys, since Playwright's click waits for an inert element.
            def press(selector):
                box = page.frame_locator("iframe").locator(selector).bounding_box()
                page.mouse.click(box["x"] + box["width"] * .8, box["y"] + box["height"] / 2)

            def early(selector, saved, name="early", key="ArrowRight", act=None):
                """The slider before the kit started, the slider once the host answered, and the settings reported."""
                held = []
                page.route("**/frame.mjs", lambda route: held.append(route))
                page.evaluate("n => show(`frames/${n}.html`)", name)
                x = page.frame_locator("iframe").locator("#x")
                x.wait_for()
                if selector:
                    press(selector)
                    page.keyboard.press(key)
                if act:
                    act()
                    page.wait_for_timeout(100)
                wait_for(lambda: page.wait_for_timeout(50) or held, 10, "frame.mjs wasn't asked for")
                before = x.input_value()
                held[0].continue_()
                page.unroute("**/frame.mjs")
                wait_for(lambda: last(page, "ready"), 15, "the early frame never became ready")
                page.evaluate("s => host(false, s)", saved)
                page.wait_for_timeout(300)
                return before, x.input_value(), (last(page, "state") or {}).get("settings")

            five = {"controls": ["5", True, False], "own": None}
            for what, selector, saved, right in (
                    ("a slider pressed before the kit started", "#x", None, ("1", "1", None)),
                    ("a slider pressed before the kit started, 5 saved", "#x", five, ("1", "5", "speed = 5, m: A")),
                    ("a radio button pressed before the kit started, the other saved", "#r", five, ("1", "5", "speed = 5, m: A")),
                    ("an event sent by the view's own script", None, five, ("1", "5", "speed = 5, m: A")),
                    ("an untouched view, nothing saved", None, None, ("1", "1", None))):
                seen = early(selector, saved)
                case("early-change-lost", what, seen == right, seen)
                if selector == "#r":
                    press("#r")
                    page.wait_for_timeout(250)
                    seen = last(page, "state")["settings"]
                    case("early-change-lost", "the same button pressed after the start counts", seen == "speed = 5, m: B", seen)

            for what, saved, right in (("nothing saved", None, ("1", "1", None)),
                                       ("5 saved", {"controls": ["5"], "own": {"mode": "slow"}, "ownSaved": True}, ("1", "5", 'speed = 5, {"mode":"slow"}'))):
                seen = early("#b", saved, "preset")
                case("early-guess-wrong", "a button pressed before the kit started, %s" % what, seen == right, seen)

            for name in ("keyed", "pressed"):
                for what, saved, right in (("nothing saved", None, ("1", "1", None)), ("5 saved", {"controls": ["5"], "own": None}, ("1", "5", "speed = 5"))):
                    seen = early("#o", saved, name, "a")
                    case("early-document-listener", "a view %s on its document before the kit started, %s" % (name, what), seen == right, seen)

            def paste():
                page.evaluate("""() => { const t = document.createElement('textarea'); t.value = 'a'; document.body.append(t);
                  t.select(); document.execCommand('copy'); t.remove(); }""")
                press("#o")
                page.keyboard.press("Control+v")

            def drop():
                drag_text(page, ("dragEnter", "dragOver", "drop"))

            for name, act in (("pasted", paste), ("dropped", drop)):
                for what, saved, right in (("nothing saved", None, ("1", "1", None)), ("5 saved", {"controls": ["5"], "own": None}, ("1", "5", "speed = 5"))):
                    seen = early(None, saved, name, act=act)
                    case("early-document-listener", "something %s on a view before the kit started, %s" % (name, what), seen == right, seen)
                show(name, None)
                act()
                page.wait_for_timeout(300)
                seen = (last(page, "state") or {}).get("settings")
                case("early-document-listener", "something %s on a view after the start counts" % name, seen == 'speed = 8, {"hits":1}', seen)

            # nobody answers for a kit that failed: the view must work without it
            for what, answer in (("load", lambda route: route.abort()),
                                 ("start", lambda route: route.fulfill(content_type="text/javascript", headers={"Access-Control-Allow-Origin": "*"}, body="throw new Error('no kit')"))):
                page.route("**/frame.mjs", answer)
                page.evaluate("show('frames/preset.html')")
                wait_for(lambda: page.wait_for_timeout(50) or errors(page), 10, "the failed kit wasn't reported")
                page.wait_for_timeout(300)
                press("#b")
                seen = page.frames[1].locator("#x").input_value()
                case("early-guess-wrong", "a view whose kit failed to %s still works" % what, seen == "8", seen)
                page.unroute("**/frame.mjs")

            # a file field can't be given its value back; the view must not stay inert for it
            page.evaluate("show('frames/file.html')")
            wait_for(lambda: last(page, "ready"), 15, "the file field's frame never became ready")
            page.evaluate("host(false, {controls: ['C:\\\\fakepath\\\\a.txt'], own: null})")
            page.wait_for_timeout(300)
            press("#b")
            seen = shown(page.frames[1])
            case("early-guess-wrong", "a view whose settings can't be restored still works", seen == "pressed", seen)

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

            frame = show("moving", None)
            page.wait_for_timeout(1500)
            case("later-changes-missed", "a view that moves by itself isn't set until the reader does something", not last(page, "state"), last(page, "state"))
            click(frame)
            page.wait_for_timeout(700)
            page.evaluate("host(true, null)")
            page.wait_for_timeout(100)
            told, now = last(page, "state"), frame.locator("#x").input_value()
            case("later-changes-missed", "the settings are looked at before the frame is hidden",
                 told and abs(int(told["state"]["controls"][0]) - int(now)) in (0, 1, 8), "%s, now %s" % (told, now))

            show("announced", None)
            page.wait_for_timeout(1500)
            case("script-event-counted", "a view that moves by itself and sends input isn't set until the reader does something", not last(page, "state"), last(page, "state"))

            frame = show("played", None)
            page.wait_for_timeout(1500)
            seen = frame.locator("[data-scrub]").inner_text(), last(page, "state")
            case("moving-scrub-counted", "a scrub that a timeline moves isn't set until the reader does something", seen[0] != "0" and not seen[1], seen)

            for name, how in (("focused", "with its input event"), ("focused-silent", "without one")):
                frame = show(name, None)
                page.evaluate("""() => { const b = document.createElement('button'); document.querySelector('iframe').before(b); b.focus(); }""")
                page.keyboard.press("Tab")
                page.wait_for_timeout(1300)
                seen = frame.locator("#x").input_value(), (last(page, "state") or {}).get("settings")
                case("tab-into-view-missed", "what a view sets when the reader tabs into it counts, %s" % how, seen == ("6", "speed = 6"), seen)
                page.evaluate("document.querySelector('button').remove()")

            for what, act in (("a key", lambda c: c.press("ArrowRight")), ("the wheel", lambda c: (c.hover(), page.mouse.wheel(0, 50)))):
                told = []
                for _ in range(3):   # a look each second may come just in time once
                    act(show("quick", None).locator("#c"))
                    page.wait_for_timeout(200)
                    told.append((last(page, "state") or {}).get("settings"))
                case("drag-not-counted", "what %s sets is told as soon as a click's" % what, told == ["speed = 6"] * 3, told)

            frame = show("offered", None)
            frame.locator("#c").hover()
            page.mouse.wheel(0, 50)
            page.wait_for_timeout(1300)
            case("drag-not-counted", "a wheel that sets the slider counts without preventDefault", (last(page, "state") or {}).get("settings") == "speed = 6", last(page, "state"))

            for name, moves, finding in (("passing", "by itself", "drag-not-counted"), ("racing", "on every animation frame", "drag-not-counted"),
                                         ("stopping", "on every animation frame and stops the wheel", "stopped-scroll-counted")):
                frame = show(name, None)
                frame.locator("#c").hover()
                page.mouse.wheel(0, 200)
                page.wait_for_timeout(1300)
                scrolled = frame.evaluate("scrollY")
                case(finding, "scrolling past a view that moves %s doesn't set it" % moves, scrolled and not last(page, "state"), "scrolled %s, %s" % (scrolled, last(page, "state")))

            for name, moves in (("hovered", "on every animation frame"), ("ticking", "on a timer"), ("animated", "on its CSS animation's events"), ("messaged", "on messages to itself"),
                                ("caught", "on messages to itself, from a capture listener on the window,"),
                                ("caught-old", "on messages to itself, from a capture listener on the window with cancelBubble,"),
                                ("caught-resent", "on messages to itself, from a capture listener on the window that sends its own mousemove,")):
                frame = show(name, None)
                box = frame.locator("#c").bounding_box()
                for i in range(100):
                    page.mouse.move(box["x"] + 20 + 2 * i, box["y"] + 50)
                    page.wait_for_timeout(7)
                page.wait_for_timeout(1300)
                case("stopped-scroll-counted", "moving the mouse over a view that moves %s and stops mousemove doesn't set it" % moves,
                     not last(page, "state"), last(page, "state"))

            for name, where in (("shared", "the element"), ("caught-shared", "the window, in the capture phase,")):
                frame = show(name, None)
                frame.locator("#c").hover()
                page.wait_for_timeout(1300)
                case("stopped-scroll-counted", "what a second listener on %s sets counts, though the first one stops mousemove" % where,
                     (last(page, "state") or {}).get("settings") == "speed = 6", last(page, "state"))

            finger = browser.new_context(has_touch=True).new_page()
            finger.goto(sb.url(root, "s", "host"))
            cdp = finger.context.new_cdp_session(finger)

            def swipe(name, dx, dy):
                """Moves a finger from the canvas's left part, and gives what the host was told and how far the view scrolled."""
                finger.evaluate("n => show(`frames/${n}.html`)", name)
                wait_for(lambda: last(finger, "ready"), 15, "%s never became ready" % name)
                finger.evaluate("host(false, null)")
                finger.wait_for_timeout(250)
                box = finger.frame_locator("iframe").locator("#c").bounding_box()
                at = lambda i: [{"x": box["x"] + 30 + dx * i / 10, "y": box["y"] + 80 + dy * i / 10}]
                cdp.send("Input.dispatchTouchEvent", {"type": "touchStart", "touchPoints": at(0)})
                for i in range(1, 11):
                    cdp.send("Input.dispatchTouchEvent", {"type": "touchMove", "touchPoints": at(i)})
                    finger.wait_for_timeout(20)
                cdp.send("Input.dispatchTouchEvent", {"type": "touchEnd", "touchPoints": []})
                finger.wait_for_timeout(1300)
                return (last(finger, "state") or {}).get("settings"), finger.frames[1].evaluate("scrollY")

            seen = swipe("dragged", 200, 0)
            case("drag-not-counted", "a finger's drag on the canvas counts", seen[0] == "speed = 7", seen)
            seen = swipe("followed", 200, 0)
            case("drag-not-counted", "a finger's drag read from touchmove counts without preventDefault", seen[0] == "speed = 7", seen)
            for name in ("passing", "racing"):
                seen = swipe(name, 0, -80)
                case("drag-not-counted", "a finger that scrolls past a %s view doesn't count" % name, seen[0] is None and seen[1] > 0, seen)
            finger.context.close()

            for i, (name, (finding, _, right)) in enumerate(WORDS.items()):
                frame = show("w%d" % i, None)
                frame.evaluate("htmlChannel.stateChanged()")
                page.wait_for_timeout(250)
                words = last(page, "state")["settings"]
                case(finding, name + " in words", right(words), repr(words[-60:]))

            frame = show("c%d" % list(CASES).index("a slider next to a text too long to keep"), None)
            frame.locator("#t").click()
            page.wait_for_timeout(250)
            case("script-changes-missed", "a click that changes nothing isn't reported", not last(page, "state"), last(page, "state"))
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
