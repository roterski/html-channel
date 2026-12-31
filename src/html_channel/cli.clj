(ns html-channel.cli
  "html-channel serve|mcp|session new|questions|decisions|wait|answer|check|export|health|version"
  (:require [babashka.cli :as cli]
            [babashka.fs :as fs]
            [babashka.http-client :as hc]
            [cheshire.core :as json]
            [clojure.string :as str]
            [html-channel.answers-file :as answers-file]
            [html-channel.asks :as asks]
            [html-channel.check :as check]
            [html-channel.export :as export]
            [html-channel.mcp :as mcp]
            [html-channel.registry :as registry]
            [html-channel.server :as server]
            [html-channel.session :as session]
            [html-channel.store :as store]
            [html-channel.version :as version]
            [html-channel.wait :as wait]))

(def usage
  "html-channel — interactive HTML pages as an output channel for agents

  serve [--root ai/html-channel] [--port 8787]   serve registered roots; stand by if the port is taken
  mcp [--root] [--max-wait 1500] [--port]        MCP server on stdio (channel_setup, ask_human, get_decisions, check_page,
                                                 export_page, answer_asks, send_questions)
  session new [--root]                           print {session, dir, url_base, version, served_version, warning?}
                                                 for a new page session; served_version is the serving process's
  questions <session>/<page> <file.edn> [--root] start a page of questions that depend on each other, or add questions
                                                 to it while the reader answers (QUESTIONS.md): check the file, then
                                                 apply all of it; print {version, added}: each question's number and
                                                 option labels. A refusal changes nothing, exits 1 and names each problem
  decisions <session>/<page> [--root]            print {done, rev, deeper, asks, decisions, errors} as JSON
  decisions --file <answers.edn> [--root]        the same for a file a page's Download gave, plus respondent,
                                                 state, exported_at and checked (its page snapshot exists)
  wait <session>/<page> [--root] [--max-wait S]  block until Done, Deeper, a new revision, an open ask or a change to
                                                 an answer a data-live region lists, then print decisions' JSON plus
                                                 status: done|deeper|superseded|asks|answer|waiting (answer: :changed).
                                                 Run it in the background: its exit wakes the agent
  answer <session>/<page> <patch.json> [--root]  answer the reader's asks in place: apply the patch, a JSON list of
                                                 operations (answer, resolve), all or none, to
                                                 <page>.asks.json; print {version, applied, resolved, asks}.
                                                 A refusal changes nothing, exits 1 and names each problem
  check <session>/<page> [--root] [--probe-ms 0] render in headless Chrome, light and dark; print {errors, screenshots}.
                                                 --probe-ms: more virtual time, for a page that probes its own frames
  export <session>/<page> [--out PATH] [--root]  write an offline copy: one .html that runs from disk, no server;
                                                 answers come back as a file from its Download (see decisions --file).
                                                 Default <root>/<session>/<page>@<rev>.offline.html; print {path, rev, bytes}

  --root defaults to $HTML_CHANNEL_ROOT, else ai/html-channel; relative to $CLAUDE_PROJECT_DIR, else the cwd
  $HTML_CHANNEL_REMOTE_BASE (e.g. http://devbox:8788): a second address the server is reached at;
    its host is accepted, and results add remote_url_base / remote_url next to the local ones
  health [--port]                     print the running server's /_health; exit 1 if none
  version")

(def spec {:coerce {:port :long :max-wait :long :probe-ms :long}
           :alias {:p :port :r :root}})

(defn- print-json [data] (println (json/generate-string data {:pretty true})))

(defn- url-base [port mount s] (str "http://127.0.0.1:" port "/" mount "/" s "/"))

(defn- remote-url-base [mount s] (some-> (server/remote-base) (str "/" mount "/" s "/")))

(defn- serve [{:keys [root port]}]
  (let [root (store/root-from root)
        port (server/port-from port)
        mount (registry/register! root)]
    (server/log "root" (str (fs/canonicalize root)) "->" (str "http://127.0.0.1:" port "/" mount "/"))
    @(server/run-standby! port)
    @(promise)))

(defn- session-new [{:keys [root port]}]
  (let [root (store/root-from root)
        mount (registry/register! root)
        s (session/pick nil)
        dir (store/session-dir root s)]
    (fs/create-dirs dir)
    (print-json (cond-> {:session s :dir (str (fs/canonicalize dir))
                         :url_base (url-base (server/port-from port) mount s)
                         :version version/current}
                  (remote-url-base mount s) (assoc :remote_url_base (remote-url-base mount s))
                  true (merge (version/serving-report (server/port-from port)))))))

(defn- session-page
  "[session page] from \"<session>/<page>\"."
  [cmd target]
  (let [[s page] (some-> target (str/split #"/" 2))]
    (when-not (and s page)
      (throw (ex-info (str "usage: html-channel " cmd " <session>/<page>") {})))
    [s page]))

(defn- serving? [port]
  (= 200 (:status (try (hc/get (str "http://127.0.0.1:" port "/_health") {:timeout 1000 :throw false})
                       (catch Exception _ nil)))))

(defn- check-page [target {:keys [root port probe-ms]}]
  (let [[s page] (session-page "check" target)
        root (store/root-from root)
        port (server/port-from port)
        mount (registry/register! root)]
    (when-not (serving? port)
      (server/run-standby! port)
      (loop [n 0]
        (when-not (serving? port)
          (when (> n 50) (throw (ex-info (str "no html-channel server came up on port " port) {})))
          (Thread/sleep 100)
          (recur (inc n)))))
    (print-json (check/check-page root s page (str (url-base port mount s) page ".html")
                                  (check/find-chrome) (or probe-ms 0)))))

(defn- print-page
  "Prints {page, url} merged with `(state-of root session page)`."
  [cmd target {:keys [root port]} state-of]
  (let [[s page] (session-page cmd target)
        root (store/root-from root)
        mount (registry/register! root)]
    (print-json (merge (cond-> {:page page :url (str (url-base (server/port-from port) mount s) page ".html")}
                         (remote-url-base mount s) (assoc :remote_url (str (remote-url-base mount s) page ".html")))
                       (state-of root s page)))))

(defn- decisions [target {:keys [file root] :as opts}]
  (if file
    (print-json (answers-file/page-state (store/root-from root) file))
    (print-page "decisions" target opts store/page-state)))

(defn- wait-for-reader [target {:keys [max-wait] :as opts}]
  (print-page "wait" target opts #(wait/await-reader %1 %2 %3 {:max-wait-s max-wait})))

(defn- answer-asks [target patch-path {:keys [root]}]
  (when-not patch-path
    (throw (ex-info "usage: html-channel answer <session>/<page> <patch.json>" {})))
  (let [[s page] (session-page "answer" target)]
    (print-json (asks/answer! (store/root-from root) s page (asks/read-patch patch-path)))))

(defn- send-questions [target path opts]
  (when-not path
    (throw (ex-info "usage: html-channel questions <session>/<page> <file.edn>" {})))
  ;; loaded here, so that no other command waits for the checker
  (let [sent ((requiring-resolve 'html-channel.send-questions/read-sent-file) path)
        send! (requiring-resolve 'html-channel.send-questions/send!)]
    (print-page "questions" target opts #(send! %1 %2 %3 sent))))

(defn- health [{:keys [port]}]
  (let [r (try (hc/get (str "http://127.0.0.1:" (server/port-from port) "/_health")
                       {:timeout 1000 :throw false})
               (catch Exception _ nil))]
    (if (= 200 (:status r))
      (println (:body r))
      (do (binding [*out* *err*] (println "html-channel: no server on port" (server/port-from port)))
          (System/exit 1)))))

(defn- export-page [target {:keys [root out]}]
  (let [[s page] (session-page "export" target)]
    (print-json (export/export! (store/root-from root) s page out))))

(defn -main [& args]
  (let [[cmd & more] args
        {:keys [opts args]} (cli/parse-args more spec)]
    (try
      (case cmd
        "serve" (serve opts)
        "mcp" (mcp/serve-stdio! {:root (:root opts) :port (:port opts) :max-wait-s (:max-wait opts)})
        "session" (if (= "new" (first args)) (session-new opts) (throw (ex-info usage {})))
        "decisions" (decisions (first args) opts)
        "wait" (wait-for-reader (first args) opts)
        "questions" (send-questions (first args) (second args) opts)
        "answer" (answer-asks (first args) (second args) opts)
        "check" (do (check-page (first args) opts) (System/exit 0))
        "export" (export-page (first args) opts)
        "health" (health opts)
        "version" (println "html-channel" version/current)
        (do (println usage) (System/exit (if cmd 1 0))))
      (catch clojure.lang.ExceptionInfo e
        (binding [*out* *err*] (println (ex-message e)))
        (System/exit 1)))))
