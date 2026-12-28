"""The kit inside a sandboxed frame (/_kit/frame.js, /_kit/frame.mjs): controls, the
messages to and from the host, saved settings, what the frame can't do, the probe,
and every pattern in examples/patterns/ driven on a page and in a frame.

  .venv/bin/python test/frame.py

Mermaid and KaTeX load from jsDelivr, so this test needs network access.
"""
import re, shutil
from playwright.sync_api import sync_playwright, expect
from support import REPO, Sandbox, entries, fail, run, wait_for, write_page

PORT = 18791
PATTERNS = sorted(p for p in (REPO / "examples/patterns").glob("*.html") if "@" not in p.name)

# the policy a host is expected to give its frames (EXPLORABLE.md, In a sandboxed frame)
FRAME = """<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'self' 'unsafe-inline' 'unsafe-eval' https://cdn.jsdelivr.net; style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net; font-src https://cdn.jsdelivr.net data:; img-src data: blob:">
<meta name="hc-libs" content="mermaid katex">
<link rel="stylesheet" href="/_kit/decide.css">
<script src="/_kit/frame.js"></script>
</head><body>%s<script type="module" src="/_kit/frame.mjs"></script></body></html>"""

HOST = """<!doctype html><html><body><script>
  window.got = [];
  addEventListener("message", e => got.push({from: e.source === document.querySelector("iframe")?.contentWindow, origin: e.origin, ...e.data}));
  window.show = src => { got.length = 0; document.querySelector("iframe")?.remove();
    const f = document.createElement("iframe"); f.setAttribute("sandbox", "allow-scripts"); f.src = src;
    f.style = "width:700px;height:600px"; document.body.append(f); };
  window.host = (hidden, state) => document.querySelector("iframe").contentWindow.postMessage({hcFrame: "host", hidden, state}, "*");
</script></body></html>"""

DEMO = """<p>n = <span data-scrub="n" data-target="d" data-min="0" data-max="10" data-value="4">4</span></p>
<div data-instrument="d"><output id="o"></output><label>q <input id="q" type="range" min="0" max="9" value="1"></label>
<button type="button" id="b">count</button><output id="c">0</output></div>
<div data-timeline="d" data-duration="60"></div>
<pre data-viz="mermaid">graph TD; A-->B</pre><p><span data-viz="katex">x^2</span></p>
<figure data-statechart data-instrument="sc"><script type="application/json">{"id": "door", "initial": "open",
 "states": {"open": {"on": {"CLOSE": "closed"}}, "closed": {"on": {"OPEN": "open"}}}}</script></figure>
<script>
  let n = 0;
  const d = document.querySelector("[data-instrument=d]"), count = document.getElementById("c");
  d.addEventListener("hc-param", e => document.getElementById("o").textContent = "n" + e.detail.value);
  document.getElementById("b").onclick = () => { count.textContent = ++n; htmlChannel.saveState(n); };
  document.addEventListener("hc-restore", e => { n = e.detail.state; count.textContent = n; });
  window.tryAll = async () => {
    const tried = {};
    const attempt = async (name, f) => { try { await f(); tried[name] = "allowed"; } catch { tried[name] = "blocked"; } };
    await attempt("save", () => fetch("../_decisions", {method: "POST", body: "{}"}));
    await attempt("read", () => fetch("../secret.json"));
    await attempt("host", () => fetch("https://example.com/"));
    await attempt("parent", () => parent.document.title);
    await attempt("storage", () => localStorage.length);
    return tried;
  };
</script>"""


def fragment(pattern):
    m = re.search(r"<!-- interactive: start.*?-->(.*?)<!-- interactive: end -->", pattern.read_text(), re.S)
    return m[1] if m else fail("%s doesn't mark the part to copy" % pattern.name)


# the reader adds controls, so a new frame starts with fewer than were saved
GATES = """<div data-instrument="gates"><button id="add" type="button">Add a gate</button><div id="g"></div></div>
<script>
  let n = 0;
  const draw = () => { document.getElementById("g").innerHTML = "<label>gate <select><option>AND<option>OR</select></label>".repeat(n); };
  document.getElementById("add").onclick = () => { n++; draw(); htmlChannel.saveState({n}); };
  document.addEventListener("hc-restore", e => { n = e.detail.state.n; draw(); });
</script>"""


def last(page, type):
    return page.evaluate("t => got.filter(m => m.hcFrame === t).at(-1) ?? null", type)


def errors(page):
    return page.evaluate("got.filter(m => m.hcFrame === 'error').map(m => m.kind + ': ' + m.message)")


def main():
    sb = Sandbox(PORT)
    try:
        root = sb.project("proj")
        write_page(root, "s", "host", HOST)
        write_page(root, "s", "frames/demo", FRAME % DEMO)
        write_page(root, "s", "frames/broken", FRAME % ('<div data-instrument="dead"><button type="button">Dead</button></div>'
                                                        '<img src="https://example.com/x.png" alt="">'
                                                        "<script>setInterval(() => { throw new Error('again'); }, 5)</script>"))
        write_page(root, "s", "frames/gates", FRAME % GATES)
        (root / "s/secret.json").write_text("{}")
        for p in PATTERNS:
            write_page(root, "s", "frames/" + p.stem, FRAME % fragment(p))
        sb.serve(root)
        with sync_playwright() as pw:
            browser = pw.chromium.launch()
            page = browser.new_page()
            failed = []
            page.on("requestfailed", lambda r: failed.append(r.url))
            page.on("response", lambda r: failed.append(r.url) if r.status >= 400 and "favicon" not in r.url else None)
            page.goto(sb.url(root, "s", "host"))

            page.evaluate("show('frames/demo.html')")
            wait_for(lambda: last(page, "ready"), 15, "the frame never became ready")
            page.evaluate("host(false, null)")
            frame = page.frames[1]
            expect(frame.locator("#o")).to_have_text("n4")
            frame.locator("[data-scrub]").press("ArrowRight")
            expect(frame.locator("#o")).to_have_text("n5")
            expect(frame.locator(".hc-viz svg").first).to_be_visible(timeout=20000)
            expect(frame.locator(".katex").first).to_be_visible(timeout=20000)
            expect(frame.locator("[data-statechart] .hc-sc-chart svg")).to_be_visible(timeout=20000)
            if errors(page) or failed:
                fail("a frame with every kit part reported %s; failed requests %s" % (errors(page), failed))
            print("kit ok: scrub, Mermaid, KaTeX and a statechart work in the frame, with no failed request")

            if not last(page, "ready")["from"] or last(page, "ready")["origin"] != "null":
                fail("ready came from an unexpected sender: %s" % last(page, "ready"))
            frame.evaluate("document.body.append(Object.assign(document.createElement('div'), {style: 'height:300px'}))")
            actual = lambda: frame.evaluate("Math.ceil(document.documentElement.getBoundingClientRect().height)")
            try:
                wait_for(lambda: last(page, "height")["height"] == actual(), 5, "")
            except AssertionError:
                fail("the document is %s px high, the host was told %s" % (actual(), last(page, "height")))
            frame.locator("#b").press("Escape")
            wait_for(lambda: last(page, "leave"), 5, "Escape wasn't reported")
            print("messages ok: ready, height and leave reach the host, which can tell the sender")

            playing = frame.locator(".hc-tl-play")
            expect(playing).to_have_attribute("aria-label", "Pause")
            page.evaluate("host(true, null)")
            expect(playing).to_have_attribute("aria-label", "Play")
            page.evaluate("host(false, null)")
            expect(playing).to_have_attribute("aria-label", "Pause")
            frame.locator("#hc-pause").click()
            page.evaluate("host(true, null)")
            page.evaluate("host(false, null)")
            page.wait_for_timeout(200)
            expect(playing).to_have_attribute("aria-label", "Play")
            print("hidden ok: a hidden frame stops; shown again, it plays only if the reader hadn't paused it")

            page.evaluate("got.length = 0")
            frame.locator("#q").fill("3")
            page.wait_for_timeout(60)
            if not last(page, "state"):
                fail("a change isn't reported at once: a host that drops the frame now loses it")
            frame.locator("#q").fill("7")
            frame.locator("#b").click()
            frame.locator("#b").click()
            wait_for(lambda: (last(page, "state") or {"state": {}})["state"].get("own") == 2, 5, "the settings weren't reported")
            saved = last(page, "state")["state"]
            said = last(page, "state")["settings"]
            if " = " not in said or not said.endswith(", 2"):
                fail("the settings in words are %r" % said)
            page.evaluate("show('frames/demo.html')")
            wait_for(lambda: last(page, "ready"), 15, "the second frame never became ready")
            page.evaluate("s => host(false, s)", saved)
            frame = page.frames[1]
            expect(frame.locator("#o")).to_have_text("n5")
            expect(frame.locator("#q")).to_have_value("7")
            expect(frame.locator("#c")).to_have_text("2")
            print("state ok: a new frame given the saved state shows the scrub, the slider and the document's own state")

            page.evaluate("show('frames/gates.html')")
            wait_for(lambda: last(page, "ready"), 15, "the gates never became ready")
            page.evaluate("host(false, null)")
            gates = page.frames[1]
            gates.locator("#add").click()
            gates.locator("#add").click()
            gates.locator("select").nth(1).select_option("OR")
            wait_for(lambda: (last(page, "state") or {"state": {"controls": []}})["state"]["controls"] == ["AND", "OR"], 5,
                     "the added controls weren't reported")
            built = last(page, "state")["state"]
            page.evaluate("show('frames/gates.html')")
            wait_for(lambda: last(page, "ready"), 15, "the second gates never became ready")
            page.evaluate("s => host(false, s)", built)
            gates = page.frames[1]
            expect(gates.locator("select")).to_have_count(2)
            expect(gates.locator("select").nth(1)).to_have_value("OR")
            wait_for(lambda: last(page, "state"), 5, "a restored frame didn't say what it shows")
            if last(page, "state")["state"] != built:
                fail("the restored frame reports %s, saved was %s" % (last(page, "state")["state"], built))
            gates.evaluate("htmlChannel.saveState('x'.repeat(20000))")
            wait_for(lambda: errors(page), 5, "a state too large to keep wasn't reported")
            if "20002 characters" not in errors(page)[0] or gates.evaluate("htmlChannel.ownState.n") != 2:
                fail("after a state that is too large: %s" % errors(page))
            print("built ok: controls the reader added come back with their values; a state too large is refused aloud")

            page.evaluate("show('frames/demo.html')")
            wait_for(lambda: last(page, "ready"), 15, "the third demo never became ready")
            frame = page.frames[1]
            tried = frame.evaluate("tryAll()")
            if set(tried.values()) != {"blocked"} or entries(root, "s"):
                fail("the frame got out: %s, saved %s" % (tried, entries(root, "s")))
            print("isolation ok: saving, reading the session, another host, the parent and storage are all blocked")

            page.evaluate("show('frames/broken.html?_check=x')")
            wait_for(lambda: last(page, "probed"), 20, "the probe never finished")
            found = errors(page)
            if sum("again" in e for e in found) != 1 or not any(e.startswith("inert") for e in found) \
                    or not any("example.com" in e for e in found):
                fail("a broken frame reported %s" % found)
            print("errors ok: a repeated error is reported once, a blocked host is named, a dead control is inert")

            for p in PATTERNS:
                page.evaluate("n => show(`frames/${n}.html?_check=x`)", p.stem)
                wait_for(lambda: last(page, "probed"), 20, "%s: the probe never finished" % p.name)
                if errors(page):
                    fail("%s in a frame: %s" % (p.name, errors(page)))
            print("patterns ok in a frame: %d driven, all respond" % len(PATTERNS))
            browser.close()

        # on a page: the CI step that checks examples/*/*.html drives them too, where there is a Chrome
        import json, os
        if os.environ.get("HTML_CHANNEL_CHROME") or shutil.which("google-chrome") or shutil.which("chromium"):
            for p in PATTERNS:
                shutil.copy(p, root / "s" / p.name)
                chrome = os.environ.get("HTML_CHANNEL_CHROME")
                out, _ = sb.cli("check", "s/" + p.stem, "--root", str(root), stdout=-1, text=True,
                                env={"HTML_CHANNEL_CHROME": chrome} if chrome else {}).communicate(timeout=60)
                if json.loads(out)["errors"]:
                    fail("%s on a page: %s" % (p.name, json.loads(out)["errors"]))
            print("patterns ok on a page: the check reports nothing")

            write_page(root, "s", "relay", """<!doctype html><html><head><script src="/_kit/boot.js"></script></head><body>
<iframe sandbox="allow-scripts" src="frames/broken.html?_check=frame"></iframe>
<script>addEventListener("message", e => { if (e.data.hcFrame === "error") htmlChannel.reportError(e.data.kind, e.data.message); });</script></body></html>""")
            chrome = os.environ.get("HTML_CHANNEL_CHROME")
            out, _ = sb.cli("check", "s/relay", "--probe-ms", "4000", "--root", str(root), stdout=-1, text=True,
                            env={"HTML_CHANNEL_CHROME": chrome} if chrome else {}).communicate(timeout=60)
            if "inert" not in [e["kind"] for e in json.loads(out)["errors"]]:
                fail("a sandboxed frame's probe didn't run in a check: %s" % out)
            print("check ok: a page can probe its sandboxed frames within the check's time")
        lines = {p.name: p.read_text().count("\n") for p in PATTERNS if p.read_text().count("\n") >= 150}
        if len(PATTERNS) != 7 or lines:
            fail("expected 7 patterns under 150 lines, got %d; too long: %s" % (len(PATTERNS), lines))
    finally:
        sb.close()


if __name__ == "__main__":
    run(main)
