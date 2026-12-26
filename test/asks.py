"""Asking in place (CONVENTION, Asking in place).

  .venv/bin/python test/asks.py

The kit adds a folded "more…" fold to every data-question container and every
option, except where the nearest data-ask is "off", in diffs, on Done and in offline copies.
An ask is recorded as id "ask"; the agent answers with `html-channel answer`,
and the page applies the answers file in place: no reload, no lost focus, caret,
scroll or unsent typing. Anything else an answer changes is a rewrite, which
the page takes by morph, keeping open folds and their typing. Answers carry to
a new revision; Done records the asks
still open; an offline copy shows the answers read-only. Questions without a
container and controls using a reserved id are reported.
"""
import json, subprocess, time
from playwright.sync_api import sync_playwright, expect
from support import REPO, Sandbox, entries, fail, run, wait_for, write_page

PORT = 18798

HEAD = """<!doctype html><html lang="en"><head><meta charset="utf-8">
<link rel="stylesheet" href="/_kit/decide.css">
<script src="/_kit/boot.js"></script>
<script type="module" src="/_kit/decide.mjs"></script>
<meta name="hc-libs" content="mermaid">
<meta name="hc-repo" content="name=kit; root=%s">
</head><body>
<div id="decide-offline" style="position:sticky;top:0">offline</div>
""" % REPO

PAGE = HEAD + """<h1>%s</h1>
<section data-question="evict"><h2>Eviction</h2>
  <p data-part="why">LRU is simple.</p>
  <div class="opt"><label><input type="radio" name="evict" data-decision="evict" value="lru"> LRU</label><p>Recent wins.</p></div>
  <div class="opt"><label><input type="radio" name="evict" data-decision="evict" value="lfu"> LFU</label><p>Frequent wins.</p></div>
  <button data-clear="evict">Clear</button>
  <textarea data-decision="evict-note"></textarea>
</section>
<section data-question="%s"><h2>Cache</h2>
  <p><button data-decision="%s" data-choice="redis">Redis</button><button data-decision="%s" data-choice="inproc">In-process</button></p>
  <div data-ask-slot="%s=inproc"></div>
</section>
<section data-question="quiet" data-ask="off"><h2>Quiet</h2>
  <button data-decision="quiet" data-choice="yes">Yes</button>
  <p data-ask="on"><button data-decision="quiet" data-choice="no">No</button>
    <span data-ask="off"><button data-decision="quiet" data-choice="later">Later</button></span></p>
</section>
<p data-ask="off">How sure? <label><input type="radio" name="evict-confidence" data-decision="evict-confidence" value="low"> Low</label></p>
<div style="height:1600px"></div>
<label>Budget <input data-decision="budget"></label>
<pre data-diff="d1" data-hunk-choices="accept reject">--- a/x.txt
+++ b/x.txt
@@ -1 +1 @@
-old
+new
</pre>
<textarea id="scratch" data-decision="notes"></textarea>
<p><button data-decision="status" data-choice="done">Done</button></p>
</body></html>"""

RESERVED = HEAD + """<h1>reserved</h1>
<section data-question="ok"><h2>OK</h2><input data-decision="ok"></section>
<label><input type="radio" name="d" data-decision="deeper" value="a"> A</label>
<input data-decision="status">
<button data-decision="status" data-choice="done">Done</button>
</body></html>"""


def page_html(title="v1", cache="cache"):
    return PAGE % (title, cache, cache, cache, cache)


def cli(sb, *args):
    r = subprocess.run(["bb", "-m", "html-channel.cli", *args], cwd=REPO, env=sb.env(),
                       capture_output=True, text=True, timeout=60)
    return r.returncode, r.stdout, r.stderr


def answer(sb, root, s, page, patch):
    f = sb.dir / ("patch-%d.json" % time.time_ns())
    f.write_text(json.dumps(patch))
    code, out, err = cli(sb, "answer", "%s/%s" % (s, page), str(f), "--root", str(root))
    if code != 0:
        fail("answer refused: %s" % err)
    return json.loads(out)


def asks_sent(root, s, page):
    return [e["value"] for e in entries(root, s) if e["page"] == page and e["id"] == "ask"]


def errors_of(sb, root, s, page, kind):
    code, out, err = cli(sb, "decisions", "%s/%s" % (s, page), "--root", str(root))
    return [e["message"] for e in json.loads(out)["errors"] if e["kind"] == kind]


def folds(sb, root, s, browser):
    page = browser.new_page()
    page.goto(sb.url(root, s, "p"))
    expect(page.locator("#decide-offline")).to_be_hidden(timeout=4500)
    # questions evict, cache; options lru, lfu, redis, inproc; quiet is off but for its option no;
    # Done, Clear, hunk choices and evict's confidence get none
    expect(page.locator(".hc-ask-toggle")).to_have_count(7)
    for anchor in ["evict", "evict=lru", "evict=lfu", "cache", "cache=redis", "cache=inproc", "quiet=no"]:
        expect(page.locator('[data-ask-panel="%s"]' % anchor)).to_have_count(1)
        expect(page.locator('[data-ask-panel="%s"]' % anchor)).to_be_hidden()
    if page.locator('.hc-diff .hc-ask-toggle, [data-ask-panel="quiet"], [data-ask-panel="quiet=yes"], [data-ask-panel="quiet=later"], [data-ask-panel^="evict-confidence"]').count():
        fail("a fold in a diff or where the nearest data-ask is off")
    # placement: a radio's panel after its option card, a button row's after the row, a slot's in the slot
    if not page.evaluate("""() => {
        const lru = document.querySelector('[value=lru]').closest('.opt');
        const row = document.querySelector('[data-choice=redis]').closest('p');
        return lru.nextElementSibling.matches('[data-ask-panel="evict=lru"]')
            && row.nextElementSibling.matches('[data-ask-panel="cache=redis"]')
            && document.querySelector('[data-ask-slot] > [data-ask-panel="cache=inproc"]') !== null
            && document.querySelector('[data-question=evict] > [data-ask-panel=evict]') !== null; }"""):
        fail("folds are not where they belong")
    print("ok: folds on every question and option, none where the nearest data-ask is off, in diffs or on Done; placed by line and slot")
    return page


def ask_and_answer(sb, root, s, page):
    page.locator('label:has([value=lru]) + .hc-ask-toggle').click()
    panel = page.locator('[data-ask-panel="evict=lru"]')
    expect(panel).to_be_visible()
    panel.locator(".hc-ask-text").fill("Why not ARC?")
    panel.locator(".hc-ask-send").click()
    wait_for(lambda: asks_sent(root, s, "p"), 5, "the ask was not recorded")
    a = asks_sent(root, s, "p")[0]
    if (a["anchor"], a["kind"], a["text"]) != ("evict=lru", "ask", "Why not ARC?"):
        fail("ask recorded as %r" % a)
    if a["context"].get("question") != "Eviction" or a["context"].get("option") != "LRU":
        fail("ask context %r" % a["context"])
    expect(panel.locator(".hc-ask-status")).to_have_text("Sent: the answer appears here", timeout=4500)
    code, out, _ = cli(sb, "wait", "%s/p" % s, "--root", str(root))
    st = json.loads(out)
    if st["status"] != "asks" or [x["ask"] for x in st["asks"]] != [a["ask"]]:
        fail("wait: %s %s" % (st["status"], st["asks"]))
    print("ok: an ask is recorded with its anchor and context, and wait exits with status asks")

    # the reader is mid-sentence in a field further down, scrolled away from the fold
    page.evaluate("window.__marker = 'no reload'")
    scratch = page.locator("#scratch")
    scratch.scroll_into_view_if_needed()
    scratch.click()
    page.keyboard.type("half a thought")
    page.evaluate("document.querySelector('#scratch').setSelectionRange(4, 4)")
    # the reader's place is what they see: content inserted above the view grows scrollY
    # while scroll anchoring keeps the field where it was on screen
    place = ("[Math.round(document.querySelector('#scratch').getBoundingClientRect().top), document.activeElement.id,"
             " document.activeElement.value, document.activeElement.selectionStart]")
    before = page.evaluate(place)
    r = answer(sb, root, s, "p", [
        {"op": "answer", "ask": a["ask"], "anchor": "evict=lru",
         "body": "<p>ARC needs <code data-src=\"kit:bb.edn\">more state</code>.</p>"
                 "<pre data-viz=\"mermaid\">flowchart LR\n  A--&gt;B</pre>"
                 "<pre data-lang=\"clojure\">(inc 1)</pre>"
                 "<figure data-diff=\"ans\"><pre data-diff-old>a\n</pre><pre data-diff-new>b\n</pre></figure>"},
        {"op": "resolve", "ask": a["ask"], "by": ["evict=lru"]}])
    if (r["version"], r["asks"]) != (1, []):
        fail("answer returned %r" % r)
    expect(panel.locator(".hc-ask-answer")).to_have_count(1, timeout=3000)
    page.wait_for_timeout(300)
    after = page.evaluate(place)
    # scrolling lands on whole pixels, so the field may shift by less than one
    if abs(after[0] - before[0]) > 1 or after[1:] != before[1:] or page.evaluate("window.__marker") != "no reload":
        fail("the answer moved the reader: %r -> %r" % (before, after))
    if any(e["id"] == "notes" for e in entries(root, s)):
        fail("unsent typing was saved by the answer's arrival")
    if page.evaluate("document.querySelector('#scratch').value") != "half a thought":
        fail("unsent typing lost")
    print("ok: the answer lands within a poll; no reload; focus, caret, scroll and unsent typing unchanged")

    expect(panel.locator(".hc-ask-status")).to_have_text("Answered", timeout=3000)
    expect(panel.locator("svg")).to_have_count(1, timeout=15000)
    expect(panel.locator(".hc-diff")).to_have_count(1, timeout=5000)
    expect(panel.locator("pre[data-hl]")).to_have_count(1, timeout=5000)
    expect(panel.locator("a[data-src]:has(code), code[data-src-linked]")).not_to_have_count(0)
    print("ok: the answer's Mermaid, diff, highlighting and code link render")

    # badges: the answer, hidden in a closed fold, shows "new" on the toggle until seen
    expect(panel.locator(".hc-ask-answer")).to_have_attribute("data-ask-badge", "new")
    panel.locator(".hc-ask-answer").scroll_into_view_if_needed()
    expect(panel.locator(".hc-ask-answer")).not_to_have_attribute("data-ask-badge", "new", timeout=4000)
    page.reload()
    expect(page.locator('[data-ask-panel="evict=lru"] .hc-ask-answer')).to_have_count(1, timeout=4500)
    if page.locator('[data-ask-panel="evict=lru"] [data-ask-badge]').count():
        fail("a seen answer is badged again after a reload")
    expect(page.locator('label:has([value=lru]) + .hc-ask-toggle')).to_have_text("more… (1)")
    print("ok: badges clear once seen and stay cleared over a reload; the toggle counts the thread")
    return page


LFU = """<div class="opt"><label><input type="radio" name="evict" data-decision="evict" value="lfu"> LFU</label><p>Frequent wins.</p></div>"""
ARC = """<div class="opt"><label><input type="radio" name="evict" data-decision="evict" value="arc"> ARC</label><p>Adapts.</p></div>"""


def rewrite_in_place(sb, root, s, page):
    # 0.10's addOption and revise are refused: changing the page is a rewrite
    for op in [{"op": "addOption", "question": "evict", "body": ARC},
               {"op": "revise", "question": "evict", "part": "why", "body": "x"}]:
        f = sb.dir / ("patch-%s.json" % op["op"])
        f.write_text(json.dumps([op]))
        code, _, err = cli(sb, "answer", "%s/p" % s, str(f), "--root", str(root))
        if code != 1 or "was removed in 1.0" not in err:
            fail("%s wasn't refused: %s %s" % (op["op"], code, err))

    # the reader is typing a question in an open fold when the agent rewrites the page
    page.evaluate("window.__marker = 'no reload'")
    page.locator('label:has([value=lru]) + .hc-ask-toggle').click()
    page.locator('[data-ask-panel="evict=lru"] .hc-ask-text').fill("and with scans?")
    write_page(root, s, "p", page_html().replace(LFU, LFU + ARC)
               .replace("LRU is simple.", "LRU is simple, <em>and</em> good enough."))
    expect(page.locator('[data-part=why] em')).to_have_count(1, timeout=3000)
    if page.evaluate("window.__marker") != "no reload":
        fail("the rewrite reloaded the page")
    arc = page.locator('[data-decision=evict][value=arc]')
    expect(arc).to_have_count(1)
    expect(page.locator('[data-ask-panel="evict=arc"]')).to_have_count(1)
    expect(page.locator('[data-ask-panel="evict=lru"]')).to_be_visible()
    expect(page.locator('[data-ask-panel="evict=lru"] .hc-ask-text')).to_have_value("and with scans?")
    expect(page.locator('[data-ask-panel="evict=lru"] .hc-ask-answer')).to_have_count(1)
    arc.check()
    wait_for(lambda: any(e["id"] == "evict" and e["value"] == "arc" for e in entries(root, s)), 5,
             "the rewrite's option saves no answer")
    print("ok: addOption and revise are refused; a rewrite adds the option and revises the part without a reload, "
          "keeping the open fold, its typing and its thread")

    code, _, err = cli(sb, "answer", "%s/p" % s, str(sb.dir / "nope.json"), "--root", str(root))
    if code != 1:
        fail("a missing patch file didn't fail")


def more_detail_and_done(sb, root, s, page):
    page.locator('[data-question=cache] > .hc-ask-bar .hc-ask-toggle').click()
    page.locator('[data-ask-panel=cache] .hc-ask-more').click()
    wait_for(lambda: any(a["kind"] == "more" for a in asks_sent(root, s, "p")), 5, "More detail was not recorded")
    more = [a for a in asks_sent(root, s, "p") if a["kind"] == "more"][0]
    if (more["anchor"], more["text"]) != ("cache", ""):
        fail("More detail recorded as %r" % more)
    page.locator("[data-decision=status][data-choice=done]").click()
    code, out, _ = cli(sb, "wait", "%s/p" % s, "--root", str(root))
    st = json.loads(out)
    reported = st["decisions"].get("asks", {}).get("value")
    if st["status"] != "done" or [x["ask"] for x in reported or []] != [more["ask"]]:
        fail("Done: status %s, asks reported %r" % (st["status"], reported))
    if [x["ask"] for x in st["asks"]] != [more["ask"]]:
        fail("Done: open asks %r" % st["asks"])
    print("ok: More detail is an ask of kind more; Done records the asks still open")
    expect(page.locator('[data-ask-panel=cache] .hc-ask-form')).to_be_hidden()
    expect(page.locator('[data-ask-panel=cache] .hc-ask-closed-note')).to_be_visible()
    expect(page.locator('[data-ask-panel=cache] .hc-ask-item')).to_have_count(1)
    page.reload()
    page.locator('[data-question=cache] > .hc-ask-bar .hc-ask-toggle').click()
    expect(page.locator('[data-ask-panel=cache] .hc-ask-closed-note')).to_be_visible(timeout=4500)
    expect(page.locator('[data-ask-panel=cache] .hc-ask-form')).to_be_hidden()
    print("ok: after Done the folds take no asks, also after a reload; their threads stay")
    return more


def carry(sb, root, s, browser, more):
    answer(sb, root, s, "p", [{"op": "answer", "ask": more["ask"], "anchor": "cache", "body": "<!-- a comment --><p>Redis is shared.</p>"},
                              {"op": "resolve", "ask": more["ask"], "by": ["cache"]}])
    write_page(root, s, "p", page_html("v2", "store"))
    page = browser.new_page()
    page.goto(sb.url(root, s, "p"))
    expect(page.locator('[data-ask-panel="evict=lru"] .hc-ask-answer')).to_have_count(1, timeout=4500)
    expect(page.locator('[data-ask-panel="evict=lru"] .hc-ask-earlier-mark')).to_have_count(1)
    expect(page.locator("#hc-ask-earlier .hc-ask-answer")).to_contain_text("Redis is shared.")
    print("ok: on a new revision answers stay under anchors that remain, marked earlier; the rest are listed")
    return page


def offline_copy(sb, root, s, browser):
    code, out, err = cli(sb, "export", "%s/p" % s, "--root", str(root))
    if code != 0:
        fail("export: %s" % err)
    path = json.loads(out)["path"]
    page = browser.new_page()
    page.goto("file://" + path)
    expect(page.locator('[data-ask-panel="evict=lru"] .hc-ask-answer')).to_have_count(1, timeout=4500)
    expect(page.locator('[data-ask-panel="evict=lru"]')).to_be_visible()
    if page.locator(".hc-ask-toggle:visible, .hc-ask-form").count():
        fail("an offline copy offers asking")
    if "<!--" in open(path).read().split('id="hc-asks">')[1].split("</script>")[0]:
        fail("the copy's answers JSON holds a raw <!--")
    expect(page.locator("#hc-ask-earlier .hc-ask-answer")).to_contain_text("Redis is shared.")
    print("ok: an offline copy shows the answers read-only, with nothing to ask in; a comment in an answer survives")


def reported(sb, root, s, browser):
    page = browser.new_page()
    page.goto(sb.url(root, s, "p"))
    expect(page.locator(".hc-ask-toggle").first).to_be_visible(timeout=4500)
    page.wait_for_timeout(2500)
    bare = errors_of(sb, root, s, "p", "ask")
    if not any('question "budget" has no data-question container' in m for m in bare):
        fail("a bare question wasn't reported: %r" % bare)
    if not any('data-ask="off"' in m for m in bare):
        fail("the report doesn't say how to turn asking off: %r" % bare)
    if any('"evict-confidence"' in m for m in bare):
        fail("a control with asking off reported as a bare question: %r" % bare)
    if any('"notes"' in m or '"d1.' in m for m in bare):
        fail("notes or hunk choices reported as bare questions: %r" % bare)
    write_page(root, s, "r", RESERVED)
    page.goto(sb.url(root, s, "r"))
    page.wait_for_timeout(2500)
    res = errors_of(sb, root, s, "r", "reserved-id")
    if len(res) != 2 or not any('"deeper"' in m for m in res) or not any('"status"' in m for m in res):
        fail("reserved ids: %r" % res)
    print("ok: a question without a container and controls using reserved ids are reported")


def main():
    sb = Sandbox(PORT)
    try:
        root = sb.project("proj")
        s = "s1"
        write_page(root, s, "p", page_html())
        sb.serve(root)
        with sync_playwright() as pw:
            browser = pw.chromium.launch()
            page = folds(sb, root, s, browser)
            page = ask_and_answer(sb, root, s, page)
            rewrite_in_place(sb, root, s, page)
            more = more_detail_and_done(sb, root, s, page)
            carry(sb, root, s, browser, more)
            offline_copy(sb, root, s, browser)
            reported(sb, root, s, browser)
            browser.close()
    finally:
        sb.close()


run(main)
