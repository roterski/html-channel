// html-channel frame script. A classic script for a document shown in a
// sandboxed frame (<iframe sandbox="allow-scripts">), loaded in <head> before
// any other script. The frame's origin is opaque: it can't reach the page
// around it, save an answer or read a file of the session. All it can do is
// post messages, so this script gives the kit and the document's own code the
// parts of window.htmlChannel that make sense there, as messages to the host.
//
// Frame -> host, each {hcFrame: TYPE, …}:
//   ready                      the kit's controls work; the host answers with a host message
//   height  {height}           the document's height in CSS px, on every change
//   state   {state, settings}  what the reader set, for the host to give back later, and
//                              the same in words ("speed = 5"), or null when nothing is set.
//                              A control's text that would make the message longer than 16,384
//                              characters as JSON is null instead, and reported as an error.
//                              Where that isn't enough, no control's value is in the state
//   error   {kind, message}    a script error, a failed load or a kit report; each once, 20 at most
//   leave                      the reader pressed Escape
//   probed                     during a check: the interaction probe is done
// Host -> frame:
//   {hcFrame: "host", hidden, state}   answers ready, and again when `hidden` changes;
//                                      state (null when there is none) counts only in the first
//
// The host must check event.source: event.origin is "null" for every such frame.
(function () {
  if (window.htmlChannel && window.htmlChannel.frame) return;
  var check = new URLSearchParams(location.search).get("_check");
  var hc = window.htmlChannel = window.htmlChannel || {};
  hc.frame = true;
  hc.checking = check !== null;
  hc.paused = false;

  hc.tell = function (type, detail) {
    parent.postMessage(Object.assign({ hcFrame: type }, detail), "*");
  };

  var reported = new Set();
  hc.reportError = function (kind, message) {
    message = String(message).slice(0, 2000);
    var key = kind + " " + message;
    if (reported.has(key) || reported.size >= 20) return;
    reported.add(key);
    hc.tell("error", { kind: kind, message: message });
  };

  // The document's own state, beyond the controls the kit saves by itself.
  // It comes back as hc-restore {state} on document, and can be read as
  // hc.ownState, so that parts of a document can each add theirs to it.
  // The host keeps it as JSON. What JSON would change without a word is refused
  // aloud, and so is a state too large for the host's 16 KB limit on a message;
  // the last one is then kept. saveState(undefined) means that nothing is saved.
  //
  // Kept as text, so a document that goes on changing the object it saved, or was
  // given, can't change what was accepted. hc.ownState is a copy of it, the same one
  // until the next saveState: a change made in it can be saved. The kit reports
  // hc.acceptedJson(), never that copy.
  var acceptedJson, ownCopy;
  hc.acceptedJson = function () { return acceptedJson; };
  Object.defineProperty(hc, "ownState", { get: function () { return ownCopy; } });
  hc.saveState = function (own) {
    try {
      accept(own);
    } finally {   // refused or not, the document may still hold and change the old copy
      ownCopy = acceptedJson === undefined ? undefined : JSON.parse(acceptedJson);
    }
  };

  // "01" is a field of its own, not the entry at 1
  function isIndex(key, list) { return String(key >>> 0) === key && key >>> 0 < list.length; }

  // What JSON can't give back as it was, named for the reader of the error; null when it can.
  // A field that isn't enumerable is dropped without a word, as every copy of an object does.
  function unkeepable(value) {
    if (value === null || typeof value === "string" || typeof value === "boolean") return null;
    if (typeof value === "number") return isFinite(value) ? null : String(value);
    if (typeof value === "object") {
      var proto = Object.getPrototypeOf(value);
      var list = Array.isArray(value) && proto === Array.prototype;
      if (list || proto === null || proto === Object.prototype) {
        if (typeof value.toJSON === "function") return "an object with toJSON";
        if (Object.getOwnPropertySymbols(value).some(function (s) { return Object.prototype.propertyIsEnumerable.call(value, s); })) return "a field named by a Symbol";
        if (list && Object.keys(value).some(function (k) { return !isIndex(k, value); })) return "a list with named fields";
        return null;
      }
      var name = proto.constructor && proto.constructor.name || "object of a class";
      return (/^[AEIOU]/i.test(name) ? "an " : "a ") + name;
    }
    return { undefined: "an unset entry in a list", bigint: "a BigInt", symbol: "a Symbol" }[typeof value] || "a function";
  }

  function accept(own) {
    var refused = null;
    var json = JSON.stringify(own, function (key, value) {
      if (refused) return null;
      var held = this[key];   // a Date is already text in `value`
      // an undefined field reads back as undefined, an undefined list entry as null
      if (held !== undefined || Array.isArray(this)) refused = unkeepable(held);
      return refused ? null : value;
    });
    if (refused) {
      hc.reportError("js", "saveState: " + refused + " can't be kept, because JSON would change or drop it: save plain lists, plain objects, finite numbers, texts, true, false or null in its place, and a list's own fields apart, as {rows: [...list], columns: list.columns}");
      return;
    }
    var size = (json || "").length;
    if (size > 12000) {
      hc.reportError("js", "saveState: " + size + " characters can't be kept, 12000 at most: save what redraws the picture, not the picture");
      return;
    }
    acceptedJson = json;
    if (hc.stateChanged) hc.stateChanged();
  }

  window.addEventListener("error", function (e) {
    var t = e.target;
    if (t && t !== window && t.nodeType === 1) {
      hc.reportError("load", "failed to load <" + t.tagName.toLowerCase() + "> " + (t.src || t.href || ""));
    } else {
      hc.reportError("js", (e.message || String(e.error)) + (e.lineno ? " (line " + e.lineno + ")" : ""));
    }
  }, true);
  window.addEventListener("unhandledrejection", function (e) {
    hc.reportError("js", "unhandled rejection: " + (e.reason && e.reason.message ? e.reason.message : e.reason));
  });
  document.addEventListener("securitypolicyviolation", function (e) {
    hc.reportError("load", "blocked " + (e.blockedURI || "a resource") + ": a frame loads only from the kit and the pinned CDN");
  });

  // headless Chrome under --virtual-time-budget runs no animation frames (see boot.js)
  if (hc.checking) {
    var frameStart = Date.now();
    window.requestAnimationFrame = function (f) {
      return setTimeout(function () { f(Date.now() - frameStart); }, 16);
    };
    window.cancelAnimationFrame = function (id) { clearTimeout(id); };
  }
})();
