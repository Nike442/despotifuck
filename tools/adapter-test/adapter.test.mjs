import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";
import { makePage } from "./fake-page.mjs";

const require = createRequire(import.meta.url);
const { install, CONFIG } = require("../../app/src/main/assets/adapter.js");

function setup(opts) {
  const page = makePage(opts);
  const posted = [];
  const api = install(page.window, (m) => posted.push(m));
  return { page, posted, api };
}
const last = (posted, type) => [...posted].reverse().find((m) => m.type === type);

test("capturesMediaSessionHandlers", () => {
  const { page, api } = setup();
  let calls = 0;
  page.mediaSession.setActionHandler("nexttrack", () => calls++);
  api.handleCommand({ cmd: "next" });
  assert.equal(calls, 1);
  assert.equal(typeof page.mediaSession.nativeHandlers.nexttrack, "function"); // page's own registration still happens
});

test("fallsBackToButtonClick", () => {
  const { page, api } = setup();
  const btn = page.addElement(CONFIG.selectors.next);
  api.handleCommand({ cmd: "next" });
  assert.equal(btn.clicked, 1);
});

test("emitsStateOnMetadataChange", () => {
  const { page, posted } = setup();
  page.mediaSession.metadata = { title: "T", artist: "A", album: "B", artwork: [{ src: "u" }] };
  const s = last(posted, "state");
  assert.ok(s, "a state message was posted");
  assert.equal(s.v, 1);
  assert.equal(s.title, "T");
  assert.equal(s.artist, "A");
  assert.equal(s.album, "B");
  assert.equal(s.artUrl, "u");
  assert.equal(s.isAd, false);
});

test("reportsLoggedOutOnLoginPage", () => {
  const { posted } = setup({ hostname: "accounts.spotify.com" });
  assert.deepEqual(last(posted, "auth"), { v: 1, type: "auth", loggedIn: false });
});

test("flagsAdWhenConfiguredMarkerPresent", () => {
  const { page, posted } = setup();
  page.addElement(CONFIG.selectors.adMarker);
  page.mediaSession.metadata = { title: "Ad", artist: "", album: "", artwork: [] };
  assert.equal(last(posted, "state").isAd, true);
});

test("ignoresUnknownCommand", () => {
  const { posted, api } = setup();
  assert.doesNotThrow(() => api.handleCommand({ cmd: "explode" }));
  assert.ok(last(posted, "log"), "a log message was posted");
});

test("logsActionHandlerRegistrationOncePerAction", () => {
  const { page, posted } = setup();
  page.mediaSession.setActionHandler("nexttrack", () => {});
  page.mediaSession.setActionHandler("nexttrack", () => {});
  const logs = posted.filter((m) => m.type === "log" && m.msg.includes("handler registered: nexttrack"));
  assert.equal(logs.length, 1);
});

test("logsEmeRequestAndFailure", async () => {
  const page = makePage();
  page.window.navigator.requestMediaKeySystemAccess = () => Promise.reject(Object.assign(new Error("nope"), { name: "NotSupportedError" }));
  const posted = [];
  install(page.window, (m) => posted.push(m));
  const cfg = [{ audioCapabilities: [{ contentType: 'audio/mp4; codecs="mp4a.40.2"', robustness: "SW_SECURE_CRYPTO" }] }];
  await assert.rejects(page.window.navigator.requestMediaKeySystemAccess("com.widevine.alpha", cfg));
  const msgs = posted.filter((m) => m.type === "log").map((m) => m.msg);
  assert.ok(msgs.some((m) => m.includes("EME request com.widevine.alpha") && m.includes("SW_SECURE_CRYPTO")), msgs.join("\n"));
  assert.ok(msgs.some((m) => m.includes("EME failed") && m.includes("NotSupportedError")), msgs.join("\n"));
});

test("logsPlayRejection", async () => {
  const page = makePage();
  page.window.HTMLMediaElement.prototype.play = function () {
    return Promise.reject(Object.assign(new Error("blocked"), { name: "NotAllowedError" }));
  };
  const posted = [];
  install(page.window, (m) => posted.push(m));
  const el = new page.window.HTMLMediaElement();
  await assert.rejects(el.play());
  assert.ok(posted.some((m) => m.type === "log" && m.msg.includes("play() rejected: NotAllowedError")));
});

test("logsUnhandledRejections", () => {
  const { page, posted } = setup();
  page.fire("unhandledrejection", { reason: Object.assign(new Error("device not registered"), { name: "PlaybackError" }) });
  assert.ok(posted.some((m) => m.type === "log" && m.msg.includes("unhandled rejection: PlaybackError device not registered")));
});

test("logsWebSocketLifecycle", () => {
  const { page, posted } = setup();
  const ws = new page.window.WebSocket("wss://gue1-dealer.spotify.com/?access_token=SECRET");
  ws.fire("close", { code: 1006, reason: "" });
  const msgs = posted.filter((m) => m.type === "log").map((m) => m.msg);
  assert.ok(msgs.some((m) => m.includes("websocket open gue1-dealer.spotify.com/")), msgs.join("\n"));
  assert.ok(msgs.some((m) => m.includes("websocket closed gue1-dealer.spotify.com/ code=1006")), msgs.join("\n"));
  assert.ok(!msgs.some((m) => m.includes("SECRET")), "token must not be logged");
});

test("logsConsoleWarnings", () => {
  const { page, posted } = setup();
  page.window.console.warn("Unable to transfer playback");
  assert.ok(posted.some((m) => m.type === "log" && m.msg.includes("warn: Unable to transfer playback")));
});
