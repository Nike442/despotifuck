import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const config = require("../../app/src/main/assets/dsf-ext/config.js");
const { create } = require("../../app/src/main/assets/dsf-ext/session.js");

const API = "https://api-partner.spotify.com/pathfinder/v2/query";
const headers = (token) => [
  { name: "Authorization", value: "Bearer " + token },
  { name: "client-token", value: "fixture-client" },
  { name: "App-Platform", value: "WebPlayer" },
  { name: "spotify-app-version", value: "1.2.3" },
  { name: "cookie", value: "never-copied" },
];

test("observe_capturesConfiguredHeaders", () => {
  const s = create(config);
  s.observe("POST", API, headers("fixture-token"));
  assert.equal(s.ready(), true);
  assert.deepEqual(s.headers(), {
    authorization: "Bearer fixture-token",
    "client-token": "fixture-client",
    "app-platform": "WebPlayer",
    "spotify-app-version": "1.2.3",
  });
});

test("observe_ignoresOtherHosts", () => {
  const s = create(config);
  s.observe("GET", "https://i.scdn.co/image/x", headers("fixture-token"));
  assert.equal(s.ready(), false);
});

test("headers_beforeAnyToken_isNull", () => {
  assert.equal(create(config).headers(), null);
});

test("observe_keepsLatestToken", () => {
  const s = create(config);
  s.observe("POST", API, headers("old"));
  s.observe("POST", API, headers("new"));
  assert.equal(s.headers().authorization, "Bearer new");
});

test("observe_requestWithoutAuthorization_keepsPreviousSession", () => {
  const s = create(config);
  s.observe("POST", API, headers("fixture-token"));
  s.observe("OPTIONS", API, [{ name: "access-control-request-method", value: "POST" }]);
  assert.equal(s.headers().authorization, "Bearer fixture-token");
});

test("observe_capturesSpclientOriginAndDeviceId", () => {
  const dev = "d".repeat(40);
  const s = create(config);
  s.observe("PUT", "https://gue1-spclient.spotify.com/track-playback/v1/devices/" + dev + "/state", []);
  assert.equal(s.spclient(), "https://gue1-spclient.spotify.com");
  assert.equal(s.deviceId(), dev);

  const t = create(config);
  t.observe("POST", "https://gew4-spclient.spotify.com/connect-state/v1/player/command/from/" + dev + "/to/" + "e".repeat(40), []);
  assert.equal(t.spclient(), "https://gew4-spclient.spotify.com");
  assert.equal(t.deviceId(), dev);
});
