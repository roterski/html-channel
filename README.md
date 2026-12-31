# html-channel

Interactive HTML pages as an output channel for agents.

The agent writes a static page into `<project>/ai/html-channel/<session>/`.
You open it in a browser and answer with buttons and fields.
The agent reads your answers back. Clicking Done wakes it, while the chat stays free until then.

- Pages may use JavaScript to render, and the kit renders Mermaid, Vega-Lite and KaTeX blocks itself. It colors code by its language, and renders diffs from a patch or from two texts, with a decision per hunk if the agent asks for one. A question can take several answers, a limited number of them or a ranking, and several items can be rated on one scale. When one answer makes another question or option moot, a link list declares it and the kit greys, folds and explains it. Explorable pages, which explain a topic with instruments the reader drives, get scrubbable numbers, state links, timelines, an interaction check and small patterns to combine ([EXPLORABLE.md](EXPLORABLE.md)). The same controls run inside a sandboxed frame, for tools that show an interactive in a page of their own. Statecharts the reader drives come from a definition alone ([STATECHART.md](STATECHART.md)). Answers go only through the runtime's controls. The markup rules are in [CONVENTION.md](CONVENTION.md).
- Before showing a page, the agent can render it in headless Chrome (`check_page`) to catch errors and see light and dark screenshots.
- It runs on localhost only (`127.0.0.1:8787`), for a single user, with no auth.
  Other websites open in your browser can't read it or write to it.
- Answers are appended to `ai/html-channel/<session>/decisions.jsonl`, which you can commit.
- Rewriting a page creates a new revision. Open tabs take it in place, without a reload: you keep your place, your answers and anything you were typing. Answers carry over, marked carried only where their question changed. (A page that runs script of its own still reloads.)
- Parts of a page can follow your answers as you give them: a section that shows only for one choice, a running total, a summary (kit attributes). A live region is rewritten by the agent as you answer, such as an estimate that follows your choices.
- Questions can depend on each other: a questions page asks them one after another, each answer decides which comes next, and the agent adds more while you answer ([QUESTIONS.md](QUESTIONS.md)).
- You can ask about any question or option in place: each has a "more…" fold to type a question in or ask for more detail. The agent's answer lands in that question without a reload, so you keep your place and anything you were typing.

## Install

```sh
bbin install io.github.roterski/html-channel
```

This gives you the `html-channel` command. It needs [babashka](https://babashka.org) 1.13.220 or newer and [bbin](https://github.com/babashka/bbin), and no Node.

## Use with an agent

### Claude Code (MCP)

Add to `.mcp.json`, or run `claude mcp add html-channel -- html-channel mcp`:

```json
{ "mcpServers": { "html-channel": { "command": "html-channel", "args": ["mcp"] } } }
```

The agent calls `channel_setup`, writes the page, checks it with `check_page`,
runs `html-channel wait <session>/<page>` as a background command, then ends its turn with the URL.
You can keep chatting, for example to ask about the page or have it reshaped.
When you click Done or a Deeper button, or ask something in a "more…" fold, `wait` exits, and Claude Code wakes the agent with its output.
It answers an ask with `answer_asks`, in place, and waits again.
A rewrite of the page ends the old wait with `superseded`, and the agent starts a new one.

`ask_human` waits for the same clicks inside a tool call, which blocks the chat until you click.
It sends progress every 30 s to keep the call alive, and after 25 minutes it returns `waiting`.

To also get the skill, install the plugin in [plugin/](plugin/). It bundles the skill and this MCP config.

### Claude desktop

In `claude_desktop_config.json`:

```json
{ "mcpServers": { "html-channel": { "command": "html-channel", "args": ["mcp", "--max-wait", "50"] } } }
```

Desktop reportedly drops tool calls after about 60 s (unverified), so `ask_human` returns `waiting` after 50 s and the agent polls again.

### ECA

ECA isn't a supported target, but this works. In `~/.config/eca/config.json`:

```json
{ "mcpServers": { "html-channel": { "command": "html-channel", "args": ["mcp", "--max-wait", "100"] } } }
```

ECA times out tool calls at 120 s and runs one call at a time per MCP server.
While one chat is waiting in `ask_human`, other chats' calls to html-channel queue behind it.

### Without MCP (skill or by hand)

```sh
html-channel serve &                     # serve; stands by if another process owns the port
html-channel session new                 # {session, dir, url_base, version}
# write <dir>/<page>.html
html-channel check <session>/<page>      # {errors, screenshots} from headless Chrome
# open <url_base><page>.html
html-channel wait <session>/<page>       # blocks until Done, Deeper, a new revision or an ask; prints decisions + status
html-channel answer <session>/<page> <patch.json>  # answer the reader's asks in place
html-channel decisions <session>/<page>  # the current answers, without waiting
```

The skill in [skill/html-channel/](skill/html-channel/) follows this flow when no MCP tools are available.

## How the server stays up

Every `html-channel mcp` and `html-channel serve` process registers its root in `~/.local/state/html-channel/roots.jsonl`.
You can change that location with `HTML_CHANNEL_HOME` or `XDG_STATE_HOME`.

All of these processes try to bind the port.
- One process owns the port and serves every registered project at `/<project>-<hash>/<session>/<page>.html`.
- The others retry every second.
- When the owner exits, another process takes over within about a second.
- Once no process is left, open pages show an offline banner.

The port is 8787 by default. Change it with `--port` or `HTML_CHANNEL_PORT`.

## Reaching it from another device

The server only listens on `127.0.0.1`, and it refuses requests whose `Host` isn't `127.0.0.1` or `localhost`,
and POSTs whose `Origin` isn't a page it served.
That stops DNS rebinding: a site pointing its own name at 127.0.0.1 to read or answer your pages.

To open pages from a phone through a proxy such as `tailscale serve`, give the server that second address:

```sh
HTML_CHANNEL_REMOTE_BASE=http://devbox:8788   # e.g. in the MCP server's env
tailscale serve --bg --http=8788 localhost:8788
```

- Its host (`devbox`) is accepted in `Host`, and `http(s)://devbox[:port]` in `Origin`. Every other name is still refused;
  an outside site can't point your tailnet name at this machine the way it can point its own name at 127.0.0.1.
- `channel_setup` and `session new` add `remote_url_base`, and page results add `remote_url`, next to the local ones.
  The convention tells agents to show both.
- `check` keeps using the local URL.

## Answering without the server

Every decision page has **Download answers** next to Done: the answers as an `.edn` file, for when the reader can't reach
the server or wants to answer later and send the file.
While the server is unreachable, Done hides, the banner says the answers are kept and can be saved to a file, an optional name field appears,
and leaving with answers not yet downloaded asks first. Answers given meanwhile are sent once the server is back;
a closed tab's are sent the next time a tab of the page is open in that browser.

Hand the file to any agent session. Its first line names the command that reads it:

```sh
html-channel decisions --file form@1.edn   # the same JSON as `decisions`, plus respondent, state and checked
```

For a reader the server can't reach, such as a teammate, an agent can make an **offline copy**: one `.html` that runs from disk.

```sh
html-channel export <session>/<page>   # writes <root>/<session>/<page>@<rev>.offline.html
```

The copy carries the kit inline, keeps answers in the reader's browser, and has Download instead of Done.
Diffs and hunk choices work without internet; highlighting and diagrams need it.

Where it runs: desktop Chrome and Safari, tested 2026-11-24 (answer, reload, Download, read back). Firefox: untested.
iPhone: not supported, because a local `.html` opens only in the Files preview, which runs no scripts
(tested 2026-11-24; Share and "Open with…" offered no browser). Android: untested.

## Where sessions go

Sessions go to `<project>/ai/html-channel/<session>/` by default, where `<project>` is `$CLAUDE_PROJECT_DIR`, else the cwd.
Change the root with `--root` or `HTML_CHANNEL_ROOT`, for example in the project's `.mcp.json` `env`.
A relative root resolves against `<project>`, and sessions go directly under it: `--root docs/decisions` writes `docs/decisions/<session>/`.

## CLI

```
html-channel serve [--root ai/html-channel] [--port 8787]
html-channel mcp [--root] [--max-wait 1500] [--port]
html-channel session new [--root]
html-channel decisions <session>/<page> [--root]
html-channel decisions --file <answers.edn> [--root]
html-channel wait <session>/<page> [--root] [--max-wait S]
html-channel answer <session>/<page> <patch.json> [--root]
html-channel questions <session>/<page> <file.edn> [--root]
html-channel check <session>/<page> [--root]
html-channel export <session>/<page> [--out PATH] [--root]
html-channel health [--port]
html-channel version
```

`wait` blocks until the reader acts on the page's revision at start, then prints the `decisions` JSON plus `status`:
`done`, `deeper` (with only the targets requested during the wait), `superseded` (the page got a new revision), `asks` (the reader asked in place; `asks` lists the open asks) or `waiting` (`--max-wait` seconds passed; no timeout without it).
It exits 0 for each status and 1 for a missing page.

`answer` applies a patch, a JSON list of operations (`answer`, `resolve`; see CONVENTION.md, Asking in place), to `<page>.asks.json`, all or none.
It prints `{version, applied, resolved, asks}`, or exits 1 naming each problem by operation position.

`questions` starts a questions page, or adds questions to it (see QUESTIONS.md): the whole file, or nothing.
It prints `{version, added, url}`, or exits 1 naming each problem and its question.

`check` finds Chrome through `HTML_CHANNEL_CHROME`, then the standard macOS app, then `google-chrome` or `chromium` on PATH.
Screenshots go to `<session>/.check/`, which it keeps out of git.

## Development

Until path-dependent is published and `deps.edn` and `bb.edn` name it by commit, it must be checked out next to this repo, as `../path-dependent`.

```sh
npm i                                    # squint, for building the runtime only
bb build                                 # runtime/ -> resources/html_channel/kit/; copies CONVENTION.md, EXPLORABLE.md, STATECHART.md, QUESTIONS.md and the skill
python3 -m venv .venv && .venv/bin/pip install playwright && .venv/bin/playwright install chromium
bb test                                  # unit tests, then browser and MCP end-to-end tests
bb serve --root examples                 # try the demo: open http://127.0.0.1:8787/
```

Build outputs (`resources/html_channel/`, `skill/html-channel/CONVENTION.md`, `plugin/skills/`) are committed, so installing needs only `bb`.
Edit `CONVENTION.md`, `EXPLORABLE.md`, `STATECHART.md` and `QUESTIONS.md` at the repo root, never their copies.
