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
//                              the same in words ("speed = 5"), or null when nothing is set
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
  // It comes back as hc-restore {state} on document. A host may drop a message
  // of more than 16 KB, so a larger state is refused aloud and the last one kept.
  hc.saveState = function (own) {
    var size = (JSON.stringify(own) || "").length;
    if (size > 12000) {
      hc.reportError("js", "saveState: " + size + " characters can't be kept, 12000 at most: save what redraws the picture, not the picture");
      return;
    }
    hc.ownState = own;
    if (hc.stateChanged) hc.stateChanged();
  };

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
