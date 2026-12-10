import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const config = require("../../app/src/main/assets/dsf-ext/config.js");
const nowtrack = require("../../app/src/main/assets/dsf-ext/nowtrack.js");

const API = "https://api-partner.spotify.com/pathfinder/v2/query";
const signal = () => JSON.stringify(require("./fixtures/song-signal-request.json"));
const body = (op, variables) => JSON.stringify({ variables: variables, operationName: op, extensions: { persistedQuery: { version: 1, sha256Hash: "1".repeat(64) } } });

test("observe_signalRequest_givesTheTrack", () => {
  assert.equal(nowtrack.create(config).observe(API, signal()), "spotify:track:fixtureNow1");
});

test("observe_sameTrackAgain_reportedAgain", () => {
  // after a page rebuild the page names the same song again; the app forgot it, so it must hear it again
  const t = nowtrack.create(config);
  assert.equal(t.observe(API, signal()), "spotify:track:fixtureNow1");
  assert.equal(t.observe(API, signal()), "spotify:track:fixtureNow1");
  assert.equal(t.observe(API, body("canvas", { trackUri: "spotify:track:fixtureNow2" })), "spotify:track:fixtureNow2");
});

test("observe_otherOps_ignored", () => {
  const t = nowtrack.create(config);
  assert.equal(t.observe(API, body("areEntitiesInLibrary", { uris: ["spotify:track:fixtureNow1"] })), null);
  assert.equal(t.observe(API, body("getTrack", { uri: "spotify:track:fixtureNow1" })), null);
});

test("observe_nonTrackUri_ignored", () => {
  const t = nowtrack.create(config);
  assert.equal(t.observe(API, body("canvas", { trackUri: "spotify:episode:fixtureE1" })), null);
  assert.equal(t.observe(API, body("canvas", { trackUri: "spotify:ad:fixtureAd" })), null);
  assert.equal(t.observe(API, body("canvas", { trackUri: 7 })), null);
  assert.equal(t.observe(API, body("canvas", {})), null);
});

test("observe_badBody_isNull", () => {
  const t = nowtrack.create(config);
  for (const b of ["", "{", "null", "[]", undefined]) assert.equal(t.observe(API, b), null, String(b));
});

test("observe_getForm_isRead", () => {
  const q = "?operationName=canvas&variables=" + encodeURIComponent(JSON.stringify({ trackUri: "spotify:track:fixtureNow1" })) +
    "&extensions=" + encodeURIComponent(JSON.stringify({ persistedQuery: { version: 1, sha256Hash: "1".repeat(64) } }));
  assert.equal(nowtrack.create(config).observe(API + q, ""), "spotify:track:fixtureNow1");
});

test("observe_extensionsOwnRequest_ignored", () => {
  const t = nowtrack.create(config);
  assert.equal(t.observe(API, signal(), "moz-extension://fixture-id/_generated_background_page.html"), null);
  assert.equal(t.observe(API, signal(), "https://open.spotify.com/"), "spotify:track:fixtureNow1");
});
