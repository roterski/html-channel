(ns html-channel.export
  "Offline copies: a page made into one self-contained .html that runs from disk
  (file://) with no server, its answers kept in the reader's browser and saved
  with Download (CONVENTION, Answering without the server).

  The copy is the page with its three /_kit tags replaced:
    decide.css  -> an inline <style>
    boot.js     -> the hc-offline meta, the page's answers file when the agent has
                   answered asks (<script type=\"application/json\" id=\"hc-asks\">,
                   shown read-only), then boot.js inline
    decide.mjs  -> an import map of every kit module as a data: URL, under a bare
                   name (hc/<path>), then a module importing hc/decide.mjs
  Browsers block relative module imports from file:// and can't resolve them
  inside a data: module, so each module's relative imports are rewritten to the
  bare names. The vendored jsdiff is inlined like a kit module, so diffs and
  hunk choices work offline. The vendored Shiki (about 10 MB) is not: its entry
  modules map to the same Shiki version on jsDelivr, so highlighting, like the
  other libraries, loads from the CDN when online."
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [html-channel.questions :as questions]
            [html-channel.store :as store])
  (:import [java.util Base64]))

(def shiki-version
  "Must equal package.json's shiki, the version `bb vendor` bundled into vendor/shiki."
  "4.6.0")

(def cdn-modules
  "{kit-path URL}: vendored modules an offline copy loads from jsDelivr instead of inlining.
  Each URL serves the module the vendored entry re-exports."
  {"vendor/shiki/shiki.mjs" (str "https://cdn.jsdelivr.net/npm/shiki@" shiki-version "/+esm")
   "vendor/shiki/engine-javascript.mjs" (str "https://cdn.jsdelivr.net/npm/shiki@" shiki-version "/engine/javascript/+esm")})

(def kit-dir "html_channel/kit")

(defn- kit-root
  "The kit directory on the classpath. Pre: resources are a directory, not a jar."
  []
  (let [u (io/resource kit-dir)]
    (when-not (and u (= "file" (.getProtocol u)))
      (throw (ex-info (str "can't find the kit as files on the classpath: " u) {})))
    (fs/path (io/file u))))

(def import-re
  "A relative specifier in a static import/export or a literal dynamic import()."
  #"((?:\bfrom|\bimport)\s*\(?\s*)(['\"])(\.{1,2}/[^'\"]+)\2")

(defn bare-name [kit-path] (str "hc/" kit-path))

(defn- resolve-relative
  "The kit path `spec` names, relative to the module at kit path `from`."
  [from spec]
  (let [parts (reduce (fn [acc seg]
                        (case seg
                          "." acc
                          ".." (if (seq acc)
                                 (pop acc)
                                 (throw (ex-info (str spec " in " from " leaves the kit") {})))
                          (conj acc seg)))
                      (vec (butlast (str/split from #"/")))
                      (str/split spec #"/"))]
    (str/join "/" parts)))

(defn rewrite-imports
  "`source` of the module at kit path `from`, its relative specifiers made bare."
  [from source]
  (str/replace source import-re
               (fn [[_ head q spec]]
                 (str head q (bare-name (resolve-relative from spec)) q))))

(defn- data-url [source]
  (str "data:text/javascript;base64,"
       (.encodeToString (Base64/getEncoder) (.getBytes ^String source "UTF-8"))))

(defn- questions-only?
  "Whether only a questions page loads the module at `kit-path`: it has no offline copy."
  [kit-path]
  (or (str/starts-with? kit-path "path_dependent/")
      (contains? #{"decide/interview.mjs" "squint-set.js" "squint-string.js" "squint-walk.js"} kit-path)))

(defn- kit-modules
  "{kit-path source} of every kit module an ordinary page may load, but boot.js and vendored Shiki,
  imports rewritten."
  [root]
  (into (sorted-map)
        (for [f (concat (fs/glob root "**.mjs") (fs/glob root "*.js"))
              :let [rel (str/replace (str (fs/relativize root f)) "\\" "/")]
              :when (not (or (= "boot.js" rel) (str/starts-with? rel "vendor/shiki/") (questions-only? rel)))]
          [rel (rewrite-imports rel (slurp (fs/file f)))])))

(defn- import-map
  "The import map JSON: each kit module under its bare name, as a data: URL, and
  each of `cdn-modules` under its bare name, as its CDN URL."
  [root]
  (json/generate-string
   {:imports (merge (into {} (for [[rel source] (kit-modules root)] [(bare-name rel) (data-url source)]))
                    (into {} (for [[rel url] cdn-modules] [(bare-name rel) url])))}))

(def kit-tags
  {:css #"<link\b[^>]*\bhref=\"/_kit/decide\.css\"[^>]*>"
   :boot #"<script\b[^>]*\bsrc=\"/_kit/boot\.js\"[^>]*>\s*</script>"
   :runtime #"<script\b[^>]*\bsrc=\"/_kit/decide\.mjs\"[^>]*>\s*</script>"})

(defn- replace-once
  "`html` with the one match of `re` replaced by `replacement` (used literally).
  Throws when `re` matches zero or several times."
  [html re what replacement]
  (let [n (count (re-seq re html))]
    (when-not (= 1 n)
      (throw (ex-info (str "the page has " n " " what " tags, not 1: is it an html-channel page (CONVENTION, Required markup)?")
                      {})))
    (str/replace-first html re (str/re-quote-replacement replacement))))

(defn- script-json
  "`data` as JSON that can sit inside a <script> element: every < is the JSON
  escape \\u003c, so nothing in it can end the script or open a comment."
  [data]
  (str/replace (json/generate-string data) "<" "\\u003c"))

(defn offline-copy
  "The offline copy of `html`, the page `session`/`page` at revision `rev`;
  `answers`, the page's answers file, travels in it when it holds any version."
  [html {:keys [session page rev answers]}]
  (let [root (kit-root)
        meta-tag (str "<meta name=\"hc-offline\" content=\"session=" session "; page=" page "; rev=" rev "; mode=share\">"
                      (when (pos? (:version answers 0))
                        (str "\n<script type=\"application/json\" id=\"hc-asks\">" (script-json answers) "</script>")))]
    (-> html
        (replace-once (:css kit-tags) "/_kit/decide.css"
                      (str "<style>\n" (slurp (fs/file root "decide.css")) "</style>"))
        (replace-once (:boot kit-tags) "/_kit/boot.js"
                      (str meta-tag "\n<script>\n" (slurp (fs/file root "boot.js")) "</script>"))
        (replace-once (:runtime kit-tags) "/_kit/decide.mjs"
                      (str "<script type=\"importmap\">" (import-map root) "</script>\n"
                           "<script type=\"module\">import \"hc/decide.mjs\";</script>")))))

(defn default-out
  "Where export writes when no path is given: next to the page, in its session."
  [root session page rev]
  (str (fs/path (store/session-dir root session) (str page "@" rev ".offline.html"))))

(defn export!
  "Writes the offline copy of `session`/`page` at its current revision (snapshotting
  it first, as serving would) to `out`, else default-out. Returns {:path :rev :bytes}."
  [root session page out]
  (let [f (store/page-file root session page)]
    (when-not (fs/regular-file? f)
      (throw (ex-info (str "no page " session "/" page " under " root) {})))
    (when (questions/questions-page? root session page)
      (throw (ex-info (str page " is a questions page: its questions depend on each other and come from the server, "
                           "so it has no offline copy. Ask on an ordinary page for a reader without the server.") {})))
    (let [rev (store/current-rev! root session page)
          copy (offline-copy (slurp (fs/file f)) {:session session :page page :rev rev
                                                  :answers (store/answers-or-empty root session page)})
          path (or out (default-out root session page rev))
          bytes (.getBytes ^String copy "UTF-8")]
      (some-> (fs/parent path) fs/create-dirs)
      (with-open [o (io/output-stream (fs/file path))] (.write o bytes))
      {:path (str (fs/canonicalize path)) :rev rev :bytes (alength bytes)})))
