"""Kit attributes and live regions (CONVENTION, Kit attributes; Live regions).

  .venv/bin/python test/live.py

data-show-when, data-class-when, data-text-of and data-sum follow the answers in
the browser, offline copies included; malformed ones are `attr` errors. A
data-live region's answers wake `html-channel wait` with status answer, the
agent rewrites the region, and the open tab takes it by morph.
"""
import json, pathlib, subprocess, threading, time
from playwright.sync_api import sync_playwright, expect
from support import REPO, Sandbox, entries, fail, run, wait_for, write_page

PORT = 18801

PAGE = """<!doctype html><html lang="en"><head><meta charset="utf-8">
<link rel="stylesheet" href="/_kit/decide.css">
<script src="/_kit/boot.js"></script>
<script type="module" src="/_kit/decide.mjs"></script>
<style>.warn { outline: 2px solid red }</style>
</head><body>
<div id="decide-offline" style="position:sticky;top:0">offline</div>
<h1>Cache</h1>
<section data-question="cache"><h2>Cache</h2>
  <button data-decision="cache" data-choice="redis" data-value="40">Redis</button>
  <button data-decision="cache" data-choice="inproc" data-value="0">In-process</button>
  <button data-clear="cache">Clear</button>
</section>
<section data-question="ttl" data-show-when="cache=redis" id="ttl-q"><h2>TTL</h2>
  <input data-decision="ttl" id="ttl">
</section>
<p data-tier="1" data-show-when="cache=redis" id="deep">Redis tuning detail.</p>
<section data-question="extra"><h2>Extras</h2>
  <label data-value="15"><input type="checkbox" data-decision="metrics"> Metrics</label>
  <input data-decision="seats">
</section>
<p id="summary">Cache: <b id="cache-text" data-text-of="cache"></b>,
  cost <b id="cost" data-sum="cache metrics seats"></b>, <i id="metrics-text" data-text-of="metrics"></i>,
  <span id="flag" data-class-when="ttl= : warn">no TTL yet</span>,
  <span id="wide" data-class-when="cache=redis : md:wide">a class with a colon</span></p>
<section id="estimate" data-live="cache">%s</section>
<p data-show-when="cache=" id="bad-1" data-text-of="ghost">x</p>
<p data-class-when="cache=redis" id="bad-2">no classes</p>
<section data-live="nobody" id="bad-3"></section>
<button data-decision="status" data-choice="done">Done</button>
</body></html>"""


def page_html(estimate="<p>Pick a cache for an estimate.</p>"):
    return PAGE % estimate


def snap(page):
    return page.evaluate("""() => ({
      ttl_hidden: document.getElementById('ttl-q').classList.contains('hc-hidden-by-answer'),
      cache_text: document.getElementById('cache-text').textContent,
      cost: document.getElementById('cost').textContent,
      warn: document.getElementById('flag').classList.contains('warn'),
    })""")


def bindings(page, label):
    """The attributes follow every kind of answer change, in the same task as the change."""
    s0 = snap(page)
    if s0 != {"ttl_hidden": True, "cache_text": "", "cost": "0", "warn": True}:
        fail("%s, at start: %s" % (label, s0))
    page.click("button[data-choice=redis]")
    s1 = page.evaluate("""() => { return {ttl_hidden: document.getElementById('ttl-q').classList.contains('hc-hidden-by-answer'),
                                         cost: document.getElementById('cost').textContent}; }""")
    if s1 != {"ttl_hidden": False, "cost": "40"}:
        fail("%s, right after choosing Redis: %s" % (label, s1))
    page.check("[data-decision=metrics]")
    page.fill("#ttl", "60")
    page.locator("#ttl").blur()
    page.fill("[data-decision=seats]", "2.5")
    page.locator("[data-decision=seats]").blur()
    s2 = snap(page)
    if s2 != {"ttl_hidden": False, "cache_text": "Redis", "cost": "57.5", "warn": False}:
        fail("%s, answered: %s" % (label, s2))
    # test finding 4: data-class-when splits at " : ", so a class may hold a ":"
    if "md:wide" not in (page.locator("#wide").get_attribute("class") or "").split():
        fail("%s: data-class-when with the class md:wide: %r" % (label, page.locator("#wide").get_attribute("class")))
    if page.locator("#metrics-text").text_content() != "Metrics":
        fail("%s: a ticked checkbox's text-of is %r" % (label, page.locator("#metrics-text").text_content()))
    # review 3: data-show-when composes with the depth switch: a deeper tier stays hidden until found
    if page.locator("#deep").get_attribute("hidden") != "until-found":
        fail("%s: data-show-when unhid a deeper tier" % label)
    page.click("button[data-choice=redis]")  # clicking the chosen option again clears it
    s3 = snap(page)
    if (s3["ttl_hidden"], s3["cache_text"], s3["cost"]) != (True, "", "17.5"):
        fail("%s, cleared: %s" % (label, s3))
    print("ok: %s: show-when, text-of, sum and class-when follow answers, cleared ones too" % label)


def main():
    sb = Sandbox(PORT)
    try:
        root = sb.project("proj")
        s = "live"
        write_page(root, s, "p", page_html())
        sb.serve(root)
        with sync_playwright() as pw:
            browser = pw.chromium.launch()
            page = browser.new_page()
            page.goto(sb.url(root, s, "p"))
            expect(page.locator("#decide-offline")).to_be_hidden(timeout=4500)
            bindings(page, "served")

            # 4.1.5, 4.3: malformed attributes and unanswered IDs are errors, once each
            def errs():
                r = subprocess.run(["bb", "-m", "html-channel.cli", "decisions", "%s/p" % s, "--root", str(root)],
                                   cwd=REPO, env=sb.env(), capture_output=True, text=True)
                return sorted((e["kind"], e["message"]) for e in json.loads(r.stdout)["errors"]
                              if e["kind"] in ("attr", "live"))
            wait_for(lambda: len(errs()) >= 3, 8, "attr and live errors not reported: %s" % errs())
            got = errs()
            want_kinds = sorted(["attr", "attr", "live"])
            if sorted(k for k, _ in got) != want_kinds or not any("ghost" in m for _, m in got) \
                    or not any("no \" : \"" in m for _, m in got) or not any("nobody" in m for _, m in got):
                fail("attr/live errors: %s" % got)
            print("ok: an unanswered ID, a class-when without classes and a live region naming no control are reported")

            # 4.2: a change to a live region's answer wakes the wait; the agent's rewrite morphs in
            page.evaluate("window.__marker = 'kept'")
            result = {}
            def wait():
                r = subprocess.run(["bb", "-m", "html-channel.cli", "wait", "%s/p" % s, "--root", str(root),
                                    "--max-wait", "20"], cwd=REPO, env=sb.env(), capture_output=True, text=True)
                result.update(json.loads(r.stdout))
            t = threading.Thread(target=wait)
            t.start()
            time.sleep(1.5)
            page.click("button[data-choice=inproc]")
            t0 = time.time()
            t.join(25)
            if (result.get("status"), result.get("changed")) != ("answer", ["cache"]):
                fail("wait: %s" % {k: result.get(k) for k in ["status", "changed"]})
            if time.time() - t0 < 2:
                fail("wait didn't wait for quiet")
            write_page(root, s, "p", page_html("<p id=\"est\">In-process: no network hop, 0 per month.</p>"))
            page.wait_for_selector("#est", timeout=3000)
            if page.evaluate("window.__marker") != "kept":
                fail("the live region's rewrite reloaded the page")
            if snap(page)["cache_text"] != "In-process" or page.locator("button[data-choice=inproc]").get_attribute("data-state") != "saved":
                fail("the rewrite lost the answer, or carried it: %s" % snap(page))
            print("ok: a live region's answer wakes the wait with status answer once quiet; the rewrite morphs in, "
                  "the answer still current")

            # offline copy: the same attributes, with no server
            r = subprocess.run(["bb", "-m", "html-channel.cli", "export", "%s/p" % s, "--root", str(root)],
                               cwd=REPO, env=sb.env(), capture_output=True, text=True)
            if r.returncode != 0:
                fail("export failed: %s" % r.stderr)
            ctx = browser.new_context()
            ctx.route("http*://**/*", lambda route: route.abort())
            offline = ctx.new_page()
            offline.goto(pathlib.Path(json.loads(r.stdout)["path"]).as_uri())
            expect(offline.locator(".hc-download-button")).to_be_visible(timeout=4500)
            bindings(offline, "offline copy")
            browser.close()
    finally:
        sb.close()


if __name__ == "__main__":
    run(main)
