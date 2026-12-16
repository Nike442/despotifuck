/*
 * Background page of the built-in extension. Talks to the app over the native port "dsf":
 *   {v:1,type:"blocked",url}   an ad request was cancelled
 *   {v:1,type:"auth",loggedIn} Spotify session cookie (sp_dc) present or not
 *   {v:1,type:"log",msg}       diagnostics
 */
"use strict";

let port = null;
let traceUntil = 0;
let traced = {};
let filter = null;
const queue = [];

function send(message) {
  message.v = 1;
  if (port) {
    port.postMessage(message);
  } else if (queue.length < 200) {
    queue.push(message);
  }
}

function connect() {
  try {
    port = browser.runtime.connectNative("dsf");
  } catch (e) {
    port = null;
    setTimeout(connect, 2000);
    return;
  }
  port.onMessage.addListener(function (msg) {
    if (msg && msg.cmd === "trace") {
      traceUntil = Date.now() + (msg.seconds || 20) * 1000;
      traced = {};
      send({ type: "log", msg: "trace: recording servers for " + (msg.seconds || 20) + "s" });
    } else if (msg && msg.cmd === "trace-api") {
      startApiTrace(msg.seconds || 180);
    } else if (msg && msg.cmd === "page-new") {
      session.forgetDevice();
    } else if (msg && msg.cmd === "logout") {
      session.forgetLogin();
    } else if (msg && msg.cmd === "call") {
      calls.run(msg).then(send);
    } else if (msg && msg.cmd === "probe") {
      calls.probe(msg.op, msg.variables).then(function (r) {
        if (r.ok) send({ type: "dump", name: msg.op + ".response", body: r.body });
        else send({ type: "log", msg: "probe " + msg.op + " failed: " + r.error });
      });
    } else if (msg && msg.cmd === "probe-post") {
      calls.probePost(msg.address, msg.body).then(function (r) {
        if (r.ok) send({ type: "dump", name: msg.name + ".response", body: r.body });
        else send({ type: "log", msg: "probe-post " + msg.name + " failed: " + r.error });
      });
    } else if (msg && msg.cmd === "probe-get") {
      calls.probeGet(msg.url).then(function (r) {
        if (r.ok) send({ type: "dump", name: msg.name + ".response", body: r.body });
        else send({ type: "log", msg: "probe-get " + msg.name + " failed: " + r.error });
      });
    }
  });
  port.onDisconnect.addListener(function () {
    port = null;
    setTimeout(connect, 2000); // the app may not have registered its side yet
  });
  while (queue.length) port.postMessage(queue.shift());
  lastAuth = null; // resend login state to a fresh app connection
  checkAuth();
}

fetch(browser.runtime.getURL("rules.txt"))
  .then(function (r) { return r.text(); })
  .then(function (text) {
    filter = DsfFilter.create(text.split("\n"));
    send({ type: "log", msg: "diag: ad filter loaded" });
  })
  .catch(function (e) { send({ type: "log", msg: "diag: ad filter failed to load " + e }); });

browser.webRequest.onBeforeRequest.addListener(
  function (details) {
    if (Date.now() < traceUntil) {
      try {
        const u = new URL(details.url);
        const key = u.hostname + "/" + (u.pathname.split("/")[1] || "") + " [" + details.type + "]";
        if (!traced[key]) {
          traced[key] = true;
          send({ type: "log", msg: "trace: " + key });
        }
      } catch (e) {}
    }
    if (filter && filter.shouldBlock(details.url)) {
      send({ type: "blocked", url: details.url });
      return { cancel: true };
    }
    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking"]
);

let lastAuth = null;
function checkAuth() {
  browser.cookies.get({ url: "https://open.spotify.com/", name: "sp_dc" }).then(
    function (cookie) {
      const loggedIn = !!(cookie && cookie.value);
      if (loggedIn !== lastAuth) {
        lastAuth = loggedIn;
        send({ type: "auth", loggedIn: loggedIn });
      }
    },
    function (e) { send({ type: "log", msg: "diag: cookie check failed " + e }); }
  );
}
if (browser.cookies.onChanged) {
  browser.cookies.onChanged.addListener(function (change) {
    if (change.cookie && change.cookie.name === "sp_dc") checkAuth();
  });
}
setInterval(checkAuth, 5000);
connect();

// ---- API trace (discovery): what the web player asks Spotify's API, with full responses saved by the app ----

let apiTraceUntil = 0;
let apiSeen = {};
let apiDumped = {};
let apiHeadersLogged = {};
let apiCommands = 0;
let apiTransfers = 0;
let apiStates = 0;

function startApiTrace(seconds) {
  apiTraceUntil = Date.now() + seconds * 1000;
  apiSeen = {};
  apiDumped = {};
  apiHeadersLogged = {};
  apiCommands = 0;
  apiTransfers = 0;
  apiStates = 0;
  send({ type: "log", msg: "trace-api: recording for " + seconds + "s" });
}

function isApiHost(host) {
  return host === "api-partner.spotify.com" || host.indexOf("spclient") !== -1;
}

function bodyText(details) {
  const rb = details.requestBody;
  if (!rb || !rb.raw || !rb.raw.length) return "";
  const decoder = new TextDecoder("utf-8");
  return rb.raw.map(function (part) { return part.bytes ? decoder.decode(part.bytes) : ""; }).join("");
}

function dumpResponse(requestId, name) {
  try {
    const filter = browser.webRequest.filterResponseData(requestId);
    const decoder = new TextDecoder("utf-8");
    let text = "";
    filter.ondata = function (e) {
      text += decoder.decode(e.data, { stream: true });
      filter.write(e.data);
    };
    filter.onstop = function () {
      filter.close();
      send({ type: "dump", name: name, body: text });
    };
    filter.onerror = function () {
      send({ type: "log", msg: "trace-api: could not read response of " + name + ": " + filter.error });
    };
  } catch (e) {
    send({ type: "log", msg: "trace-api: response capture failed for " + name + ": " + e });
  }
}

browser.webRequest.onBeforeRequest.addListener(
  function (details) {
    if (Date.now() >= apiTraceUntil) return {};
    let u;
    try {
      u = new URL(details.url);
    } catch (e) {
      return {};
    }
    if (!isApiHost(u.hostname)) return {};
    const line = DsfTrace.describe(details.method, details.url);
    if (!apiSeen[line]) {
      apiSeen[line] = true;
      send({ type: "log", msg: "trace-api: " + line });
    }
    const body = bodyText(details);
    if (u.pathname.indexOf("/pathfinder/") !== -1) {
      const info = DsfTrace.opFromBody(body || u.search.slice(1));
      if (info) send({ type: "log", msg: "trace-api: op " + info.op }); // every one, name only: times song-change signals
      if (info && !apiDumped[info.op]) {
        apiDumped[info.op] = true;
        send({ type: "log", msg: "trace-api: pathfinder " + info.op + " hash=" + info.hash.slice(0, 8) });
        send({ type: "dump", name: info.op + ".request", body: body || decodeURIComponent(u.search.slice(1)) });
        dumpResponse(details.requestId, info.op);
      }
    } else if (/\/(connect-state|track-playback)\/v1\/devices(\/|$)/.test(u.pathname) && body && apiStates < 12) {
      apiStates += 1; // what the page itself reports about its player (M3 discovery; its first registration too)
      send({ type: "dump", name: "state-" + apiStates, body: JSON.stringify({ url: line, body: body }) });
      if (details.method === "POST") dumpResponse(details.requestId, "state-" + apiStates + ".response");
    } else if (u.pathname.indexOf("/connect-state/v1/player/command") !== -1) {
      apiCommands += 1;
      send({ type: "dump", name: "command-" + apiCommands, body: JSON.stringify({ url: line, body: body }) });
    } else if (u.pathname.indexOf("/connect-state/v1/connect/transfer") !== -1) {
      apiTransfers += 1; // the page's "play here" before its own first play (2026-12-15)
      send({ type: "dump", name: "transfer-" + apiTransfers, body: JSON.stringify({ url: line, body: body }) });
      dumpResponse(details.requestId, "transfer-" + apiTransfers + ".response");
    }
    return {};
  },
  { urls: ["https://api-partner.spotify.com/*", "https://*.spotify.com/*"] },
  ["blocking", "requestBody"]
);

browser.webRequest.onBeforeSendHeaders.addListener(
  function (details) {
    if (Date.now() >= apiTraceUntil) return;
    let host;
    try {
      host = new URL(details.url).hostname;
    } catch (e) {
      return;
    }
    const kind = host === "api-partner.spotify.com" ? "api-partner" : host.indexOf("spclient") !== -1 ? "spclient" : null;
    if (!kind || apiHeadersLogged[kind]) return;
    apiHeadersLogged[kind] = true;
    const names = (details.requestHeaders || []).map(function (h) { return h.name.toLowerCase(); });
    send({ type: "log", msg: "trace-api: " + kind + " headers " + names.join(", ") }); // names only, never values
  },
  { urls: ["https://api-partner.spotify.com/*", "https://*.spotify.com/*"] },
  ["requestHeaders"]
);

// ---- Bridge: Spotify's API with the page's own session (see session.js, hashes.js, calls.js) ----

const session = DsfSession.create(DsfConfig);
const hashes = DsfHashes.create(DsfConfig);
const HASHES_KEY = "dsfHashes";
// What each later script defined, kept between app starts (content-hashed URLs never change).
const hashesRestored = browser.storage.local.get(HASHES_KEY)
  .then(function (s) { hashes.restore(s && s[HASHES_KEY]); })
  .catch(function (e) { send({ type: "log", msg: "diag: hashes: could not restore: " + e }); });

/** A hash for a query: from the scripts read so far, else from the main bundle's later scripts (searched once). */
function findHash(op) {
  let fetched = 0;
  const started = Date.now();
  return hashesRestored
    .then(function () {
      return hashes.find(op, function (url) {
        fetched++;
        return fetch(url).then(function (r) {
          if (!r.ok) throw new Error("http-" + r.status);
          return r.text();
        });
      });
    })
    .then(function (hash) {
      if (fetched > 0) {
        const msg = hash ? "found after " + fetched + " chunks " + (Date.now() - started) + "ms" : "not in " + fetched + " chunks";
        send({ type: "log", msg: "diag: hashes: " + op + " " + msg });
        browser.storage.local.set({ [HASHES_KEY]: hashes.snapshot() }).catch(function () {});
      }
      return hash;
    });
}
const calls = DsfCalls.create({
  config: DsfConfig,
  session: session,
  hashes: hashes,
  normalize: DsfNormalize,
  fetch: function (url, init) { return fetch(url, init); },
  log: function (line) { send({ type: "log", msg: line }); },
  findHash: findHash,
});
const scannedBundles = {};
let tokensSeen = 0;
let deviceLogged = null;

/** Logs when the player's device id changes: its first 4 characters only, enough to tell two apart. */
function noteDevice(source) {
  const id = session.deviceId();
  if (!id || id === deviceLogged) return;
  deviceLogged = id;
  send({ type: "log", msg: "diag: player device " + id.slice(0, 4) + "… (from " + source + ")" });
}

browser.webRequest.onBeforeSendHeaders.addListener(
  function (details) {
    if (session.observe(details.method, details.url, details.requestHeaders)) {
      tokensSeen++;
      send({ type: "log", msg: "diag: session: token " + (tokensSeen === 1 ? "captured" : "renewed") }); // never the value
    }
    noteDevice(DsfTrace.describe(details.method, details.url));
  },
  { urls: ["https://api-partner.spotify.com/*", "https://*.spotify.com/*"] },
  ["requestHeaders"]
);

// the page's player registration: on a cold start the only place that names its player's device id (2026-12-15)
browser.webRequest.onBeforeRequest.addListener(
  function (details) {
    if (details.method === "POST") {
      session.observeBody(details.method, details.url, bodyText(details));
      noteDevice("the page's registration");
    }
  },
  { urls: ["https://*.spotify.com/track-playback/v1/devices*"] }, // session.js checks the exact path
  ["requestBody"]
);

browser.webRequest.onBeforeRequest.addListener(
  function (details) {
    if (scannedBundles[details.url] || !hashes.isBundle(details.url)) return;
    scannedBundles[details.url] = true;
    fetch(details.url)
      .then(function (r) { return r.text(); })
      .then(function (text) {
        const n = hashes.scan(text, details.url);
        const later = hashes.chunkUrls(text);
        if (later.length > 0) hashes.addChunks(later);
        if (n > 0 || later.length > 0) {
          send({ type: "log", msg: "diag: hashes: " + n + " from " + details.url.split("/").pop() + (later.length ? ", " + later.length + " later scripts listed" : "") });
        }
      })
      .catch(function (e) { send({ type: "log", msg: "diag: could not read bundle: " + e }); });
  },
  { urls: ["https://open.spotifycdn.com/*"] }
);

// ---- The song the page is playing (M3): its own requests name it; the uri goes to the app, never to the log ----

const nowTrack = DsfNowTrack.create(DsfConfig);
browser.webRequest.onBeforeRequest.addListener(
  function (details) {
    const uri = nowTrack.observe(details.url, bodyText(details), details.originUrl);
    if (uri) send({ type: "track", uri: uri });
  },
  { urls: ["https://api-partner.spotify.com/pathfinder/*"] },
  ["requestBody"]
);

// ---- Spotify's own requests that fail: why the page may say "Spotify can't play this right now" ----

const failures = DsfFailures.create({ now: Date.now });
function reportFailure(details) {
  const line = failures.describe(details);
  if (line) send({ type: "log", msg: line });
}
browser.webRequest.onCompleted.addListener(reportFailure, { urls: ["<all_urls>"] });
browser.webRequest.onErrorOccurred.addListener(reportFailure, { urls: ["<all_urls>"] });
