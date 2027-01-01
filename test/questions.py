"""Questions pages in a browser (QUESTIONS.md): questions that depend on each other, drawn by decide.interview.

  .venv/bin/python test/questions.py

Every scenario runs at a desktop width; those of answering also at 390 px, a phone's.
"""
import json, re, subprocess, threading, time
from playwright.sync_api import sync_playwright, expect
from support import REPO, Sandbox, entries, fail, run, stop, wait_for

PORT = 18823
S = "s"
YES_NO = '[{:id :yes :label "Yes"} {:id :no :label "No"}]'

FAMILY = """{:title "Family" :confidence true
 :derive {:c1 [:first [:answer :cared]]}
 :questions
 [{:id :adopted :type :single-choice :wakes true :text "Were you adopted?" :options %(yn)s :evidence "<p id='why'>Evidence.</p>"}
  {:id :age :type :range :min 0 :max 20 :step 1 :when [:is :adopted :yes] :text "How old were you?"}
  {:id :cared :type :multi-choice :min 1 :max 2 :text "Who cared for you?"
   :options [{:id :mother :label "your mother"} {:id :father :label "your father"} {:id :other :label "someone else"}]}
  {:id :close :type :single-choice :text "Were you close to {{c1}}?" :options %(yn)s}
  {:id :said :type :free-text :text "Anything else?"}]}""" % {"yn": YES_NO}


def free(id, more=""):
    return '{:id :%s :type :free-text :text "Question %s?" %s}' % (id, id, more)


class Pages:
    def __init__(self, sb, root):
        self.sb, self.root = sb, root

    def cli(self, *args):
        return subprocess.run(["bb", "-m", "html-channel.cli", *args, "--root", str(self.root)], cwd=REPO,
                              env=self.sb.env(), capture_output=True, text=True)

    def send(self, page, edn, ok=True):
        f = self.sb.dir / (page + ".edn")
        f.write_text(edn)
        r = self.cli("questions", "%s/%s" % (S, page), str(f))
        if ok != (r.returncode == 0):
            fail("questions %s: %s %s" % (page, r.stdout, r.stderr))
        return r

    def wait(self, page, seconds=25):
        """Runs `html-channel wait` in a thread; .result() gives its JSON."""
        box = {}
        def go():
            box["r"] = json.loads(self.cli("wait", "%s/%s" % (S, page), "--max-wait", str(seconds)).stdout)
        t = threading.Thread(target=go)
        t.start()
        return lambda: (t.join(seconds + 15), box["r"])[1]

    def errors(self, page):
        f = self.root / S / "errors.jsonl"
        return [e for e in map(json.loads, f.read_text().splitlines()) if e["page"] == page] if f.exists() else []

    def last(self, page, id):
        es = [e for e in entries(self.root, S) if e["page"] == page and e["id"] == id]
        return es[-1] if es else None


def card(p, text):
    expect(p.locator(".hc-iv-card h2")).to_have_text(re.compile(r"^\d+\. " + re.escape(text) + "$"), timeout=6000)


def lines(p):
    return p.evaluate("""() => [...document.querySelectorAll('.hc-iv-question')].filter(s => !s.hidden && s.querySelector('.hc-iv-line'))
        .map(s => [s.dataset.question, s.querySelector('.hc-iv-answer').textContent])""")


def eq(got, want, what):
    if got != want:
        fail("%s: got %s, want %s" % (what, got, want))


def pick(p, label):
    p.click(".hc-iv-option:has-text(\"%s\")" % label)


def tick(p, *labels):
    for l in labels:
        p.click(".hc-iv-choice label:has-text(\"%s\")" % l)
    p.click(".hc-iv-next")


def change(p, id):
    p.click("[data-question=%s] .hc-iv-change" % id)


def answering(ps, new_page, width):
    """3.2, 3.4, 3.5, 3.7, 3.8, 3.9, 3.10, 4.1: one reader's way through, with every control."""
    name = "family-%d" % width
    ps.send(name, FAMILY)
    p = new_page(name, width)
    status = p.locator(".hc-iv-status-text")
    card(p, "Were you adopted?")
    expect(p.locator("#why")).to_be_visible()
    pick(p, "1A, Yes")
    card(p, "How old were you?")
    p.fill(".hc-iv-field", "99")
    p.click(".hc-iv-next")
    expect(p.locator(".hc-iv-problem")).to_have_text("From 0 to 20.")
    p.fill(".hc-iv-field", "5")
    p.press(".hc-iv-field", "Enter")
    card(p, "Who cared for you?")
    p.click(".hc-iv-next")
    expect(p.locator(".hc-iv-problem")).to_have_text("Pick 1 to 2.")
    p.click(".hc-iv-choice label:has-text('mother')")
    p.click(".hc-iv-choice label:has-text('father')")
    expect(p.locator(".hc-iv-choice input[value=other]")).to_be_disabled()
    p.click(".hc-iv-clear")
    expect(p.locator(".hc-iv-choice input:checked")).to_have_count(0)
    tick(p, "mother", "father")
    card(p, "Were you close to your mother?")
    pick(p, "Yes")
    card(p, "Anything else?")
    eq(lines(p), [["adopted", "1A, Yes"], ["age", "5"], ["cared", "3A, your mother; 3B, your father"], ["close", "4A, Yes"]], "lines")
    expect(status).to_contain_text("4 answered.")

    # what is typed in the open question survives a look back
    p.fill(".hc-iv-field", "half a sen")
    p.click("[data-question=close] [data-choice=medium]")
    eq(p.input_value(".hc-iv-field"), "half a sen", "typing after a confidence click")
    change(p, "adopted")
    card(p, "Were you adopted?")
    expect(p.locator(".hc-iv-option[aria-pressed=true]")).to_have_text("1A, Yes")
    p.click(".hc-iv-keep")
    card(p, "Anything else?")
    eq(p.input_value(".hc-iv-field"), "half a sen", "the draft after a look back")

    # 3.4 a changed answer hides what no longer applies, and brings it back
    change(p, "adopted")
    pick(p, "No")
    eq([l[0] for l in lines(p)], ["adopted", "cared", "close"], "lines after No")
    change(p, "adopted")
    pick(p, "Yes")
    eq(lines(p)[1], ["age", "5"], "the age is back in its place")

    # 3.5 another wording is asked again, blank; changing back brings the answer back
    change(p, "cared")
    p.click(".hc-iv-choice label:has-text('mother')")
    p.click(".hc-iv-next")
    card(p, "Were you close to your father?")
    expect(p.locator(".hc-iv-option[aria-pressed=true]")).to_have_count(0)
    change(p, "cared")
    tick(p, "mother")
    card(p, "Anything else?")
    eq(lines(p)[-1], ["close", "4A, Yes"], "the yes about the mother is back")

    # 3.2 a note and a skip; 3.10 the count; 3.7 a reload
    p.fill(".hc-iv-note", "ask my sister")
    expect(p.locator(".hc-iv-skip")).to_have_text("Answer with the note only")
    p.click(".hc-iv-skip")
    expect(status).to_contain_text("4 answered, 1 skipped.")
    eq(lines(p)[-1], ["said", "Answered in a note"], "a note alone")
    change(p, "age")
    p.click(".hc-iv-skip")
    eq(lines(p)[1], ["age", "Skipped"], "a skip")
    wait_for(lambda: (ps.last(name, "age") or {}).get("skipped"), 5, "the skip wasn't saved")
    before = p.inner_text("main")
    p.reload()
    expect(status).to_contain_text("3 answered, 2 skipped.", timeout=8000)
    eq(p.inner_text("main"), before, "after a reload")
    expect(p.locator("[data-question=close] [data-choice=medium]")).to_have_class(re.compile("chosen"))
    # a changed answer takes back how sure the reader was of the old one
    change(p, "close")
    pick(p, "No")
    wait_for(lambda: ps.last(name, "close-confidence")["value"] is None, 5, "the old confidence stayed")

    # 4.1 the wording is saved with the answer
    e = ps.last(name, "close")
    eq([e["value"], e["wording"]["text"], e["place"]], ["no", "Were you close to your mother?", 4], "the saved answer")

    # 3.9 nothing is wider than the screen
    if p.evaluate("document.documentElement.scrollWidth > innerWidth"):
        fail("wider than %d px" % width)

    # "more…" on the open question
    change(p, "said")
    p.click("[data-question=said] .hc-ask-toggle")
    p.fill("[data-question=said] .hc-ask-text", "about what?")
    p.click("[data-question=said] .hc-ask-send")
    r = ps.wait(name)()
    eq([r["status"], r["asks"][0]["anchor"], r["asks"][0]["context"]["question"]], ["asks", "said", "5. Anything else?"], "the ask")
    f = ps.sb.dir / "patch.json"
    f.write_text(json.dumps([{"op": "answer", "anchor": "said", "ask": r["asks"][0]["ask"], "body": "<p id='told'>Whatever.</p>"},
                             {"op": "resolve", "ask": r["asks"][0]["ask"], "by": ["said"]}]))
    if ps.cli("answer", S + "/" + name, str(f)).returncode != 0:
        fail("answering the ask failed")
    expect(p.locator("#told")).to_be_visible(timeout=5000)
    p.click(".hc-iv-keep")
    expect(p.locator("#told")).to_be_visible()  # the thread stays with the closed question
    eq(ps.errors(name), [], "page errors")
    print("ok: %d px: every control, changes, rewording, notes, skips, reload, asks" % width)


def asking_about_options(ps, new_page, width):
    """Each option has its own "more…". A reply stays at its option while the question closes, opens and reloads."""
    name = "options-%d" % width
    ps.send(name, FAMILY)
    p = new_page(name, width)

    def answer(ask, body):
        f = ps.sb.dir / (name + ".json")
        f.write_text(json.dumps([{"op": "answer", "anchor": ask["anchor"], "ask": ask["ask"], "body": body},
                                 {"op": "resolve", "ask": ask["ask"], "by": [ask["anchor"]]}]))
        if ps.cli("answer", S + "/" + name, str(f)).returncode != 0:
            fail("answering about %s failed" % ask["anchor"])

    def choice(option):
        return p.locator("[data-question] .hc-iv-choice", has=p.locator("[data-ask-panel='%s']" % option))

    def toggles():
        return p.locator(".hc-iv-choice > .hc-ask-toggle").evaluate_all("ts => ts.map(t => t.getAttribute('aria-label'))")

    card(p, "Were you adopted?")
    eq(toggles(), ["More about 1A, Yes", "More about 1B, No"], "the folds of a pick-one's options")

    # opening it picks nothing, and what is typed there outlives answering and Change
    choice("adopted=no").locator(".hc-ask-toggle").click()
    text = choice("adopted=no").locator(".hc-ask-text")
    expect(text).to_be_focused()
    text.fill("what counts as")
    card(p, "Were you adopted?")
    eq(ps.last(name, "adopted"), None, "an answer after opening a fold")
    pick(p, "1A, Yes")
    card(p, "How old were you?")
    change(p, "adopted")
    eq(text.input_value(), "what counts as", "the question being typed, after Change")

    # asked about one option, then the other is picked before the reply comes
    text.fill("what counts as no?")
    choice("adopted=no").locator(".hc-ask-send").click()
    p.click(".hc-iv-keep")
    card(p, "How old were you?")
    said = p.locator("[data-question=adopted] .hc-iv-replies")
    expect(said).to_be_empty()
    ask = ps.wait(name)()["asks"][0]
    eq([ask["anchor"], ask["text"], ask["context"]["option"]], ["adopted=no", "what counts as no?", "1B, No"], "the ask")
    answer(ask, "<p id='about-no'>Living with your parents.</p>")
    expect(said).to_have_text("Reply about 1B, No", timeout=5000)
    expect(said).to_have_class(re.compile("hc-ask-unseen"))
    expect(p.locator("#about-no")).to_be_hidden()
    expect(p.locator("[data-question=adopted] > .hc-ask-bar")).to_be_hidden()  # nothing was asked about the question itself

    # Change shows it at its option; once read, the line says so
    change(p, "adopted")
    expect(choice("adopted=no").locator("#about-no")).to_be_visible()
    expect(choice("adopted=no").locator("[data-ask-badge]")).to_have_count(0, timeout=5000)
    p.click(".hc-iv-keep")
    expect(said).to_have_text("Reply about 1B, No")
    expect(said).not_to_have_class(re.compile("hc-ask-unseen"))

    # the same for a pick-several's, whose fold ticks nothing
    p.fill(".hc-iv-field", "5")
    p.click(".hc-iv-next")
    card(p, "Who cared for you?")
    eq(toggles(), ["More about 3A, your mother", "More about 3B, your father", "More about 3C, someone else"],
       "the folds of a pick-several's options")
    choice("cared=other").locator(".hc-ask-toggle").click()
    choice("cared=other").locator(".hc-ask-more").click()
    expect(p.locator(".hc-iv-choice input:checked")).to_have_count(0)
    ask = ps.wait(name)()["asks"][0]
    eq([ask["anchor"], ask["kind"]], ["cared=other", "more"], "More detail on an option")
    answer(ask, "<p id='about-other'>A grandparent, say.</p>")
    expect(choice("cared=other").locator("#about-other")).to_be_visible(timeout=5000)
    if p.evaluate("document.documentElement.scrollWidth > innerWidth"):
        fail("wider than %d px with a fold open" % width)
    p.click("[data-question=cared] > .hc-ask-bar .hc-ask-toggle")
    p.click("[data-question=cared] > .hc-ask .hc-ask-more")
    answer(ps.wait(name)()["asks"][0], "<p id='about-cared'>Day to day.</p>")
    expect(p.locator("#about-cared")).to_be_visible(timeout=5000)
    tick(p, "mother")
    card(p, "Were you close to your mother?")

    # after a reload every thread is where it was, those of closed questions too
    p.reload()
    card(p, "Were you close to your mother?")
    expect(said).to_have_text("Reply about 1B, No", timeout=5000)
    expect(p.locator("[data-question=cared] .hc-iv-replies")).to_have_text("Reply about 3C, someone else")
    expect(p.locator("[data-question=cared] > .hc-ask #about-cared")).to_have_count(1)
    expect(p.locator("#hc-ask-earlier")).to_have_count(0)
    change(p, "adopted")
    expect(choice("adopted=no").locator(".hc-ask-toggle")).to_have_text("more… (1)")
    choice("adopted=no").locator(".hc-ask-toggle").click()
    expect(choice("adopted=no").locator("#about-no")).to_be_visible()
    eq(ps.errors(name), [], "page errors")
    print("ok: %d px: asks about options: picks nothing, late replies, Change, reload" % width)


def without_the_server(ps, new_page, server):
    """3.1: the next question needs no server; the answers arrive once it is back."""
    ps.send("ten", '{:title "Ten" :questions [%s]}' % " ".join(free("q%d" % i) for i in range(10)))
    p = new_page("ten")
    card(p, "Question q0?")
    stop(server)
    for i in range(10):
        card(p, "Question q%d?" % i)
        p.fill(".hc-iv-field", "a%d" % i)
        p.click(".hc-iv-next")
    expect(p.locator(".hc-iv-status-text")).to_contain_text("10 answered.")
    expect(p.locator(".hc-iv-pending")).to_have_count(10, timeout=5000)
    server = ps.sb.serve(ps.root)
    wait_for(lambda: ps.last("ten", "q9"), 12, "the answers didn't arrive")
    expect(p.locator(".hc-iv-pending")).to_have_count(0, timeout=5000)
    eq([ps.last("ten", "q%d" % i)["value"] for i in range(10)], ["a%d" % i for i in range(10)], "the saved answers")
    print("ok: ten questions answered while the server is away, and saved once it is back")


def growing(ps, new_page):
    """3.6, 4.2 to 4.6, 2.4: questions arrive while the reader types, and at the end."""
    ps.send("grow", '{:title "Grow" :questions [%s %s]}' % (
        '{:id :a :type :single-choice :wakes true :text "A?" :options %s}' % YES_NO, free("b")))
    p = new_page("grow")
    status, clock = p.locator(".hc-iv-status-text"), p.locator(".hc-iv-status-time")
    card(p, "A?")
    expect(status).to_contain_text("No agent is listening", timeout=5000)
    result = ps.wait("grow")
    expect(status).to_have_text(re.compile("^0 answered. $"), timeout=8000)
    pick(p, "Yes")
    r = result()
    eq([r["status"], r["changed"]], ["answer", ["a"]], "the marked answer")
    expect(status).to_contain_text("The agent is working on your answers", timeout=2000)
    expect(clock).to_have_text(re.compile(r"\d+ s"))
    # typing while an addition placed further up arrives
    field = p.locator(".hc-iv-field")
    field.click()
    box = field.bounding_box()
    sending = threading.Thread(target=ps.send, args=("grow", "{:questions [%s]}" % free("c", ":after :a")))
    sending.start()
    text = "every letter counts, also those typed while a question arrives " * 2
    p.keyboard.type(text, delay=30)
    sending.join()
    wait_for(lambda: p.evaluate("performance.getEntriesByName(location.href.replace(/[^/]*$/, '_questions?page=grow')).length") >= 2,
             5, "the page didn't fetch the addition")
    eq(field.input_value(), text, "what was typed")
    eq(field.bounding_box(), box, "where the field is")
    eq(p.evaluate("document.activeElement.className"), "hc-iv-field", "the focus")
    p.click(".hc-iv-next")
    card(p, "Question c?")  # after the one that was open, though its place is before
    # 4.3 an answer given while the agent works wakes its next wait
    p.fill(".hc-iv-note", "while you write")
    p.click(".hc-iv-skip")
    expect(status).to_contain_text("may add some, which open here by themselves")
    wait_for(lambda: ps.last("grow", "c-note"), 5, "the note wasn't saved")
    eq(ps.wait("grow")()["changed"], ["c-note"], "the note given meanwhile")
    # 4.6 it opens by itself at the end
    ps.send("grow", "{:questions [%s]}" % free("d"))
    t0 = time.time()
    card(p, "Question d?")
    if time.time() - t0 > 2.5:
        fail("an addition took %.1f s to appear" % (time.time() - t0))
    eq(lines(p)[-1][0], "c", "it opens below the last")
    # 4.4 the indicator goes when the agent waits again; 4.5 a stopped wait shows
    w = ps.sb.cli("wait", S + "/grow", "--root", str(ps.root), stdout=subprocess.DEVNULL)
    expect(status).to_have_text(re.compile(r"^2 answered, 1 skipped\. $"), timeout=8000)
    stop(w)
    expect(status).to_contain_text("No agent is listening", timeout=10000)
    # 2.4 after Done nothing is added
    p.click("[data-choice=done]")
    expect(status).to_contain_text("Done: the agent has your answers.")
    wait_for(lambda: ps.last("grow", "status"), 5, "Done wasn't saved")
    if "clicked Done" not in ps.send("grow", "{:questions [%s]}" % free("e"), ok=False).stderr:
        fail("an addition after Done isn't named as such")
    time.sleep(1.5)
    eq(p.locator("[data-question=e]").count(), 0, "a question after Done")
    eq(ps.errors("grow"), [], "page errors")
    print("ok: additions while typing and at the end, the agent's state, answers given while it works, Done")


def outcomes(ps, new_page):
    """4.7: Done tells apart answered, skipped, not reached and not asked."""
    ps.send("ends", """{:title "Ends" :questions
      [{:id :a :type :single-choice :text "A?" :options %(yn)s}
       {:id :old :type :free-text :when [:is :a :yes] :text "Old?"}
       {:id :never :type :free-text :when [:not [:in :a #{:yes :no}]] :text "Never?"}
       {:id :s :type :free-text :text "S?"}
       {:id :late :type :free-text :text "Late?"}
       {:id :later :type :free-text :when [:answered? :late] :text "Later?"}
       {:id :quoting :type :free-text :text "About {{late}}?"}]}""" % {"yn": YES_NO})
    p = new_page("ends")
    card(p, "A?")
    pick(p, "Yes")
    p.fill(".hc-iv-field", "an old answer")
    p.click(".hc-iv-next")
    card(p, "S?")
    p.click(".hc-iv-skip")
    change(p, "a")
    pick(p, "No")
    card(p, "Late?")
    p.click("[data-choice=done]")
    wait_for(lambda: ps.last("ends", "status"), 5, "Done wasn't saved")
    d = json.loads(ps.cli("decisions", S + "/ends").stdout)["decisions"]
    eq(d["status"]["outcomes"], {"a": "answered", "old": "not-asked", "never": "not-asked", "s": "skipped",
                                 "late": "not-reached", "later": "not-asked", "quoting": "not-reached"}, "outcomes")
    eq(sorted(d["moot"]["value"]), ["later", "never", "old"], "moot, for #rdf")
    eq([d["s"]["value"], d["old"]["value"]], [None, "an old answer"], "values")
    print("ok: Done says what became of each question")


KIT = """{:title "Kit" :libs ["mermaid" "katex" "vega-lite"] :repos ["name=x; root=/src/x"]
 :intro "<table><tr><td>intro</td></tr></table><pre data-viz=\\"mermaid\\">flowchart LR\\n  I --> J</pre>"
 :questions [%s]}""" % free("a")

KIT_MORE = """{:questions [{:id :k :type :single-choice :when [:is-not] :text "K?" :options %s
 :evidence "<pre data-viz=\\"mermaid\\">flowchart LR\\n  A --> B</pre>
<p>so <span data-viz=\\"katex\\">x^2</span></p>
<pre data-viz=\\"vega-lite\\">{\\"data\\":{\\"values\\":[{\\"a\\":1}]},\\"mark\\":\\"point\\",\\"encoding\\":{\\"x\\":{\\"field\\":\\"a\\"}}}</pre>
<pre data-diff=\\"d\\">diff --git a/a.py b/a.py\\n--- a/a.py\\n+++ b/a.py\\n@@ -1 +1 @@\\n-x = 1\\n+x = 2\\n</pre>
<pre data-lang=\\"py\\">y = None</pre>
<p><code data-src=\\"x:a.py#L1\\">a.py</code></p>"}]}""".replace(":when [:is-not] ", "") % YES_NO


def evidence(ps, new_page):
    """3.3: what the kit draws, in a question that arrives while another is open; 2.7: check draws every question."""
    ps.send("kit", KIT)
    p = new_page("kit")
    card(p, "Question a?")
    ps.send("kit", KIT_MORE)
    p.fill(".hc-iv-field", "x")
    p.click(".hc-iv-next")
    card(p, "K?")
    ev = p.locator(".hc-iv-evidence")
    expect(ev.locator("svg").first).to_be_visible(timeout=15000)
    expect(ev.locator(".katex").first).to_be_visible(timeout=15000)
    expect(ev.locator(".vega-embed svg, .vega-embed canvas, [data-viz=vega-lite] svg, [data-viz=vega-lite] canvas").first).to_be_visible(timeout=15000)
    expect(ev.locator(".hc-diff").first).to_be_visible(timeout=10000)
    expect(ev.locator("pre[data-lang=py] span[style], pre[data-lang=py] .line").first).to_be_visible(timeout=10000)
    expect(ev.locator("a[href*='a.py']").first).to_be_visible(timeout=5000)
    # opened again, it is as it was drawn, not raw and not twice
    diffs = ev.locator(".hc-diff").count()
    pick(p, "Yes")
    change(p, "k")
    eq(ev.locator(".hc-diff").count(), diffs, "diffs after opening it again")
    expect(ev.locator("svg").first).to_be_visible()
    eq(ps.errors("kit"), [], "page errors")
    print("ok: diagrams, charts, math, diffs, code colors and code links in a question that came later")


def checked(ps):
    """2.5, 2.7, 5.4: `check` passes the guide's example, and finds a broken diagram in the last question."""
    guide = re.findall(r"```clojure\n(.*?)```", (REPO / "QUESTIONS.md").read_text(), re.S)
    ps.send("guide", guide[0])
    ps.send("broken", """{:title "Broken" :libs ["mermaid"] :intro "<table><tr><td>x</td></tr></table>" :questions
      [%s {:id :z :type :free-text :when [:missing? :a] :text "Z {{a}}?" :evidence "<pre data-viz=\\"mermaid\\">flowchart LR\\n  A --> </pre>"}]}""" % free("a"))
    r = json.loads(ps.cli("check", S + "/guide").stdout)
    if not r["chrome"]:
        print("skipped: `check` found no Chrome")
        return
    eq(r["errors"], [], "check of the guide's example")
    eq([e["kind"] for e in json.loads(ps.cli("check", S + "/broken").stdout)["errors"]], ["viz"], "check of a broken diagram")
    print("ok: check draws every question")


def main():
    sb = Sandbox(PORT)
    try:
        root = sb.project("proj")
        ps = Pages(sb, root)
        server = sb.serve(root)
        with sync_playwright() as pw:
            browser = pw.chromium.launch()

            def new_page(page, width=1000):
                p = browser.new_page(viewport={"width": width, "height": 900})
                p.goto(sb.url(root, S, page))
                return p
            answering(ps, new_page, 1000)
            answering(ps, new_page, 390)
            asking_about_options(ps, new_page, 1000)
            asking_about_options(ps, new_page, 390)
            growing(ps, new_page)
            outcomes(ps, new_page)
            evidence(ps, new_page)
            checked(ps)
            without_the_server(ps, new_page, server)
            browser.close()
    finally:
        sb.close()


if __name__ == "__main__":
    run(main)
