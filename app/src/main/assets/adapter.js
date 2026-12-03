/*
 * DeSpotiFUCK page adapter — injected at document start into open.spotify.com
 * and accounts.spotify.com. The ONLY place that knows about Spotify's page.
 *
 * JS -> Kotlin (JSON via the DSF WebMessage object):
 *   {v:1,type:"state",title,artist,album,artUrl,playing,positionMs,durationMs,isAd}
 *   {v:1,type:"auth",loggedIn}
 *   {v:1,type:"log",msg}
 * Kotlin -> JS: {cmd:"play"|"pause"|"next"|"prev"}
 */
(function () {
  "use strict";

  // ---- CONFIG: everything Spotify-specific. All selectors: VERIFY IN SPIKE. ----
  const CONFIG = {
    version: 1,
    loginHosts: ["accounts.spotify.com"],
    selectors: {
      next: '[data-testid="control-button-skip-forward"]',
      prev: '[data-testid="control-button-skip-back"]',
      playPause: '[data-testid="control-button-playpause"]',
      adMarker: '[data-testid="context-item-info-ad-subtitle"]',
      loginButton: '[data-testid="login-button"]',
    },
    tickMs: 1000,
  };

  const COMMAND_TO_ACTION = {
    play: "play",
    pause: "pause",
    next: "nexttrack",
    prev: "previoustrack",
  };
  const COMMAND_TO_SELECTOR = {
    play: "playPause",
    pause: "playPause",
    next: "next",
    prev: "prev",
  };

  function install(win, post) {
    const ms = win.navigator && win.navigator.mediaSession;
    const doc = win.document;
    const handlers = {};
    let media = null;
    let lastStateJson = "";
    let lastLoggedIn = null;

    function log(msg) {
      post({ v: 1, type: "log", msg: String(msg) });
    }

    function isLoginPage() {
      const host = (win.location && win.location.hostname) || "";
      return CONFIG.loginHosts.indexOf(host) !== -1;
    }

    function exists(selectorKey) {
      try {
        return !!doc.querySelector(CONFIG.selectors[selectorKey]);
      } catch (e) {
        return false;
      }
    }

    function reportAuth() {
      const loggedIn = !isLoginPage() && !exists("loginButton");
      if (loggedIn !== lastLoggedIn) {
        lastLoggedIn = loggedIn;
        post({ v: 1, type: "auth", loggedIn: loggedIn });
      }
    }

    function snapshot() {
      const md = ms ? ms.metadata : null;
      const art = md && md.artwork && md.artwork.length ? md.artwork[md.artwork.length - 1].src : null;
      const playing = media ? !media.paused : !!ms && ms.playbackState === "playing";
      const pos = media && isFinite(media.currentTime) ? Math.round(media.currentTime * 1000) : 0;
      const dur = media && isFinite(media.duration) ? Math.round(media.duration * 1000) : 0;
      return {
        v: 1,
        type: "state",
        title: (md && md.title) || "",
        artist: (md && md.artist) || "",
        album: (md && md.album) || "",
        artUrl: art || null,
        playing: playing,
        positionMs: pos,
        durationMs: dur,
        isAd: exists("adMarker"),
      };
    }

    function emitState(force) {
      const s = snapshot();
      const key = JSON.stringify([s.title, s.artist, s.album, s.artUrl, s.playing, s.isAd]);
      if (force || key !== lastStateJson) {
        lastStateJson = key;
        post(s);
      }
    }

    // Capture the page's own media-session handlers, and observe metadata/playbackState.
    if (ms) {
      const proto = Object.getPrototypeOf(ms);
      const nativeSet = proto.setActionHandler;
      const announced = {};
      ms.setActionHandler = function (action, handler) {
        if (!announced[action]) {
          announced[action] = true;
          log("diag: handler registered: " + action);
        }
        handlers[action] = handler;
        try {
          return nativeSet.call(ms, action, handler);
        } catch (e) {
          log("setActionHandler failed: " + e);
        }
      };
      ["metadata", "playbackState"].forEach(function (prop) {
        const d = Object.getOwnPropertyDescriptor(proto, prop);
        if (!d || !d.set) return;
        Object.defineProperty(ms, prop, {
          configurable: true,
          get: function () {
            return d.get.call(ms);
          },
          set: function (v) {
            d.set.call(ms, v);
            emitState(false);
          },
        });
      });
    }

    // Remember whichever media element actually plays (it may never be in the DOM),
    // and report why playback fails.
    if (win.HTMLMediaElement && win.HTMLMediaElement.prototype.play) {
      const nativePlay = win.HTMLMediaElement.prototype.play;
      const watched = typeof WeakSet !== "undefined" ? new WeakSet() : null;
      win.HTMLMediaElement.prototype.play = function () {
        media = this;
        const el = this;
        if (watched && !watched.has(el) && typeof el.addEventListener === "function") {
          watched.add(el);
          el.addEventListener("error", function () {
            const e = el.error;
            log("diag: media error code=" + (e && e.code) + " " + (e && e.message));
          });
          ["stalled", "waiting", "playing", "encrypted"].forEach(function (ev) {
            el.addEventListener(ev, function () { log("diag: media " + ev); });
          });
        }
        const result = nativePlay.apply(this, arguments);
        if (result && typeof result.catch === "function") {
          result.catch(function (err) {
            log("diag: play() rejected: " + (err && err.name) + " " + (err && err.message));
          });
        }
        return result;
      };
    }

    // Silent failures: promise rejections nobody handled, console warnings, websocket drops.
    function errText(e) {
      if (!e) return String(e);
      return ((e.name ? e.name + " " : "") + (e.message || String(e))).slice(0, 200);
    }
    function hostPath(url) {
      try {
        const u = String(url).split("?")[0].replace(/^[a-z]+:\/\//, "");
        return u.slice(0, 90);
      } catch (e) {
        return "?";
      }
    }
    if (typeof win.addEventListener === "function") {
      win.addEventListener("unhandledrejection", function (ev) {
        log("diag: unhandled rejection: " + errText(ev && ev.reason));
      });
    }
    let warnCount = 0;
    if (win.console && typeof win.console.warn === "function") {
      const nativeWarn = win.console.warn;
      win.console.warn = function () {
        if (warnCount < 60) {
          warnCount++;
          try {
            log("diag: warn: " + Array.prototype.map.call(arguments, function (a) {
              return a && a.message ? errText(a) : String(a);
            }).join(" ").slice(0, 200));
          } catch (e) {}
        }
        return nativeWarn.apply(this, arguments);
      };
    }
    if (typeof win.WebSocket === "function") {
      const NativeWS = win.WebSocket;
      const Wrapped = function (url, protocols) {
        const ws = protocols === undefined ? new NativeWS(url) : new NativeWS(url, protocols);
        const where = hostPath(url);
        log("diag: websocket open " + where);
        try {
          ws.addEventListener("close", function (ev) {
            log("diag: websocket closed " + where + " code=" + (ev && ev.code) + " " + ((ev && ev.reason) || ""));
          });
          ws.addEventListener("error", function () { log("diag: websocket error " + where); });
        } catch (e) {}
        return ws;
      };
      Wrapped.prototype = NativeWS.prototype;
      ["CONNECTING", "OPEN", "CLOSING", "CLOSED"].forEach(function (k) { Wrapped[k] = NativeWS[k]; });
      win.WebSocket = Wrapped;
    }
    if (typeof win.fetch === "function") {
      const nativeFetch = win.fetch.bind(win);
      win.fetch = function (input, init) {
        const target = hostPath(input && input.url ? input.url : input);
        return nativeFetch(input, init).catch(function (err) {
          log("diag: fetch failed " + target + " :: " + errText(err));
          throw err;
        });
      };
    }

    // Report which DRM configuration the page asks for and whether the device accepts it.
    const nav = win.navigator;
    if (nav && typeof nav.requestMediaKeySystemAccess === "function") {
      const nativeRmksa = nav.requestMediaKeySystemAccess.bind(nav);
      nav.requestMediaKeySystemAccess = function (keySystem, configs) {
        let summary = "";
        try {
          summary = (configs || []).map(function (c) {
            return (c.audioCapabilities || []).concat(c.videoCapabilities || []).map(function (cap) {
              return cap.contentType + " [" + (cap.robustness || "") + "]";
            }).join(", ") + " persist=" + (c.persistentState || "") + " id=" + (c.distinctiveIdentifier || "");
          }).join(" | ");
        } catch (e) {
          summary = "unreadable config";
        }
        log("diag: EME request " + keySystem + " :: " + summary.slice(0, 300));
        const p = nativeRmksa(keySystem, configs);
        p.then(function (access) {
          let chosen = "";
          try {
            const c = access.getConfiguration();
            chosen = (c.audioCapabilities || []).map(function (cap) { return cap.contentType + " [" + cap.robustness + "]"; }).join(", ");
          } catch (e) {}
          log("diag: EME ok " + keySystem + " :: " + chosen);
        }, function (err) {
          log("diag: EME failed " + keySystem + " :: " + (err && err.name) + " " + (err && err.message));
        });
        return p;
      };
    }

    function handleCommand(msg) {
      const cmd = msg && msg.cmd;
      const action = COMMAND_TO_ACTION[cmd];
      if (!action) {
        log("unknown command: " + JSON.stringify(msg));
        return;
      }
      const h = handlers[action];
      if (typeof h === "function") {
        try {
          h({ action: action });
          return;
        } catch (e) {
          log("handler " + action + " threw: " + e);
        }
      }
      const el = doc.querySelector(CONFIG.selectors[COMMAND_TO_SELECTOR[cmd]]);
      if (el) {
        el.click();
      } else {
        log("no handler or button for " + cmd);
      }
    }

    reportAuth();
    win.setInterval(function () {
      reportAuth();
      const s = snapshot();
      if (s.playing) post(s); // position tick
      else emitState(false);
    }, CONFIG.tickMs);

    return { handleCommand: handleCommand, emitState: emitState };
  }

  if (typeof module !== "undefined" && module.exports) {
    module.exports = { install: install, CONFIG: CONFIG };
  } else if (typeof window !== "undefined" && !window.__dsfInstalled && typeof DSF !== "undefined") {
    window.__dsfInstalled = true;
    const api = install(window, function (m) {
      DSF.postMessage(JSON.stringify(m));
    });
    DSF.onmessage = function (event) {
      try {
        api.handleCommand(JSON.parse(event.data));
      } catch (e) {
        DSF.postMessage(JSON.stringify({ v: 1, type: "log", msg: "bad command: " + e }));
      }
    };
  }
})();
