(ns decide.http
  "Transport to the html-channel server the page was loaded from.
  Pre: the page URL is /<mount>/<session>/<page>.html.")

(defn page-context []
  (let [parts (-> js/location .-pathname (.split "/"))
        file (.pop parts)]
    {:base (str (.-origin (js/URL. (.-url js/import.meta))) (.join parts "/"))
     :session (aget parts (dec (.-length parts)))
     :page (.replace file #"\.html?$" "")}))

(defn ^:async get-json [url]
  (try
    (let [r (js-await (js/fetch url {:cache "no-store"}))]
      (when (.-ok r) (js-await (.json r))))
    (catch :default _ nil)))

(defn ^:async post-entry
  "Sends one entry. {:outcome \"saved\"}; {:outcome \"rejected\" :reason text} when
  the server refuses the entry itself (a 4xx), so resending can't help; else
  {:outcome \"unreachable\"}."
  [url entry]
  (try
    (let [r (js-await (js/fetch url {:method "POST" :body (js/JSON.stringify entry)}))
          status (.-status r)]
      (cond
        (.-ok r) {:outcome "saved"}
        (and (>= status 400) (< status 500)) {:outcome "rejected" :reason (js-await (.text r))}
        :else {:outcome "unreachable"}))
    (catch :default _ {:outcome "unreachable"})))

(defn ^:async get-answers
  "The page's answers file (decide.asks): {:answers file}; {:missing true} while the
  agent hasn't answered anything; {:error text} when it isn't JSON; nil when the
  server is unreachable."
  [url]
  (try
    (let [r (js-await (js/fetch url {:cache "no-store"}))]
      (cond
        (= 404 (.-status r)) {:missing true}
        (not (.-ok r)) nil
        :else (let [text (js-await (.text r))]
                (try {:answers (js/JSON.parse text)}
                     (catch :default e {:error (str "it isn't JSON: " (.-message e))})))))
    (catch :default _ nil)))

(defn events
  "Opens the page's event stream (html-channel.events) for a tab showing revision
  `rev`. The browser reconnects by itself, sending the last event's id, so a
  reconnect asks only for newer revisions. Returns a fn that closes the stream.
  `handlers`: {:page (fn [{:rev :mode :html}]) :open (fn []) :error (fn [])}."
  [url rev {:keys [page open error]}]
  (let [es (js/EventSource. (str url "&rev=" rev))]
    (.addEventListener es "open" (fn [_] (open)))
    (.addEventListener es "error" (fn [_] (error)))
    (.addEventListener es "page" (fn [e] (page (js/JSON.parse (.-data e)))))
    (fn [] (.close es))))

(defn page-rev
  "The revision the page's markup is: its hc-rev meta, which the server stamps
  on every page it serves; nil when it has none."
  []
  (some-> (js/document.querySelector "meta[name=hc-rev]") (.getAttribute "content") (js/parseInt 10)))

(defn transport []
  (let [{:keys [base session page]} (page-context)
        q (str "?page=" (js/encodeURIComponent page))]
    {:page page
     :session session
     :mode "served"
     :page-rev (page-rev)
     :send! (fn [entry] (post-entry (str base "/_decisions") entry))
     :load (fn [] (get-json (str base "/_decisions" q)))
     :poll (fn [] (get-json (str base "/_rev" q)))
     :questions (fn [] (get-json (str base "/_questions" q)))
     :events (fn [rev handlers] (events (str base "/_events" q) rev handlers))
     :answers (fn [] (get-answers (str base "/" (js/encodeURIComponent page) ".asks.json")))}))
