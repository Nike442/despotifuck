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
