import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const failures = require("../../app/src/main/assets/dsf-ext/failures.js");

const at = (ms) => () => ms;

test("describe_spotifyHttpError_namesHostAndService", () => {
  const f = failures.create({ now: at(0) });
  assert.equal(
    f.describe({ url: "https://gue1-spclient.spotify.com/storage-resolve/v2/files/audio/interactive/11/fixture?x=1", statusCode: 503 }),
    "diag: spotify request failed http-503 gue1-spclient.spotify.com/storage-resolve",
  );
});

test("describe_networkError_namesTheError", () => {
  const f = failures.create({ now: at(0) });
  assert.equal(
    f.describe({ url: "https://audio-fa.scdn.co/audio/fixture", error: "NS_ERROR_NET_RESET" }),
    "diag: spotify request failed NS_ERROR_NET_RESET audio-fa.scdn.co/audio",
  );
  assert.equal(
    f.describe({ url: "https://audio-fa.scdn.co/audio/fixture2", error: "weird text, with spaces" }),
    "diag: spotify request failed network-error audio-fa.scdn.co/audio",
  );
});

test("describe_ignoresSuccessAbortsOtherSitesAndOurOwnCalls", () => {
  const f = failures.create({ now: at(0) });
  const url = "https://gue1-spclient.spotify.com/track-playback/v1/devices";
  assert.equal(f.describe({ url: url, statusCode: 200 }), null);
  assert.equal(f.describe({ url: url, error: "NS_BINDING_ABORTED" }), null); // the page cancels its own requests on a skip
  assert.equal(f.describe({ url: url, error: "NS_ERROR_ABORT" }), null); // blocked by us or uBlock
  assert.equal(f.describe({ url: "https://example.com/x", statusCode: 500 }), null);
  assert.equal(f.describe({ url: url, statusCode: 500, originUrl: "moz-extension://fixture/_generated_background_page.html" }), null);
});

test("describe_idLikeFirstSegment_hidden", () => {
  const f = failures.create({ now: at(0) });
  assert.equal(
    f.describe({ url: "https://spclient.wg.spotify.com/" + "a".repeat(32) + "/x", statusCode: 404 }),
    "diag: spotify request failed http-404 spclient.wg.spotify.com/:id",
  );
});

test("describe_sameFailureWithin30s_onceOnly", () => {
  let now = 0;
  const f = failures.create({ now: () => now });
  const d = { url: "https://gue1-spclient.spotify.com/widevine-license/v1/audio/license", statusCode: 429 };
  assert.ok(f.describe(d));
  now = 10_000;
  assert.equal(f.describe(d), null);
  now = 31_000;
  assert.ok(f.describe(d));
});
