(ns html-channel.mcp
  "MCP server over stdio: newline-delimited JSON-RPC 2.0.

  Tools: channel_setup, ask_human, get_decisions, check_page, export_page, answer_asks, send_questions.
  The channel root is --root,
  else $HTML_CHANNEL_ROOT, else <project>/ai/html-channel (`store/root-from`).
  The process stands by for the HTTP port for as long as it runs, so pages stay
  served while any session lives.

  Only JSON-RPC messages go to stdout; everything else is logged to stderr."
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [clojure.java.io :as io]
            [html-channel.answers-file :as answers-file]
            [html-channel.asks :as asks]
            [html-channel.check :as check]
            [html-channel.export :as export]
            [html-channel.registry :as registry]
            [html-channel.server :as server]
            [html-channel.session :as session]
            [html-channel.store :as store]
            [html-channel.version :as version]))


(def poll-ms 500)
(def progress-every-ms 30000)
(def default-max-wait-s 1500)

;; ---- output ----------------------------------------------------------------

(def ^:private stdout (java.io.PrintWriter. (java.io.OutputStreamWriter. System/out "UTF-8") true))

(defn- send! [msg]
  (let [line (json/generate-string (assoc msg :jsonrpc "2.0"))]
    (locking stdout (.println stdout line))))

;; ---- channel context -------------------------------------------------------

(defn convention []
  (some-> (io/resource "html_channel/CONVENTION.md") slurp))

(def ^:private default-session (atom nil))

;; [session page] -> entries before this index were answered by an ask_human return.
;; ask_human reports only Deeper requests from here on.
(def ^:private consumed (atom {}))

(defn- channel
  "Registers the root and resolves the session: argument, else this process's
  default, else the client's id or a fresh one (which becomes the default)."
  [{:keys [root port]} explicit-session]
  (let [mount (registry/register! root)
        s (or explicit-session @default-session (swap! default-session #(or % (session/pick nil))))]
    (store/session-dir root s) ; validates the name
    {:root root :session s :mount mount
     :url-base (str "http://127.0.0.1:" port "/" mount "/" s "/")
     :remote-url-base (some-> (server/remote-base) (str "/" mount "/" s "/"))}))

(defn- page-result [{:keys [root session url-base remote-url-base]} page]
  (merge (cond-> {:page page :url (str url-base page ".html")}
           remote-url-base (assoc :remote_url (str remote-url-base page ".html")))
         (store/page-state root session page)))

;; ---- tools -----------------------------------------------------------------

(defn channel-setup [ctx {:keys [session]}]
  (let [{:keys [root session url-base remote-url-base]} (channel ctx session)]
    (reset! default-session session)
    (fs/create-dirs (store/session-dir root session))
    (cond-> {:dir (str (fs/canonicalize (store/session-dir root session)))
             :url_base url-base
             :session session
             :version version/current
             :convention (convention)}
      remote-url-base (assoc :remote_url_base remote-url-base)
      true (merge (version/serving-report (:port ctx))))))

(defn get-decisions [ctx {:keys [page session file]}]
  (cond
    file (answers-file/page-state (:root ctx) (str (fs/path (store/project-dir) file)))
    page (page-result (channel ctx session) page)
    :else (throw (ex-info "get_decisions needs a page, or a file" {}))))

(defn check-page [ctx {:keys [page session]}]
  (let [{:keys [root session url-base]} (channel ctx session)]
    (check/check-page root session page (str url-base page ".html"))))

(defn export-page [ctx {:keys [page session out]}]
  (let [{:keys [root session]} (channel ctx session)]
    (export/export! root session page (some->> out (fs/path (store/project-dir)) str))))

(defn answer-asks [ctx {:keys [page session patch]}]
  (let [{:keys [root session]} (channel ctx session)]
    (asks/answer! root session page patch)))

(defn send-questions [ctx {:keys [page session edn]}]
  (let [{:keys [root session url-base remote-url-base]} (channel ctx session)
        sent ((requiring-resolve 'html-channel.send-questions/read-sent) edn "edn")]
    (merge (cond-> {:page page :url (str url-base page ".html")}
             remote-url-base (assoc :remote_url (str remote-url-base page ".html")))
           ((requiring-resolve 'html-channel.send-questions/send!) root session page sent))))

(def asks-hint
  (str "The reader asked about the page in place: `asks` lists each open ask with its anchor and context. "
       "Answer them with answer_asks, resolving every one, without rewriting the page, then call ask_human again."))

(def deeper-hint
  (str "The reader asked to go deeper on the targets in `deeper`. Rewrite the page with those "
       "parts expanded (a new revision), then call ask_human again."))

(defn ask-human
  "Blocks until the page's current revision has status=done, or a Deeper request
  made since this page's last ask_human return, or an open ask, or max-wait passes.
  Post: :deeper holds only the targets requested since that last return, whatever
  the status, so calling again without revising waits for the next click.
  Invariant, per MCP process: every Deeper request is returned by exactly one
  ask_human call; the next call starts from the last decisions entry this one
  read. That position lives in memory, so after a restart the requests at the
  current revision are returned once more."
  [{:keys [max-wait-s] :as ctx} {:keys [page session]} progress!]
  (let [ch (channel ctx session)
        k [(:session ch) page]
        f (store/page-file (:root ch) (:session ch) page)
        seen (volatile! (get @consumed k 0))]
    (when-not (fs/regular-file? f)
      (throw (ex-info (str "no page at " f "; write it first (see channel_setup's convention)") {})))
    (try
      (let [deadline (+ (System/currentTimeMillis) (* 1000 max-wait-s))]
        (loop [next-progress (+ (System/currentTimeMillis) progress-every-ms) ticks 0]
          ;; read the page state first: the Deeper read below then covers every
          ;; entry the state saw, including a Done
          (let [r (page-result ch page)
                {:keys [targets upto]} (store/deeper-requests (:root ch) (:session ch) page (:rev r) @seen)
                r (assoc r :deeper targets)
                now (System/currentTimeMillis)]
            (vreset! seen upto)
            (cond
              (:done r) (assoc r :status "done")
              (seq targets) (assoc r :status "deeper" :hint deeper-hint)
              (seq (:asks r)) (assoc r :status "asks" :hint asks-hint)
              (>= now deadline) (assoc r :status "waiting"
                                       :hint "Not done yet. Call ask_human again to keep waiting.")
              :else
              (let [due? (>= now next-progress)]
                (when due? (progress! (inc ticks) (str "waiting for Done on " (:url r))))
                (Thread/sleep poll-ms)
                (recur (if due? (+ now progress-every-ms) next-progress)
                       (if due? (inc ticks) ticks)))))))
      (finally
        (swap! consumed assoc k @seen)))))

(def page-arg {:type "string" :description "Page slug: the file name without .html, matching [a-z0-9-]+."})
(def session-arg {:type "string" :description "Session id from channel_setup. Defaults to this conversation's session."})

(def tools
  [{:name "channel_setup"
    :description (str "Start here before writing an html-channel page. Returns the directory to write "
                      "pages into, their URL base (plus remote_url_base when the server has a second "
                      "address), the session id, html-channel's version and served_version (the version serving pages, "
                       "with a warning when it is older), and the page CONVENTION (markup rules). "
                      "Then write <dir>/<page>.html and give the user its URL (both, when there are two).")
    :inputSchema {:type "object" :properties {:session session-arg}}}
   {:name "ask_human"
    :description (str "Wait until the user clicks the Done button on a decision page, then return their "
                      "answers (status 'done'). Returns status 'deeper' with the targets requested since its "
                      "last return when the user clicks a Deeper button: revise the page, then call again. "
                      "Returns status 'asks' while the user has asks you haven't answered: answer them with "
                      "answer_asks, then call again. "
                      "Returns status 'waiting' "
                      "if they take too long; call again to keep waiting. "
                      "Rewriting the page starts a new revision and needs a new Done. "
                      "Report-only pages without a Done button don't need this.")
    :inputSchema {:type "object" :properties {:page page-arg :session session-arg} :required ["page"]}}
   {:name "get_decisions"
    :description (str "Current state of a page without waiting: {done, rev, deeper, asks, decisions, errors}. "
                      "With file (an answers .edn a page's Download gave), the same for that file, plus "
                      "respondent, state, exported_at and checked; page and session are then not needed.")
    :inputSchema {:type "object"
                  :properties {:page page-arg :session session-arg
                               :file {:type "string"
                                      :description (str "Path of an answers .edn file; a relative one resolves "
                                                        "against the project, like --root.")}}}}
   {:name "check_page"
    :description (str "Render a page you wrote in headless Chrome, light and dark, before showing it to the "
                      "user. Returns the errors the page reported (failed loads, script errors, diagrams "
                      "that didn't render) and the paths of a light and a dark screenshot: read them to "
                      "check contrast and layout. Without Chrome, returns only errors from earlier page loads.")
    :inputSchema {:type "object" :properties {:page page-arg :session session-arg} :required ["page"]}}
   {:name "export_page"
    :description (str "Write an offline copy of a page: one .html that runs from disk in a desktop browser, "
                      "with no server, for a reader you can't serve the page to. It has no Done: the reader "
                      "sends back the .edn its Download gives, which get_decisions with file reads. "
                      "Check the page first. Returns {path, rev, bytes}; the default path is "
                      "<page>@<rev>.offline.html in the session's directory.")
    :inputSchema {:type "object"
                  :properties {:page page-arg :session session-arg
                               :out {:type "string"
                                     :description "Where to write; a relative path resolves against the project."}}
                  :required ["page"]}}
   {:name "answer_asks"
    :description (str "Answer the reader's asks in place, without rewriting the page (no new revision, no reload). "
                       "patch is a list of operations, applied all or none: "
                       "{op: answer, anchor, body, ask?} appends HTML under a question (anchor ID) or option (ID=VALUE); "
                       "{op: resolve, ask, by: [anchors], note?} closes an ask, and every ask the patch answers must be "
                       "resolved in it; a note alone declines it. "
                       "Returns {version, applied, resolved, asks} (asks: those still open). A refused patch changes "
                       "nothing, and the error names each problem by its operation's position. To change "
                       "the page itself (add an option, revise a question), rewrite it: an open tab takes the "
                       "rewrite without a reload.")
    :inputSchema {:type "object"
                  :properties {:page page-arg :session session-arg
                               :patch {:type "array" :items {:type "object"}
                                       :description "The operations, in order."}}
                  :required ["page" "patch"]}}
   {:name "send_questions"
    :description (str "Start a page of questions that depend on each other, or add questions to it while the reader "
                      "answers: each answer decides which question comes next. Read QUESTIONS.md first "
                      "(/_kit/QUESTIONS.md on the server). The first call, on a new page name, takes "
                      "{:title :intro :questions [...]}; later calls take {:questions [...]}. The questions are checked "
                      "together with those already sent, and applied all or none; a refusal names each problem. "
                      "Returns {url, version, added}: each new question's number and option labels, as the reader sees "
                      "them. Then check_page and `html-channel wait`, which also wakes you with status answer.")
    :inputSchema {:type "object"
                  :properties {:page page-arg :session session-arg
                               :edn {:type "string" :description "The questions, as EDN text (QUESTIONS.md)."}}
                  :required ["page" "edn"]}}])

;; ---- JSON-RPC --------------------------------------------------------------

(defn- tool-result [data]
  {:content [{:type "text" :text (json/generate-string data)}]
   :structuredContent data})

(defn- call-tool [ctx {:keys [name arguments _meta]}]
  (let [token (:progressToken _meta)
        progress! (fn [n message]
                    (when token
                      (send! {:method "notifications/progress"
                              :params {:progressToken token :progress n :message message}})))]
    (try
      (tool-result
       (case name
         "channel_setup" (channel-setup ctx arguments)
         "ask_human" (ask-human ctx arguments progress!)
         "get_decisions" (get-decisions ctx arguments)
         "check_page" (check-page ctx arguments)
         "export_page" (export-page ctx arguments)
         "answer_asks" (answer-asks ctx arguments)
         "send_questions" (send-questions ctx arguments)
         (throw (ex-info (str "unknown tool " name) {}))))
      (catch InterruptedException e (throw e))
      (catch Exception e
        {:content [{:type "text" :text (ex-message e)}] :isError true}))))

(def ^:private in-flight (atom {}))

(defn- handle! [ctx {:keys [id method params] :as _msg}]
  (case method
    "initialize"
    (send! {:id id :result {:protocolVersion (or (:protocolVersion params) "2025-06-18")
                            :capabilities {:tools {}}
                            :serverInfo {:name "html-channel" :version version/current}}})
    "ping" (send! {:id id :result {}})
    "tools/list" (send! {:id id :result {:tools tools}})
    "tools/call"
    (swap! in-flight assoc id
           (future
             (try (send! {:id id :result (call-tool ctx params)})
                  (catch InterruptedException _ nil)
                  (finally (swap! in-flight dissoc id)))))
    "notifications/cancelled"
    (some-> (get @in-flight (:requestId params)) future-cancel)
    (when (and id (not (re-find #"^notifications/" (str method))))
      (send! {:id id :error {:code -32601 :message (str "method not found: " method)}}))))

(defn serve-stdio!
  "Serves MCP on stdin/stdout until stdin closes, standing by for the HTTP port meanwhile."
  [{:keys [root port max-wait-s]}]
  (let [port (server/port-from port)
        ctx {:root (store/root-from root) :port port :max-wait-s (or max-wait-s default-max-wait-s)}]
    (server/run-standby! port)
    (doseq [line (line-seq (io/reader System/in))
            :when (seq line)]
      (let [msg (try (json/parse-string line true) (catch Exception _ nil))]
        (if msg
          (handle! ctx msg)
          (send! {:id nil :error {:code -32700 :message "parse error"}}))))
    (System/exit 0)))
