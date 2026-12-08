import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";
import { readFileSync } from "node:fs";

const require = createRequire(import.meta.url);
const config = require("../../app/src/main/assets/dsf-ext/config.js");
const { create } = require("../../app/src/main/assets/dsf-ext/hashes.js");
const bundle = readFileSync(new URL("./fixtures/bundle-snippet.js", import.meta.url), "utf8");

const fixtureConfig = Object.assign({}, config, { fallbackHashes: { fetchPlaylist: "f".repeat(64), libraryV3: "a".repeat(64) } });

test("scan_findsDefinitionsInBundle", () => {
  const h = create(fixtureConfig);
  assert.equal(h.scan(bundle), 2);
  assert.equal(h.get("fetchPlaylist"), "1".repeat(64));
  assert.equal(h.get("addToPlaylist"), "2".repeat(64));
});

test("get_fallsBackToConfig", () => {
  assert.equal(create(fixtureConfig).get("libraryV3"), "a".repeat(64));
});

test("get_bundleBeatsFallback", () => {
  const h = create(fixtureConfig);
  h.scan(bundle);
  assert.equal(h.get("fetchPlaylist"), "1".repeat(64));
});

test("get_unknown_isNull", () => {
  assert.equal(create(fixtureConfig).get("nope"), null);
});

test("isQuery_onlyForOpsTheBundleMarksAsQueries", () => {
  const h = create(fixtureConfig);
  h.scan(bundle);
  assert.equal(h.isQuery("fetchPlaylist"), true);
  assert.equal(h.isQuery("addToPlaylist"), false);
  assert.equal(h.isQuery("libraryV3"), false); // fallback only: kind unknown, so not safe to probe
});

test("isBundle_matchesOnlyWebPlayerScripts", () => {
  const h = create(fixtureConfig);
  assert.equal(h.isBundle("https://open.spotifycdn.com/cdn/build/web-player/web-player.5bfda8b0.js"), true);
  assert.equal(h.isBundle("https://open.spotifycdn.com/cdn/build/web-player/xpui-routes-search.abc.js"), true);
  assert.equal(h.isBundle("https://open.spotifycdn.com/cdn/build/web-player/web-player.5bfda8b0.css"), false);
  assert.equal(h.isBundle("https://evil.example/cdn/build/web-player/x.js"), false);
  assert.equal(h.isBundle("not a url"), false);
});
