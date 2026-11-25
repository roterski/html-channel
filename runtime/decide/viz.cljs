(ns decide.viz
  "Renders <pre data-viz=\"<lib>\"> blocks, and inline <span data-viz=\"<lib>\"> ones, with the adapters a page declares in
  <meta name=\"hc-libs\" content=\"<lib> …\">.

  An adapter is /_kit/viz/<lib>.mjs (dashes become underscores; see import-adapter) exporting
  render_BANG_ [blocks fail!] -> Promise. It renders each block it can in
  place, and calls (fail! pre index message) for each one it can't.
  This namespace owns what a reader and the agent see on failure: the block
  keeps its source, a notice follows it, and the error is reported as kind \"viz\".
  That holds for one bad block and for an adapter or library that didn't load.
  Blocks of an undeclared library are reported as kind \"undeclared\" and left alone.")

(defn declared-libs []
  (some-> (js/document.querySelector "meta[name=hc-libs]")
          (.getAttribute "content") (.split #"[\s,]+") (.filter #(pos? (.-length %)))))

(defn import-adapter
  "Loads the adapter of `lib`. Each import is a literal specifier, so html-channel
  export can rewrite it to the module inlined in an offline copy."
  [lib]
  (case lib
    "mermaid" (js/import "../viz/mermaid.mjs")
    "vega-lite" (js/import "../viz/vega_lite.mjs")
    "katex" (js/import "../viz/katex.mjs")
    (js/Promise.reject (js/Error. (str "the kit has no adapter for \"" lib "\"")))))

(defn notice!
  "Shows `text` right after the block, which stays visible as source."
  [pre text]
  (let [n (js/document.createElement "div")]
    (set! (.-className n) "hc-viz-error")
    (set! (.-textContent n) text)
    (.after pre n)))

(defn block-failed!
  "One block of `lib` didn't render: a notice, and a viz error with its index."
  [report! lib pre i message]
  (let [text (str lib " block " i ": " message)]
    (notice! pre text)
    (report! "viz" text (str lib "#" i))))

(defn ^:async render-within!
  "Renders the blocks under `root` (an element or the document); content the kit
  inserts later, such as an answer to an ask, is rendered this way.
  Pre: the DOM under `root` is parsed and its blocks aren't rendered yet.
  `report!` is (fn [kind message source])."
  [report! root]
  (let [declared (or (declared-libs) [])
        blocks (js/Array.from (.querySelectorAll root "pre[data-viz], span[data-viz]"))
        by-lib (group-by #(.. % -dataset -viz) blocks)]
    (doseq [[lib bs] by-lib
            :when (not (.includes declared lib))]
      (report! "undeclared"
               (str (count bs) " <pre data-viz=\"" lib "\"> block(s), but \"" lib
                    "\" isn't listed in <meta name=\"hc-libs\">")
               lib))
    (doseq [lib declared
            :let [bs (get by-lib lib)]
            :when (seq bs)]
      (try
        (let [adapter (js-await (import-adapter lib))]
          (js-await (.render_BANG_ adapter bs (fn [pre i message] (block-failed! report! lib pre i message)))))
        (catch :default e
          (let [why (str lib " didn't load, so its blocks show as source: " (.-message e))]
            (doseq [pre bs] (notice! pre why))
            (report! "viz" (str (count bs) " " why) lib)))))))

(defn start!
  "Pre: the DOM is parsed. `report!` is (fn [kind message source])."
  [report!]
  (render-within! report! js/document))
