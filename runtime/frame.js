// html-channel frame script. A classic script for a document shown in a
// sandboxed frame (<iframe sandbox="allow-scripts">), loaded in <head> before
// any other script. The frame's origin is opaque: it can't reach the page
// around it, save an answer or read a file of the session. All it can do is
// post messages, so this script gives the kit and the document's own code the
// parts of window.htmlChannel that make sense there, as messages to the host.
//
// Frame -> host, each {hcFrame: TYPE, …}:
//   ready                      the kit's controls work; the host answers with a host message.
//                              Until it does, the document gets no click, key or focus
//   height  {height}           the document's height in CSS px, on every change
//   state   {state, settings}  what the reader set, for the host to give back later, and
//                              the same in words ("speed = 5"), or null when nothing is set.
//                              A control's text that would make the message longer than 16,384
//                              characters as JSON is null instead, and reported as an error.
//                              Where that isn't enough, no control's value is in the state
//   error   {kind, message}    a script error, a failed load or a kit report; each once, 20 at most
//   leave                      the reader pressed Escape
//   settled {id}               answers the ask message of that id: every state before it is told
//   probed                     during a check: the interaction probe is done
// Host -> frame:
//   {hcFrame: "host", hidden, state}   answers ready, and again when `hidden` changes;
//                                      state (null when there is none) counts only in the first
//   {hcFrame: "ask", id}               before the host uses the settings: what the reader set and
//                                      the host doesn't know yet is told at once, as a state message,
//                                      and then settled. An older kit doesn't answer, and a busy
//                                      document answers late, so nothing that must happen may depend on it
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

  // Every event by which the reader may set a control, "input" and "change" apart.
  // One list for both uses below, so neither misses a type that the other has.
  var readerEventTypes = [
    "pointerdown", "pointermove", "pointerup", "pointercancel", "pointerover", "pointerout", "pointerenter", "pointerleave",
    "mousedown", "mousemove", "mouseup", "mouseover", "mouseout", "mouseenter", "mouseleave",
    "click", "dblclick", "auxclick", "contextmenu", "touchstart", "touchmove", "touchend", "touchcancel",
    "keydown", "keypress", "keyup", "wheel", "copy", "cut", "paste",
    "dragstart", "drag", "dragend", "dragenter", "dragover", "dragleave", "drop"];

  // The reader's events don't reach the document until the host has answered and the
  // saved settings are back: what they set before that would be lost or undone. Inert
  // keeps the events and the focus from elements; the listeners below, added before
  // any other script's, keep the events from listeners on document and window. They
  // don't prevent the default, so the reader can scroll past. The kit then
  // calls hc.admitReader. When the kit fails to load or start nobody does, so the
  // document's load, which comes after the kit has run, admits the reader too.
  // A check has no reader, and a document opened on its own has no host.
  var admitted = false;
  hc.kitStarted = false;
  hc.admitReader = function () {
    admitted = true;
    readerEventTypes.forEach(function (type) { window.addEventListener(type, checkStopLast, { capture: true, passive: true }); });
    document.documentElement.inert = false;
  };
  if (!hc.checking && parent !== window) {
    document.documentElement.inert = true;
    readerEventTypes.forEach(function (type) {
      window.addEventListener(type, function (e) {
        if (e.isTrusted && !admitted) e.stopImmediatePropagation();
      }, { capture: true, passive: true });
    });
  }
  window.addEventListener("load", function () { if (!hc.kitStarted) hc.admitReader(); });

  // Whether the reader has done something that may set a control. An event that a
  // script sends isn't the reader's, and neither is scrolling past the document:
  // a finger that scrolls ends in pointercancel, and a wheel counts by itself only
  // when the document took it. Any of them counts when it changed a setting, below.
  hc.touched = false;
  function touch(e) { if (e.isTrusted && admitted) hc.touched = true; }
  ["click", "keydown", "input", "pointerup", "drop"].forEach(function (type) {
    window.addEventListener(type, touch, true);
  });
  window.addEventListener("pointerdown", function (e) { if (e.pointerType !== "touch") touch(e); }, true);
  window.addEventListener("wheel", function (e) {
    setTimeout(function () { if (e.defaultPrevented) touch(e); }, 0);   // once its handlers have run
  }, { capture: true, passive: true });

  // An event whose handlers changed a setting is the reader's doing, whatever its type.
  // The settings are compared while the event is under way, before the next animation
  // frame, so a document that moves by itself isn't taken for one the reader set.
  // Once the reader has set something, each event's changes are reported right after it.
  // The kit adds hc.settingsJson and hc.reportUnseen when it starts to follow the settings.
  //
  // hc.readerActed: whether any such event has come, one that set nothing included. Until
  // then an "input" that a script sends, or a scrub that moves, can't be the reader's
  // doing, and the kit ignores it.
  //
  // The window's own focus event is one too: the Tab key that brings the reader into the
  // document is pressed outside it. It isn't in readerEventTypes, whose events are stopped
  // until the reader is admitted; inert already keeps the focus out until then.
  hc.readerActed = false;
  var waitingComparisons = new Set();
  function runWaitingComparisons() { waitingComparisons.forEach(function (compare) { compare(); }); }
  // An event stopped on the window in the capture phase reaches no node after it, so the
  // check has to run on the window itself, after the document's own listeners. This one is
  // added when the reader is admitted, once the document's scripts have run, and goes to the
  // end again at every event of the reader's, behind any that were added since. Not at one
  // that a script sends: sent while the reader's is under way, it would move this listener
  // before the reader's event got to it, and the browser would then skip it for that event.
  var stopCheckOf = new WeakMap();   // event -> its compareIfStopped
  function checkStopLast(e) {
    if (!e.isTrusted) return;
    var options = { capture: true, passive: true };
    window.removeEventListener(e.type, checkStopLast, options);
    window.addEventListener(e.type, checkStopLast, options);
    var compareIfStopped = stopCheckOf.get(e);
    if (compareIfStopped) compareIfStopped(e);
  }
  var startTimeout = window.setTimeout.bind(window);   // the one below runs the waiting comparisons first
  readerEventTypes.concat("focus").forEach(function (type) {
    window.addEventListener(type, function (e) {
      if (!e.isTrusted || !admitted) return;
      if (type === "focus" && e.target !== window) return;   // a script's focus() sends an element's too
      hc.readerActed = true;
      if (!hc.settingsJson) return;
      var before = hc.touched ? null : hc.settingsJson();
      var lastStop = e.bubbles ? window : e.target;   // enter and leave events don't bubble
      // Not for the window's focus event, which comes before the element's, whose handlers
      // are the ones that may set a control
      var path = type === "focus" ? [] : e.composedPath();
      // event === e: not after one that a handler sends meanwhile
      function compareAtEnd(event) {
        if (event === e && (e.cancelBubble || e.currentTarget === lastStop)) compare();
      }
      function compareIfStopped(event) { if (event === e && e.cancelBubble) compare(); }
      function compare() {
        if (!waitingComparisons.delete(compare)) return;   // already done
        clearTimeout(timer);
        path.forEach(function (node) {
          node.removeEventListener(type, compareAtEnd);
          node.removeEventListener(type, compareIfStopped, true);
        });
        if (before !== null && before !== hc.settingsJson()) hc.touched = true;
        hc.reportUnseen();
      }
      // Added now, so they run after the document's own on the same node, those after the
      // one that stopped the event included. The window's capture listeners are running already,
      // so there checkStopLast does it.
      path.forEach(function (node) {
        node.addEventListener(type, compareAtEnd, { passive: true });
        if (node !== window) node.addEventListener(type, compareIfStopped, { capture: true, passive: true });
      });
      if (path.length) stopCheckOf.set(e, compareIfStopped);
      // this one keeps the listeners above from running, so compare right after the handler
      if (path.length) e.stopImmediatePropagation = function () {
        Event.prototype.stopImmediatePropagation.call(e);
        queueMicrotask(compare);
      };
      // for the focus, and for an event stopped where the above can't see it, in a closed
      // shadow root or by a window listener added since the last event of its type: before the
      // document's next animation frame or timer callback, or in a timer when neither comes first
      waitingComparisons.add(compare);
      var timer = startTimeout(compare, 0);
    }, { capture: true, passive: true });
  });
  var requestFrame = window.requestAnimationFrame.bind(window);
  window.requestAnimationFrame = function (f) {
    return requestFrame(function (time) {
      runWaitingComparisons();
      f(time);
    });
  };
  ["setTimeout", "setInterval"].forEach(function (name) {
    var start = window[name].bind(window);
    window[name] = function (f) {
      var args = Array.prototype.slice.call(arguments);
      if (typeof f === "function") {   // it may also be code as text
        args[0] = function () {
          runWaitingComparisons();
          f.apply(this, arguments);
        };
      }
      return start.apply(null, args);
    };
  });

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
