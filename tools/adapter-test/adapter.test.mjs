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
