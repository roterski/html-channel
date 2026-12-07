"""Revisions without a reload (CONVENTION, Revising a page).

  .venv/bin/python test/morph.py

The server pushes a rewritten page down the tab's event stream, and the kit
morphs it in: no reload, the reader's answers, place and the kit's own furniture
kept, everything the kit renders rendered again. A page that runs script of its
own still reloads. The stream also drives the offline banner.
"""
import http.server, json, re, threading, time
from playwright.sync_api import sync_playwright, expect
from support import Sandbox, entries, fail, run, stop, wait_for, write_page, REPO

PORT = 18799

HEAD = """<!doctype html><html lang="en"><head><meta charset="utf-8">
<link rel="stylesheet" href="/_kit/decide.css">
<script src="/_kit/boot.js"></script>
<script type="module" src="/_kit/decide.mjs"></script>
<meta name="hc-repo" content="name=hc; root=%s">
%s
</head><body>
<div id="decide-offline" style="position:sticky;top:0">offline</div>
""" % (REPO, "%s")

LINKS = '{"ttl": {"when": "evict=lfu", "reason": "you picked LFU, which needs no TTL"}}'


def page_html(rev2=False, style=""):
    options = [("lfu", "LFU"), ("arc", "ARC"), ("fifo", "FIFO")] if rev2 else [("lru", "LRU"), ("lfu", "LFU"), ("arc", "ARC")]
    radios = "\n".join('<label><input type="radio" name="evict" data-decision="evict" value="%s"> %s</label>' % o
                       for o in options)
    return (HEAD % style) + """
<h1>%s</h1>
<section data-question="evict"><h2>Eviction</h2>%s
  <pre data-lang="clojure" data-src="hc:src/html_channel/asks.clj#L67">(def op-names #{"answer"})</pre>
  %s
  <button data-clear="evict">Clear</button>
  <textarea data-decision="evict-note"></textarea>
</section>
<section data-question="ttl"><h2>TTL</h2><input data-decision="ttl"><button data-clear="ttl">Clear</button></section>
<section data-question="patch"><h2>Patch</h2>
<figure data-diff="fix" data-hunk-choices="accept reject">
<pre data-diff-old data-src="hc:src/html_channel/asks.clj#L67">(def op-names #{"answer" "resolve"})</pre>
<pre data-diff-new>(def op-names #{"answer" "resolve" "remove"})</pre>
</figure></section>
<p data-tier="1">Deeper detail.</p>
<details id="more"><summary>More</summary><p>Detail the reader opens.</p></details>
<section data-question="why"><h2>Why</h2><textarea data-decision="why" id="why"></textarea></section>
%s
<div style="height:1500px"></div>
<button data-decision="status" data-choice="done">Done</button>
<script type="application/json" id="hc-moot">%s</script>
</body></html>""" % ("Cache review, rev 2" if rev2 else "Cache review",
                     "<p id=\"evidence\">New: the workload is scan-heavy.</p>" if rev2 else "",
                     radios,
                     '<section data-question="size"><h2>Size</h2><input data-decision="size"></section>' if rev2 else "",
                     LINKS)


SCRIPTED = HEAD % "" + """<h1>%s</h1><div id="chart"></div>
<script>document.getElementById("chart").textContent = "drawn";</script>
<button data-decision="status" data-choice="done">Done</button></body></html>"""


class SlowImage(http.server.BaseHTTPRequestHandler):
    """An image that takes 4 s: the page's load event waits for it."""
    def do_GET(self):
        time.sleep(4)
        self.send_response(404)
        self.end_headers()

    def log_message(self, *args):
        pass


def errors(root, s, page, kind=None):
    f = root / s / "errors.jsonl"
    es = [json.loads(l) for l in f.read_text().splitlines()] if f.exists() else []
    return [e for e in es if e["page"] == page and (kind is None or e["kind"] == kind)]


SNAP = """() => {
  const q = s => document.querySelector(s), qa = s => [...document.querySelectorAll(s)];
  return {
    marker: window.__marker || null,
    patch_top: Math.round(document.querySelector('section[data-question=patch]').getBoundingClientRect().top),
    banner_hidden: q('#decide-offline').hidden,
    highlight_spans: qa('section[data-question=evict] pre span[style]').length,
    diff_rendered: qa('.hc-diff').length,
    hunk_chosen: qa('[data-decision^="fix."].chosen').map(b => b.dataset.choice),
    codelink_lines: qa('.hc-src-link').length,
    codelinks_bar: qa('#decide-code-links').length,
    download: qa('.hc-download').length,
    tiers: qa('#decide-tiers').length,
    tier_hidden: q('[data-tier="1"]').hasAttribute('hidden'),
    ttl_moot: q('section[data-question=ttl]').classList.contains('hc-moot'),
    radio: (qa('input[name=evict]').find(r => r.checked) || {}).value || null,
    note: q('[data-decision="evict-note"]').value,
    evict_state: q('input[value=lfu]').dataset.state || null,
  };
}"""


def main():
    sb = Sandbox(PORT)
    try:
        root = sb.project("proj")
        s = "morph"
        f = write_page(root, s, "review", page_html())
        write_page(root, s, "scripted", SCRIPTED % "v1")
        server = sb.serve(root)
        with sync_playwright() as pw:
            browser = pw.chromium.launch()
            page = browser.new_page(viewport={"width": 1000, "height": 700})
            page_errors = []
            page.on("pageerror", lambda e: page_errors.append(str(e)))
            page.goto(sb.url(root, s, "review"))
            expect(page.locator("#decide-offline")).to_be_hidden(timeout=4500)
            page.wait_for_selector(".hc-diff")
            page.wait_for_function("document.querySelectorAll('section[data-question=evict] pre span[style]').length > 0",
                                   timeout=15000)

            # the reader answers, scrolls, and leaves a marker a reload would lose
            page.check("input[value=lfu]")
            page.fill('[data-decision="evict-note"]', "keep it")
            page.locator('[data-decision="evict-note"]').blur()
            page.click('[data-decision^="fix."][data-choice=accept]')
            page.wait_for_function("[...document.querySelectorAll('[data-state]')].every(e => e.dataset.state !== 'pending')")
            page.evaluate("window.__marker = 'kept'; window.scrollTo(0, 400)")
            before = page.evaluate(SNAP)
            if not before["ttl_moot"]:
                fail("setup: ttl isn't moot under LFU: %s" % before)
            sent_before = len(entries(root, s))

            # 1.1-1.3, 3.2: the rewrite reaches the open tab within a second, without a reload
            t0 = time.time()
            write_page(root, s, "review", page_html(rev2=True, style="<style>h1 { letter-spacing: 1px }</style>"))
            page.wait_for_selector("text=Cache review, rev 2", timeout=3000)
            took = time.time() - t0
            if took > 1.5:
                fail("the rewrite took %.2fs to show" % took)
            page.wait_for_function("document.querySelectorAll('section[data-question=evict] pre span[style]').length > 0",
                                   timeout=15000)
            page.wait_for_function("document.querySelector('section[data-question=ttl]').classList.contains('hc-moot')",
                                   timeout=3000)
            after = page.evaluate(SNAP)

            if after["marker"] != "kept":
                fail("the page reloaded: %s" % after)
            # the reader's place: what was in view stays where it was on screen (scroll anchoring)
            if abs(after["patch_top"] - before["patch_top"]) > 5:
                fail("the content in view moved: %s -> %s px from the top" % (before["patch_top"], after["patch_top"]))
            if not page.is_visible("#evidence") or page.locator("input[value=lru]").count() != 0 \
                    or page.locator("input[value=fifo]").count() != 1 or page.locator("[data-decision=size]").count() != 1:
                fail("the rewrite's content didn't arrive")
            if page.evaluate("getComputedStyle(document.querySelector('h1')).letterSpacing") != "1px":
                fail("the rewrite's <style> didn't arrive")
            # 3.3, 3.4: everything the kit renders, and its furniture, as before
            for k in ["banner_hidden", "diff_rendered", "codelink_lines", "codelinks_bar", "download", "tiers",
                      "tier_hidden", "ttl_moot"]:
                if after[k] != before[k]:
                    fail("%s: %r before the morph, %r after" % (k, before[k], after[k]))
            if after["highlight_spans"] == 0:
                fail("highlighting wasn't rendered again")
            # 3.5: the answers show, and the restore sent nothing
            for k in ["radio", "note", "hunk_chosen"]:
                if after[k] != before[k]:
                    fail("answer %s: %r before the morph, %r after" % (k, before[k], after[k]))
            time.sleep(0.5)
            if len(entries(root, s)) != sent_before:
                fail("the morph sent answers: %s" % entries(root, s)[sent_before:])
            # 3.7: carried only where the question changed: evict's container changed, the patch's didn't
            if after["evict_state"] != "carried" or page.locator("#decide-clear-carried").count() != 1:
                fail("the changed question's answers aren't shown carried: %s" % after)
            hunk_state = page.evaluate("document.querySelector('[data-decision^=\"fix.\"].chosen').dataset.state")
            if hunk_state != "saved":
                fail("the unchanged question's hunk answer shows %r, not saved" % hunk_state)
            # test finding 1: what the reader is typing (not sent: they haven't left the field) survives, caret too;
            # test finding 2: a <details> the reader opened stays open
            page.click("#more summary")
            page.click("#why")
            page.keyboard.type("because scans")
            page.evaluate("document.getElementById('why').setSelectionRange(3, 3)")
            write_page(root, s, "review", page_html(rev2=True).replace("Cache review, rev 2", "Cache review, typing"))
            page.wait_for_selector("text=Cache review, typing", timeout=3000)
            page.wait_for_timeout(500)
            typing = page.evaluate("""() => { const w = document.getElementById('why');
              return [w.value, document.activeElement === w, w.selectionStart, document.getElementById('more').open]; }""")
            if typing != ["because scans", True, 3, True]:
                fail("typing or an opened details lost in a morph: [value, focused, caret, details open] = %s" % typing)
            page.locator("#why").blur()
            page.wait_for_function("document.getElementById('why').dataset.state === 'saved'")

            # 3.6: nothing the restore missed; a control left showing the wrong answer is reported, once
            if errors(root, s, "review", "morph"):
                fail("morph errors: %s" % errors(root, s, "review", "morph"))
            page.evaluate("""async () => {
              const note = document.querySelector('[data-decision="evict-note"]');
              note.value = 'tampered';
              (await import('/_kit/decide/morph.mjs')).report_mismatches_BANG_();
              note.value = 'keep it';
            }""")
            wait_for(lambda: errors(root, s, "review", "morph"), 5, "a wrong control wasn't reported")
            got = errors(root, s, "review", "morph")
            if len(got) != 1 or "evict-note" not in got[0]["message"]:
                fail("morph errors for one wrong control: %s" % got)

            # a second rewrite: answers given since the first morph come along too
            page.fill('[data-decision="size"]', "2GB")
            page.locator('[data-decision="size"]').blur()
            page.wait_for_function("document.querySelector('[data-decision=size]').dataset.state === 'saved'")
            write_page(root, s, "review", page_html(rev2=True).replace("Cache review, rev 2", "Cache review, rev 3"))
            page.wait_for_selector("text=Cache review, rev 3", timeout=3000)
            page.wait_for_function("document.querySelector('[data-decision=size]').value === '2GB'", timeout=3000)
            if page.evaluate("window.__marker") != "kept" or page.locator(".hc-download").count() != 1 \
                    or page.locator("#decide-tiers").count() != 1 or page.locator("#decide-code-links").count() != 1:
                fail("the second morph lost the page or duplicated the kit's furniture")

            # a hidden tab closes its stream: a rewrite neither morphs nor reloads it; shown, it catches up
            set_visibility = """v => { Object.defineProperty(document, 'visibilityState', {value: v, configurable: true});
                                       document.dispatchEvent(new Event('visibilitychange')); }"""
            page.evaluate(set_visibility, "hidden")
            write_page(root, s, "review", page_html(rev2=True).replace("Cache review, rev 2", "Cache review, hidden"))
            time.sleep(2)
            if page.locator("text=Cache review, hidden").count() != 0 or page.evaluate("window.__marker") != "kept":
                fail("a hidden tab took a revision")
            if not page.locator("#decide-offline").is_hidden():
                fail("pausing the stream showed the offline banner")
            page.evaluate(set_visibility, "visible")
            page.wait_for_selector("text=Cache review, hidden", timeout=3000)
            if page.evaluate("window.__marker") != "kept":
                fail("a tab shown again reloaded instead of morphing")

            # 1.3: the banner shows when the server goes away and hides when it's back; no reload
            stop(server)
            expect(page.locator("#decide-offline")).to_be_visible(timeout=2500)
            server = sb.serve(root)
            expect(page.locator("#decide-offline")).to_be_hidden(timeout=5000)
            if page.evaluate("window.__marker") != "kept":
                fail("the page reloaded when the server came back")
            write_page(root, s, "review", page_html(rev2=True).replace("Cache review, rev 2", "Cache review, rev 4"))
            page.wait_for_selector("text=Cache review, rev 4", timeout=5000)

            # review 4: a rewrite that drops Done drops Download with it
            write_page(root, s, "review", page_html(rev2=True).replace("Cache review, rev 2", "Cache review, report")
                       .replace('<button data-decision="status" data-choice="done">Done</button>', ""))
            page.wait_for_selector("text=Cache review, report", timeout=3000)
            page.wait_for_function("!document.querySelector('.hc-download') && !document.querySelector('.hc-download-hint')",
                                   timeout=3000)

            # review 1: a page still loading (a slow image) shows the server as up, from the first poll
            slow = http.server.ThreadingHTTPServer(("127.0.0.1", PORT + 50), SlowImage)
            threading.Thread(target=slow.serve_forever, daemon=True).start()
            write_page(root, s, "slow", page_html().replace("<h1>", '<img src="http://127.0.0.1:%d/pic.png"><h1>' % (PORT + 50)))
            t0 = time.time()
            slow_page = browser.new_page()
            slow_page.goto(sb.url(root, s, "slow"), wait_until="commit")
            expect(slow_page.locator("#decide-offline")).to_be_hidden(timeout=2500)
            if time.time() - t0 > 2.5 or slow_page.evaluate("document.readyState") == "complete":
                fail("the banner hid only once the page had loaded")
            slow_page.close()
            slow.shutdown()

            # review 2: a rewrite between serving the page and its first load still reaches the tab
            write_page(root, s, "race", page_html())
            race = browser.new_page()
            raced = []
            def rewrite_first(route):
                if not raced and route.request.method == "GET":
                    raced.append(True)
                    write_page(root, s, "race", page_html().replace("Cache review", "Cache review, raced"))
                    time.sleep(0.6)  # the server's watcher snapshots it meanwhile
                route.continue_()
            race.route("**/_decisions?page=race", rewrite_first)
            race.goto(sb.url(root, s, "race"))
            race.wait_for_selector("text=Cache review, raced", timeout=5000)
            race.close()

            # a page that runs script of its own still reloads
            page.goto(sb.url(root, s, "scripted"))
            page.wait_for_selector("text=drawn")
            expect(page.locator("#decide-offline")).to_be_hidden(timeout=4500)
            page.evaluate("window.__marker = 'kept'")
            write_page(root, s, "scripted", SCRIPTED % "v2")
            page.wait_for_selector("text=v2", timeout=4000)
            page.wait_for_selector("text=drawn")
            if page.evaluate("window.__marker || null") is not None:
                fail("a scripted page was morphed, not reloaded")

            if page_errors:
                fail("page errors: %s" % page_errors)
            browser.close()
    finally:
        sb.close()


if __name__ == "__main__":
    run(main)
