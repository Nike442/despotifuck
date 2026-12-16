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

// 2026-12-15: on a cold start the page only registers its player (POST track-playback/v1/devices, the id in the
// body) and a hidden observer (connect-state/v1/devices/hobs_<other id>, can_be_player false). Commands and transfers
// to the observer's id got 404.
const REGISTER = "https://gue1-spclient.spotify.com/track-playback/v1/devices";
const registration = (id) => JSON.stringify({ device: { brand: "spotify", device_id: id, device_type: "computer" }, volume: 65535 });

test("observeBody_takesThePlayersIdFromThePagesRegistration", () => {
  const dev = "d".repeat(40);
  const s = create(config);
  s.observeBody("POST", REGISTER, registration(dev));
  assert.equal(s.deviceId(), dev);
  assert.equal(s.spclient(), "https://gue1-spclient.spotify.com");
});

test("observe_hiddenObserverAddress_isNotThePlayersId", () => {
  const s = create(config);
  s.observe("PUT", "https://gue1-spclient.spotify.com/connect-state/v1/devices/hobs_" + "f".repeat(40), []);
  assert.equal(s.deviceId(), null);
  s.observeBody("POST", REGISTER, registration("d".repeat(40)));
  s.observe("PUT", "https://gue1-spclient.spotify.com/connect-state/v1/devices/hobs_" + "f".repeat(40), []);
  assert.equal(s.deviceId(), "d".repeat(40));
});

test("observeBody_ignoresOtherRequestsAndOddBodies", () => {
  const s = create(config);
  s.observeBody("PUT", REGISTER, registration("d".repeat(40))); // not the registration
  s.observeBody("POST", "https://gue1-spclient.spotify.com/melody/v1/msg/batch", registration("d".repeat(40)));
  s.observeBody("POST", "https://example.com/track-playback/v1/devices", registration("d".repeat(40)));
  s.observeBody("POST", REGISTER, "not json");
  s.observeBody("POST", REGISTER, JSON.stringify({ device: { device_id: "../../x" } }));
  s.observeBody("POST", REGISTER, "");
  assert.equal(s.deviceId(), null);
});

test("deviceAge_countsFromWhenTheIdFirstAppeared", async () => {
  const s = create(config);
  assert.equal(s.deviceAgeMs(), null);
  s.observeBody("POST", REGISTER, registration("d".repeat(40)));
  assert.ok(s.deviceAgeMs() < 20);
  await new Promise((done) => setTimeout(done, 40));
  s.observe("PUT", "https://gue1-spclient.spotify.com/track-playback/v1/devices/" + "d".repeat(40) + "/state", []); // same player
  assert.ok(s.deviceAgeMs() >= 35);
  s.observeBody("POST", REGISTER, registration("e".repeat(40))); // a new page's player
  assert.ok(s.deviceAgeMs() < 20);
});

const SPCLIENT_STATE = "https://gue1-spclient.spotify.com/track-playback/v1/devices/" + "d".repeat(40) + "/state";

test("observe_takesRenewedTokenFromSpclientRequests", () => {
  const s = create(config);
  s.observe("POST", API, headers("old"));
  s.observe("PUT", SPCLIENT_STATE, [{ name: "Authorization", value: "Bearer renewed" }]);
  assert.equal(s.headers().authorization, "Bearer renewed");
  assert.equal(s.headers()["client-token"], "fixture-client"); // merged, not replaced
  assert.equal(s.headers()["app-platform"], "WebPlayer");
});

test("observe_spclientAlone_isNotASession", () => {
  const s = create(config);
  s.observe("PUT", SPCLIENT_STATE, [{ name: "Authorization", value: "Bearer x" }]);
  assert.equal(s.ready(), false); // client-token etc. come from api-partner first
});

test("observe_reportsWhenTheTokenChanges", () => {
  const s = create(config);
  assert.equal(s.observe("POST", API, headers("a")), true);
  assert.equal(s.observe("POST", API, headers("a")), false);
  assert.equal(s.observe("PUT", SPCLIENT_STATE, [{ name: "authorization", value: "Bearer b" }]), true);
  assert.equal(s.observe("GET", "https://i.scdn.co/image/x", headers("c")), false);
});

test("awaitNewToken_resolvesWhenTheTokenChanges", async () => {
  const s = create(config);
  s.observe("POST", API, headers("old"));
  const waiting = s.awaitNewToken("Bearer old", 1000);
  setTimeout(() => s.observe("PUT", SPCLIENT_STATE, [{ name: "authorization", value: "Bearer renewed" }]), 5);
  assert.equal(await waiting, true);
});

test("awaitNewToken_alreadyRenewed_resolvesAtOnce", async () => {
  const s = create(config);
  s.observe("POST", API, headers("renewed"));
  assert.equal(await s.awaitNewToken("Bearer old", 1000), true);
});

test("awaitNewToken_givesUpAfterTimeout", async () => {
  const s = create(config);
  s.observe("POST", API, headers("old"));
  assert.equal(await s.awaitNewToken("Bearer old", 20), false);
});

test("forgetDevice_noDeviceUntilTheNewPageNamesOne", () => {
  // after the player is rebuilt the old page's device is gone: commands must wait for the new page's
  const s = create(config);
  s.observe("PUT", "https://gue1-spclient.spotify.com/track-playback/v1/devices/" + "d".repeat(40) + "/state", []);
  s.forgetDevice();
  assert.equal(s.deviceId(), null);
  s.observe("PUT", "https://gue1-spclient.spotify.com/track-playback/v1/devices/" + "e".repeat(40) + "/state", []);
  assert.equal(s.deviceId(), "e".repeat(40));
});

test("forgetLogin_nothingOfTheOldLoginIsUsedUntilTheNewPageLogsIn", () => {
  // Log out: the old account's copied headers must not answer calls for the next login
  const s = create(config);
  s.observe("POST", API, headers("old"));
  s.observe("PUT", "https://gue1-spclient.spotify.com/track-playback/v1/devices/" + "d".repeat(40) + "/state", []);
  s.forgetLogin();
  assert.equal(s.ready(), false);
  assert.equal(s.headers(), null);
  assert.equal(s.deviceId(), null);
  assert.equal(s.spclient(), null);
  assert.equal(s.tokenAgeMinutes(), null);
  s.observe("POST", API, headers("new"));
  assert.equal(s.ready(), true);
});
