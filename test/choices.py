"""Multi-choice questions, limits, "none" and rankings (CONVENTION, Several answers).

  .venv/bin/python test/choices.py

Checkboxes sharing an ID answer with the list of their values, the same after a
reload, a revision taken in place, in an offline copy and in Download; links,
kit attributes and folds read each pick; and every mistake in the markup is a `choice` error.
"""
import json, pathlib, subprocess
from playwright.sync_api import sync_playwright, expect
from support import REPO, WAIT_MS, Sandbox, entries, fail, run, wait_for, write_page

PORT = 18802
S = "choices"

HEAD = """<!doctype html><html lang="en"><head><meta charset="utf-8">
<link rel="stylesheet" href="/_kit/decide.css">
<script src="/_kit/boot.js"></script>
<script type="module" src="/_kit/decide.mjs"></script>
</head><body>
<div id="decide-offline" style="position:sticky;top:0">offline</div>
"""
DONE = '<button data-decision="status" data-choice="done">Done</button></body></html>'


def box(id, value, text, attrs=""):
    return '<label%s><input type="checkbox" data-decision="%s" value="%s"> %s</label>\n' % (attrs, id, value, text)


def question(id, title, body, attrs=""):
    return ('<section data-question="%s" %s><h2>%s</h2>\n%s<button data-clear="%s">Clear</button>\n'
            '<textarea data-decision="%s-note"></textarea></section>\n' % (id, attrs, title, body, id, id))


SIGNALS = [("review", "Review", ' data-value="1"'), ("return", "Return", ' data-value="2"'), ("cold", "Cold", "")]
NONE = '<label><input type="checkbox" data-decision="signals" value="none" data-none> None of these</label>\n'


def signals(options=SIGNALS, limit=2):
    return question("signals", "Signals", "".join(box("signals", *o) for o in options) + NONE, 'data-max="%d"' % limit)


GOALS = question("goals", "Goals", box("goals", "speed", "Speed") + box("goals", "safety", "Safety")
                 + box("goals", "cost", "Cost"), "data-rank")
LINKS = """<script type="application/json" id="hc-moot">
{"signals=cold": {"when": "goals=cost", "reason": "you ranked Cost"},
 "after": {"when": "signals=return"}}
</script>
<section data-question="after"><h2>After</h2><button data-decision="after" data-choice="y">Y</button></section>
<p><b id="text" data-text-of="signals"></b> / <b id="rank" data-text-of="goals"></b> / <b id="sum" data-sum="signals"></b>
<i id="when-review" data-show-when="signals=review">r</i> <i id="when-return" data-show-when="signals=return">t</i>
<i id="when-empty" data-show-when="signals=">e</i></p>
<label><input type="checkbox" data-decision="lone" value="yes"> A yes/no box with a value</label>
"""


def picks_page(sig=None, goals=GOALS):
    return HEAD + "<h1>Picks</h1>\n" + (sig or signals()) + goals + LINKS + DONE


def cb(page, id, value):
    return page.locator('input[data-decision="%s"][value="%s"]' % (id, value))


def ticked(page, id):
    return page.evaluate("id => [...document.querySelectorAll(`input[data-decision=${id}]`)].filter(e => e.checked).map(e => e.value)", id)


def places(page):
    return page.evaluate("""() => Object.fromEntries([...document.querySelectorAll('input[data-decision=goals]')]
      .filter(e => e.dataset.hcPlace).map(e => [e.value, [e.dataset.hcPlace, e.getAttribute('aria-description')]]))""")


def line(page, id):
    return page.locator('.hc-picks-line[data-hc-picks="%s"]' % id).text_content()


def eq(got, want, what):
    if got != want:
        fail("%s: %r, not %r" % (what, got, want))


def main():
    sb = Sandbox(PORT)
    try:
        root = sb.project("proj")

        def cli(*args):
            return subprocess.run(["bb", "-m", "html-channel.cli", *args, "--root", str(root)],
                                  cwd=REPO, env=sb.env(), capture_output=True, text=True)

        def saved(id, page="p"):
            es = [e["value"] for e in entries(root, S) if e["id"] == id and e["page"] == page]
            return es[-1] if es else "nothing saved"

        def expect_saved(id, want, page="p"):
            wait_for(lambda: saved(id, page) == want, 4, "saved %s: %r, not %r" % (id, saved(id, page), want))

        def errors(page):
            return [e["message"] for e in json.loads(cli("decisions", "%s/%s" % (S, page)).stdout)["errors"]
                    if e["kind"] == "choice"]

        write_page(root, S, "p", picks_page())
        sb.serve(root)
        with sync_playwright() as pw:
            browser = pw.chromium.launch()

            def open_page(name):
                p = browser.new_page()
                p.goto(sb.url(root, S, name))
                expect(p.locator("#decide-offline")).to_be_hidden(timeout=WAIT_MS)
                return p

            page = open_page("p")
            picks(page, saved, expect_saved, entries, root)
            revisions(page, root, expect_saved)
            offline(browser, cli)
            asks(page, root, cli)
            page.close()

            mistakes(open_page, root, errors)
            if errors("p"):
                fail("a sound page reports %s" % errors("p"))
            print("ok: a sound page reports no choice error")
            browser.close()
    finally:
        sb.close()


def picks(page, saved, expect_saved, entries, root):
    # 1.1: page order, whatever order they are ticked in
    cb(page, "signals", "return").check()
    cb(page, "signals", "review").check()
    expect_saved("signals", ["review", "return"])
    # 2.1, 2.3, 2.4: terms match each pick; text-of lists them; sum adds them
    eq([page.locator(s).is_visible() for s in ("#when-review", "#when-return", "#when-empty")], [True, True, False], "show-when")
    eq((page.locator("#text").text_content(), page.locator("#sum").text_content()), ("Review, Return", "3"), "text-of, sum")
    # 2.7: the reason the kit writes
    eq(page.locator("[data-question=after] .hc-moot-reason").text_content(), "Moot: “Signals” includes “Return”", "written reason")
    print("ok: a multi-choice saves its picks in page order; terms, text-of, sum and written reasons read each")

    # 1.2, 1.2.1, 1.3.1: at the limit, by mouse, keyboard and script
    eq(line(page, "signals"), "2 of 2 picked. Untick one to pick another.", "line at the limit")
    before = len(entries(root, S))
    if cb(page, "signals", "cold").is_enabled() or not cb(page, "signals", "none").is_enabled():
        fail("at the limit, Cold must be blocked and None not")
    page.locator("label", has_text="Cold").click(force=True)
    page.evaluate("""() => { const c = document.querySelector('input[value=cold]'); c.checked = true;
                             c.dispatchEvent(new Event('change', {bubbles: true})); }""")
    page.wait_for_timeout(300)
    eq((ticked(page, "signals"), len(entries(root, S))), (["review", "return"], before), "a tick over the limit")
    # 1.3: none and the others clear each other
    cb(page, "signals", "none").check()
    expect_saved("signals", ["none"])
    eq((ticked(page, "signals"), line(page, "signals")), (["none"], ""), "None ticked")
    cb(page, "signals", "review").focus()
    page.keyboard.press("Space")
    expect_saved("signals", ["review"])
    eq(line(page, "signals"), "1 of 2 picked", "line under the limit")
    print("ok: data-max blocks a third tick, not None; None and the others clear each other")

    # 1.1.1: never an empty list
    cb(page, "signals", "review").uncheck()
    expect_saved("signals", None)
    if not page.locator("#when-empty").is_visible():
        fail("signals= doesn't hold with nothing ticked")
    cb(page, "signals", "review").check()
    page.click("[data-clear=signals]")
    expect_saved("signals", None)
    eq(ticked(page, "signals"), [], "after Clear")
    if any(e["value"] == [] for e in entries(root, S)):
        fail("an empty list was saved")
    # 1.1.3: alone on its ID, a box with a value is a yes/no box
    page.check("[data-decision=lone]")
    expect_saved("lone", True)
    page.uncheck("[data-decision=lone]")
    expect_saved("lone", False)
    print("ok: nothing ticked saves null, never []; a lone box with a value saves true or false")

    # 1.4: ranked in the order ticked
    for v in ("safety", "cost", "speed"):
        cb(page, "goals", v).check()
    expect_saved("goals", ["safety", "cost", "speed"])
    eq(places(page), {"safety": ["1", "ranked 1"], "cost": ["2", "ranked 2"], "speed": ["3", "ranked 3"]}, "places")
    # 2.2: a moot option greys, and can still be picked
    eq(page.locator("label.hc-moot-option").text_content().strip(), "Cold", "the moot option")
    cb(page, "signals", "cold").check()
    expect_saved("signals", ["cold"])
    cb(page, "goals", "safety").uncheck()
    expect_saved("goals", ["cost", "speed"])
    eq(places(page), {"cost": ["1", "ranked 1"], "speed": ["2", "ranked 2"]}, "renumbered places")
    eq((page.locator("#rank").text_content(), line(page, "goals")), ("1. Cost, 2. Speed",) * 2, "ranking text")
    eq(page.locator("#text").text_content(), "Cold", "text-of a moot pick")
    print("ok: a ranking keeps the order ticked and renumbers; a moot option can still be picked")

    page.reload()
    expect(page.locator("#decide-offline")).to_be_hidden(timeout=WAIT_MS)
    wait_for(lambda: ticked(page, "signals") == ["cold"], 4, "reload shows %s" % ticked(page, "signals"))
    eq(places(page), {"cost": ["1", "ranked 1"], "speed": ["2", "ranked 2"]}, "places after a reload")
    print("ok: a reload shows exactly the saved picks and places")


def revisions(page, root, expect_saved):
    page.evaluate("window.__marker = 'kept'")
    # 2.6, 1.1.2: options reordered in place; the ticks stay on their options, and Goals' order stays
    write_page(root, S, "p", picks_page(signals(list(reversed(SIGNALS)))))
    page.wait_for_function("document.querySelector('[data-decision=signals]').value === 'cold'", timeout=4000)
    wait_for(lambda: cb(page, "signals", "cold").get_attribute("data-state") == "carried", 4, "Signals changed, so its answer is carried")
    eq((page.evaluate("window.__marker"), ticked(page, "signals")), ("kept", ["cold"]), "after a revision in place")
    eq(places(page), {"cost": ["1", "ranked 1"], "speed": ["2", "ranked 2"]}, "places after a revision")
    eq(cb(page, "goals", "cost").get_attribute("data-state"), "saved", "Goals didn't change, so its answer")
    ids = page.evaluate("[...document.querySelectorAll('input[data-decision=signals]')].map(e => e.id)")
    eq(ids, ["signals--cold", "signals--return", "signals--review", "signals--none"], "element ids")

    # 1.2.2: a revision lowers the limit below the picks
    cb(page, "signals", "return").check()
    expect_saved("signals", ["cold", "return"])
    write_page(root, S, "p", picks_page(signals(limit=1)))
    wait_for(lambda: line(page, "signals") == "2 picked, at most 1", 4, "line over the limit: %s" % line(page, "signals"))
    wait_for(lambda: cb(page, "signals", "cold").get_attribute("data-state") == "carried", 4, "over the limit: not carried")
    eq((ticked(page, "signals"), cb(page, "signals", "review").is_enabled()), (["return", "cold"], False), "over the limit")
    cb(page, "signals", "return").uncheck()
    cb(page, "signals", "cold").uncheck()
    cb(page, "signals", "review").check()
    expect_saved("signals", ["review"])
    print("ok: a revision in place keeps ticks on their options; a lowered limit keeps the picks and blocks more")

    # 1.1.4: a single choice that becomes a multi-choice
    radios = question("evict", "Eviction", "".join('<label><input type="radio" name="e" data-decision="evict" value="%s"> %s</label>' % (v, v)
                                                   for v in ("lru", "lfu")))
    write_page(root, S, "p", picks_page(goals=GOALS + radios))
    page.wait_for_selector("input[type=radio][value=lru]", timeout=4000)
    page.check("input[value=lru]")
    expect_saved("evict", "lru")
    write_page(root, S, "p", picks_page(goals=GOALS + question("evict", "Eviction", box("evict", "lru", "lru") + box("evict", "lfu", "lfu"))))
    page.wait_for_selector("input[type=checkbox][value=lru]", timeout=4000)
    wait_for(lambda: ticked(page, "evict") == ["lru"] and cb(page, "evict", "lru").get_attribute("data-state") == "carried",
             4, "the old single answer shows %s" % ticked(page, "evict"))
    cb(page, "evict", "lfu").check()
    expect_saved("evict", ["lru", "lfu"])
    print("ok: an answer from when the question was a single choice shows as one tick")


def offline(browser, cli):
    r = cli("export", "%s/p" % S)
    if r.returncode != 0:
        fail("export failed: %s" % r.stderr)
    ctx = browser.new_context(accept_downloads=True)
    ctx.route("http*://**/*", lambda route: route.abort())
    page = ctx.new_page()
    url = pathlib.Path(json.loads(r.stdout)["path"]).as_uri()
    page.goto(url)
    expect(page.locator(".hc-download-button")).to_be_visible(timeout=WAIT_MS)
    cb(page, "goals", "speed").check()
    cb(page, "goals", "safety").check()
    cb(page, "evict", "lfu").check()
    page.reload()
    expect(page.locator(".hc-download-button")).to_be_visible(timeout=WAIT_MS)
    wait_for(lambda: places(page) == {"speed": ["1", "ranked 1"], "safety": ["2", "ranked 2"]}, 4, "offline places: %s" % places(page))
    with page.expect_download() as d:
        page.click(".hc-download-button")
    got = json.loads(cli("decisions", "--file", str(d.value.path())).stdout)["decisions"]
    eq((got["goals"]["value"], got["evict"]["value"]), (["speed", "safety"], ["lfu"]), "the downloaded answers")
    ctx.close()
    print("ok: an offline copy keeps picks and order over a reload, and Download holds them")


def ask(page, root, cli, name, anchor, text):
    """Asks `text` in `anchor`'s fold and answers it there; returns the ask as the agent gets it."""
    panel = page.locator('.hc-ask[data-ask-panel="%s"]' % anchor)
    page.evaluate("""a => { const p = document.querySelector(`[data-ask-panel="${a}"]`); p.hidden = false; }""", anchor)
    panel.locator(".hc-ask-text").fill(text)
    panel.locator(".hc-ask-send").click()

    def open_asks():
        return json.loads(cli("decisions", "%s/%s" % (S, name)).stdout)["asks"]
    wait_for(lambda: open_asks(), 8, "the ask on %s didn't arrive" % anchor)
    a = open_asks()[0]
    patch = root / "patch.json"
    patch.write_text(json.dumps([{"op": "answer", "ask": a["ask"], "anchor": anchor, "body": "<p>Because.</p>"},
                                 {"op": "resolve", "ask": a["ask"], "by": [anchor]}]))
    r = cli("answer", "%s/%s" % (S, name), str(patch))
    if r.returncode != 0:
        fail("answering %s: %s" % (anchor, r.stderr))
    expect(panel.locator(".hc-ask-answer")).to_contain_text("Because.", timeout=WAIT_MS)
    return a


def asks(page, root, cli):
    # 2.5, 1.4.3: each option has a fold, and its name has no place in it
    a = ask(page, root, cli, "p", "goals=cost", "Why?")
    eq((a["anchor"], a["context"]["option"], a["context"]["answer"]), ("goals=cost", "Cost", ["cost", "speed"]), "the ask")
    folds = page.locator("[data-question=signals] .hc-ask-toggle").count()
    eq((folds, page.locator('[data-ask-panel^="lone="]').count()), (5, 0), "folds: four options and the question; none on a lone box")
    r = root / "bad.json"
    r.write_text(json.dumps([{"op": "answer", "anchor": "goals=nope", "body": "x"}]))
    if "has no box nope" not in cli("answer", "%s/p" % S, str(r)).stderr:
        fail("an answer on an option that isn't there: %s" % cli("answer", "%s/p" % S, str(r)).stderr)
    print("ok: each option takes asks and answers in its own fold")

    # 2.2: Done reports the moot pick
    page.locator('[data-ask-panel="goals=cost"]').evaluate("p => p.hidden = true")
    cb(page, "signals", "review").uncheck()
    cb(page, "signals", "cold").check()
    page.click("button[data-choice=done]")
    wait_for(lambda: json.loads(cli("decisions", "%s/p" % S).stdout)["done"], 6, "Done wasn't recorded")
    d = json.loads(cli("decisions", "%s/p" % S).stdout)["decisions"]
    eq((d["signals"]["value"], d["moot"]["value"].get("signals=cold")), (["cold"], "you ranked Cost"), "a moot pick on Done")
    print("ok: a moot pick is in the answer and in moot")


def mistakes(open_page, root, errors):
    two = lambda id, a="a", b="b": box(id, a, a) + box(id, b, b)
    cases = [
        ("no value", question("m1", "M", two("m1") + '<label><input type="checkbox" data-decision="m1"> c</label>'), "m1", "have no value"),
        ("a repeated value", question("m2", "M", two("m2", "a", "a") + box("m2", "b", "b")), "m2", 'more than one box has the value "a"'),
        ("another control on the ID", question("m3", "M", two("m3") + '<input data-decision="m3">'), "m3", "another kind of control"),
        ("a bad data-max", question("m4", "M", two("m4"), 'data-max="two"'), "m4", 'data-max="two"'),
        ("data-rank without a multi-choice", question("m5", "M", '<input data-decision="m5">', "data-rank"), "m5", "only work on two or more"),
        ("data-none on a lone box", question("m6", "M", '<input type="checkbox" data-decision="m6" data-none>'), "m6", "data-none, which only"),
        ("two none boxes", question("m7", "M", two("m7").replace('value=', 'data-none value=')), "m7", "more than one box is marked data-none"),
    ]
    write_page(root, S, "bad", HEAD + "".join(c[1] for c in cases) + DONE)
    page = open_page("bad")
    wait_for(lambda: len(errors("bad")) >= len(cases), 8, "%d of %d mistakes reported: %s" % (len(errors("bad")), len(cases), errors("bad")))
    got = errors("bad")
    for name, _, id, text in cases:
        hits = [m for m in got if '"%s"' % id in m and text in m]
        if len(hits) != 1:
            fail("%s: %d errors match, in %s" % (name, len(hits), got))
    eq(len(got), len(cases), "errors, one per mistake: %s" % got)
    eq(page.evaluate("[...document.querySelectorAll('[data-decision=m1],[data-decision=m2]')].filter(e => e.type === 'checkbox').map(e => e.disabled)"),
       [False, False, True, True, True, False], "boxes that can't be told apart are disabled")
    cb(page, "m4", "a").check()
    cb(page, "m4", "b").check()
    eq(ticked(page, "m4"), ["a", "b"], "a bad data-max sets no limit")
    page.close()
    print("ok: each mistake is one choice error naming its question")


if __name__ == "__main__":
    run(main)
