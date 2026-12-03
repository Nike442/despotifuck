// Minimal stand-in for the browser objects adapter.js touches.
export function makePage({ hostname = "open.spotify.com" } = {}) {
  class FakeMediaSession {}
  let metadata = null;
  let playbackState = "none";
  Object.defineProperty(FakeMediaSession.prototype, "metadata", {
    get() { return metadata; },
    set(v) { metadata = v; },
    configurable: true,
  });
  Object.defineProperty(FakeMediaSession.prototype, "playbackState", {
    get() { return playbackState; },
    set(v) { playbackState = v; },
    configurable: true,
  });
  FakeMediaSession.prototype.setActionHandler = function (action, handler) {
    this.nativeHandlers = this.nativeHandlers || {};
    this.nativeHandlers[action] = handler;
  };

  const mediaSession = new FakeMediaSession();
  const elements = {};
  const timers = [];

  class HTMLMediaElement {
    constructor() { this.paused = true; this.currentTime = 0; this.duration = NaN; }
    play() { this.paused = false; return Promise.resolve(); }
  }

  const listeners = {};
  class FakeWebSocket {
    constructor(url) { this.url = url; this.handlers = {}; FakeWebSocket.last = this; }
    addEventListener(type, fn) { (this.handlers[type] = this.handlers[type] || []).push(fn); }
    fire(type, ev) { (this.handlers[type] || []).forEach((fn) => fn(ev || {})); }
  }
  const window = {
    addEventListener: (type, fn) => { (listeners[type] = listeners[type] || []).push(fn); },
    WebSocket: FakeWebSocket,
    console: { warn: () => {} },
    navigator: { mediaSession },
    document: {
      querySelector: (sel) => elements[sel] || null,
      readyState: "complete",
    },
    location: { hostname, href: `https://${hostname}/` },
    HTMLMediaElement,
    setInterval: (fn) => { timers.push(fn); return timers.length; },
    clearInterval: () => {},
  };

  return {
    window,
    fire(type, ev) { (listeners[type] || []).forEach((fn) => fn(ev)); },
    mediaSession,
    addElement(sel) {
      const el = { clicked: 0, click() { this.clicked++; } };
      elements[sel] = el;
      return el;
    },
    tick() { timers.forEach((fn) => fn()); },
  };
}
