# Questions pages

A questions page asks questions that depend on each other, one after another.
You write the questions as data, with conditions. Each answer decides which question comes next, at once, without you.
While the reader answers, you are woken by the answers you marked, and can add questions.

Use one when an answer changes what is worth asking next. For questions that all apply, write an ordinary page ([CONVENTION.md](CONVENTION.md)).

It has no ranking, no ratings and no choices per diff hunk, and no offline copy. Ask those on an ordinary page.

## Start a page

Write the questions to a file, on a page name you haven't used:

```clojure
{:title "Cache for the API"
 :intro "<p>Reads take 40 ms today. Two or three choices settle the cache.</p>"
 :questions
 [{:id :store :type :single-choice :wakes true
   :text "Where should the cache live?"
   :evidence "<table><tr><th>Store</th><th>Read</th></tr><tr><td>Redis</td><td>0.4 ms</td></tr><tr><td>In-process</td><td>0.01 ms</td></tr></table>"
   :options [{:id :redis :label "Redis" :recommended true :detail "<p>Shared by all instances.</p>"}
             {:id :inproc :label "In-process" :detail "<p>Each instance has its own.</p>"}]}
  {:id :ttl :type :range :min 1 :max 3600 :step 1
   :when [:is :store :redis]
   :text "How many seconds may a {{store}} entry live?"}
  {:id :stale :type :multi-choice :min 0
   :text "Which reads must never be stale?"
   :options [{:id :prices :label "Prices"} {:id :stock :label "Stock"}]}
  {:id :worry :type :free-text
   :text "What worries you most about this change?"}]}
```

```sh
html-channel questions <session>/<page> questions.edn   # or the MCP tool send_questions, with the EDN as text
html-channel check <session>/<page>                     # draws every question, whatever its condition
html-channel wait <session>/<page>                      # in the background
```

The command checks the questions first. It either applies the whole file or refuses it, naming each problem and its question.
It prints each question's number and option labels, such as `2A`: use them when you mention an option.
Never edit the page file or `<page>.questions.edn`. Wait with `html-channel wait`, not `ask_human`, which doesn't wake on answers.

## The file

| Key | Value |
|---|---|
| `:title` | the page's title; first file only |
| `:intro` | HTML above the questions: tables, diagrams, diffs, anything an ordinary page can show; first file only |
| `:confidence` | `true` asks how sure the reader is of each answer, saved as `ID-confidence`: `high`, `medium` or `low`; first file only |
| `:libs`, `:repos` | vectors of strings, what `hc-libs` and `hc-repo` metas would hold: `["mermaid"]`, `["name=api; root=/src/api"]`; first file only. Include what later questions will need |
| `:derive` | named values that conditions and texts read: `{:shared? [:is :store :redis]}` |
| `:questions` | the questions, in order |

A question:

| Key | Value |
|---|---|
| `:id` | a keyword such as `:cache-size`, not used before on the page |
| `:type` | `:single-choice`, `:multi-choice`, `:range` (a number) or `:free-text` |
| `:text` | the question, as plain text; `{{store}}` puts an earlier answer in |
| `:when` | its condition; without one it is always asked |
| `:evidence` | HTML shown under the question, with the kit's diagrams, diffs, math, code colors and code links |
| `:wakes` | `true`: its answer wakes you |
| `:options` | `{:id :label :detail :recommended}` each: `:label` is text, `:detail` HTML, `:recommended true` marks yours |
| `:min`, `:max`, `:step` | the bounds of a number; for a multi-choice, how many to pick (`:min` is 1 unless you say 0) |

Every question also gets Skip, Clear, a note and "more…" from the kit, and every option its own "more…". Don't write options such as "Other" or "Skip".

An ask about an option has the anchor `ID=OPTION`, such as `store=redis`: answer it there (CONVENTION.md, Asking in place).
The reader may have answered the question meanwhile: its line then names the option that has a reply, and Change opens the question with the reply at the option.

## Conditions

A condition reads only questions that come earlier on the page.

| Condition | Holds when |
|---|---|
| `[:is :store :redis]`, `[:in :store #{:redis :memcached}]` | that option, or one of these, was picked |
| `[:contains-any :stale #{:prices}]`, `:contains-all`, `:contains-none` | the picks of a multi-choice hold any, all, none of these |
| `[:cmp :> [:answer :ttl] 60]` | numbers compare: `<` `<=` `>` `>=` `=` `not=` |
| `[:answered? :store]`, `[:missing? :store]` | the question has an answer, has none |
| `[:and a b]`, `[:or a b]`, `[:not a]`, `[:value :shared?]` | as they say; the last reads a derived value |

- A skipped question has no answer. `[:is :store :redis]` and `[:not [:is :store :redis]]` are then both unknown, and neither question is asked. Use `[:missing? :store]` for a question that should follow a skip.
- A question whose text quotes an answer isn't asked without that answer.
- Text can vary: `[:cond [:is :store :redis] "How big is the Redis box?" :else "How much memory may it take?"]`.
- When a changed answer changes a question's text or its options' labels, that question is asked again.

A question alone, for its condition and text:

```clojure
{:id :size :type :range :min 1 :max 64 :text "How many GB?" :evidence "<p>The largest box has 64.</p>"}
```

## Add questions

When `wait` exits with status `answer`, `changed` names the answers that woke you: the ones you marked, and any note.
Read all of `decisions`, then add questions only for what you learned. Don't ask again what an answer or a note already settles.
The file now holds only the new ones:

```clojure
{:derive {:strict? [:contains-any :stale #{:prices :stock}]}
 :questions
 [{:id :eviction :after :ttl :type :single-choice :wakes true
   :when [:is :store :redis]
   :text "What goes first when Redis is full?"
   :options [{:id :lru :label "The least recently used"} {:id :lfu :label "The least often used"}]}
  {:id :invalidate :type :free-text
   :when [:value :strict?]
   :text "Which writes change {{stale}}?"}]}
```

- `:after` places a question after another, or at `:start`. Without it, it goes to the end.
- The reader sees a new question once they finish the one they are on. At the end of the page it opens by itself.
- Sent questions can't be changed or removed.
- **Start `wait` again after every exit but `done`**, also when you add nothing: until then the page says you are working on it. Answers given meanwhile aren't lost; they wake the next wait.
- After Done the command refuses new questions: start another page.
- With `#rdf`, add the new questions to the page's claims file too.

## Read the answers

On Done, `decisions.status.outcomes` says what became of each question:

| Outcome | Means |
|---|---|
| `answered` | its value is in `decisions` |
| `skipped` | the reader left it open: don't act on it. With an `ID-note`, the note is the answer |
| `not-reached` | the reader finished before it. A question missing from `outcomes` arrived too late: the same |
| `not-asked` | its condition didn't hold. It may still have an old answer: ignore it |

- An answer carries its `wording`, the text and options the reader saw.
- A multi-choice answer is a list; an empty one means "none of them".
- A note next to an answer qualifies it. One that contradicts it: ask before acting.
