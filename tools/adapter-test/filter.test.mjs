import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";
import { readFileSync } from "node:fs";

const require = createRequire(import.meta.url);
const { create } = require("../../app/src/main/assets/dsf-ext/filter.js");

const f = create(["host:doubleclick.net", "path:spclient.wg.spotify.com|/ads/", "path:spclient.wg.spotify.com|/ad-logic/"]);

test("blocksSubdomainOfBlockedHost", () => assert.equal(f.shouldBlock("https://pubads.g.doubleclick.net/gampad/ads"), true));
test("blocksAdPathOnSpclient", () => assert.equal(f.shouldBlock("https://spclient.wg.spotify.com/ads/v1/ads/hpto"), true));
test("allowsNonAdPathOnSpclient", () => assert.equal(f.shouldBlock("https://spclient.wg.spotify.com/connect-state/v1/devices"), false));
test("allowsCorePage", () => assert.equal(f.shouldBlock("https://open.spotify.com/playlist/abc"), false));
test("allowsLookalikeHost", () => assert.equal(f.shouldBlock("https://notdoubleclick.net/x"), false));
test("garbageUrlNeverBlocks", () => {
  for (const u of ["", "not a url", "data:text/plain,hi", undefined, null]) assert.equal(f.shouldBlock(u), false, String(u));
});
test("ignoresCommentsAndBlankLines", () => {
  const g = create(["# c", "", "host:ads.example"]);
  assert.equal(g.shouldBlock("https://ads.example/"), true);
  assert.equal(g.shouldBlock("https://example.com/"), false);
});
test("shippedRulesNeverBlockCoreSpotifyOrAudio", () => {
  const shipped = create(readFileSync(new URL("../../app/src/main/assets/dsf-ext/rules.txt", import.meta.url), "utf8").split("\n"));
  for (const u of [
    "https://open.spotify.com/",
    "https://open.spotifycdn.com/cdn/build/web-player/web-player.js",
    "https://api-partner.spotify.com/pathfinder/v2/query",
    "https://audio-ak-spotify-com.akamaized.net/audio/abc",
    "https://audio4-fa.scdn.co/audio/abc",
    "https://i.scdn.co/image/abc",
    "https://gue1-spclient.spotify.com/connect-state/v1/devices/hobs_x",
    "https://accounts.spotify.com/en/login",
  ]) assert.equal(shipped.shouldBlock(u), false, u);
});

test("shippedRulesBlockSpotifyAdAudioAndAdTrackers", () => {
  const shipped = create(readFileSync(new URL("../../app/src/main/assets/dsf-ext/rules.txt", import.meta.url), "utf8").split("\n"));
  for (const u of [
    "https://aax-events-cell02-cf.us-east.3px.axp.amazon-adsystem.com/e/x",
    "https://s.amazon-adsystem.com/adapt",
    "https://tag.researchnow.com/t/beacon",
  ]) assert.equal(shipped.shouldBlock(u), true, u);
});

test("adAudioIsNotBlockedBecauseThePlayerStallsOnIt", () => {
  // v0.1.5: blocking the ad MP3 made the desktop player hang ("Spotify can't play this right now").
  // Ads are muted + skipped by the app instead.
  const shipped = create(readFileSync(new URL("../../app/src/main/assets/dsf-ext/rules.txt", import.meta.url), "utf8").split("\n"));
  assert.equal(shipped.shouldBlock("https://adstudio-assets.scdn.co/mp3/a56ea773511e0cda20926349887409977d545bd7.mp3"), false);
});
