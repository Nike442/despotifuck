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

// ---- Later scripts (chunks): the search operations live only there (2026-12-09) ----

const snippet = readFileSync(new URL("./fixtures/chunk-map-snippet.js", import.meta.url), "utf8");
const BASE = "https://open.spotifycdn.com/cdn/build/web-player/";
const MAIN = BASE + "web-player.11111111.js";
const def = (op, ch) => '"' + op + '","query","' + ch.repeat(64) + '"';

/** A fake network: url -> text (or an Error to throw); records every fetch. */
function net(files) {
  const fetched = [];
  const fetchText = async (url) => {
    fetched.push(url);
    const v = files[url];
    if (v instanceof Error) throw v;
    if (v === undefined) throw new Error("404 " + url);
    return v;
  };
  return { fetched, fetchText };
}

const chunkConfig = Object.assign({}, config, { fallbackHashes: {}, chunkHints: {} });

test("chunkUrls_readsTheRuntimeChunkMap", () => {
  assert.deepEqual(create(chunkConfig).chunkUrls(snippet), [
    BASE + "fixture-search.aaaa1111.js",
    BASE + "fixture-other.bbbb2222.js",
    BASE + "3.cccc3333.js",
  ]);
});

test("chunkUrls_noMap_isEmpty", () => {
  assert.deepEqual(create(chunkConfig).chunkUrls("var a=1"), []);
});

test("find_knownOp_fetchesNothing", async () => {
  const h = create(chunkConfig);
  h.scan(bundle, MAIN);
  const n = net({});
  assert.equal(await h.find("fetchPlaylist", n.fetchText), "1".repeat(64));
  assert.deepEqual(n.fetched, []);
});

test("find_scansChunksUntilTheOpIsFound", async () => {
  const h = create(chunkConfig);
  h.addChunks([BASE + "c1.js", BASE + "c2.js", BASE + "c3.js"]);
  const n = net({ [BASE + "c1.js"]: "nothing", [BASE + "c2.js"]: def("searchDesktop", "e"), [BASE + "c3.js"]: "nothing" });
  assert.equal(await h.find("searchDesktop", n.fetchText), "e".repeat(64));
  assert.deepEqual(n.fetched, [BASE + "c1.js", BASE + "c2.js"]);
});

test("find_triesHintedChunksFirst", async () => {
  const h = create(Object.assign({}, chunkConfig, { chunkHints: { searchDesktop: "search" } }));
  h.addChunks([BASE + "c1.js", BASE + "xpui-routes-search.ab.js"]);
  const n = net({ [BASE + "c1.js"]: "nothing", [BASE + "xpui-routes-search.ab.js"]: def("searchDesktop", "e") });
  assert.equal(await h.find("searchDesktop", n.fetchText), "e".repeat(64));
  assert.deepEqual(n.fetched, [BASE + "xpui-routes-search.ab.js"]);
});

test("find_prefersChunkOverFallback", async () => {
  const h = create(Object.assign({}, chunkConfig, { fallbackHashes: { searchDesktop: "f".repeat(64) } }));
  h.addChunks([BASE + "c2.js"]);
  const n = net({ [BASE + "c2.js"]: def("searchDesktop", "e") });
  assert.equal(await h.find("searchDesktop", n.fetchText), "e".repeat(64));
});

test("find_notInAnyChunk_fallsBackToConfig", async () => {
  const h = create(Object.assign({}, chunkConfig, { fallbackHashes: { searchDesktop: "f".repeat(64) } }));
  h.addChunks([BASE + "c1.js"]);
  const n = net({ [BASE + "c1.js"]: "nothing" });
  assert.equal(await h.find("searchDesktop", n.fetchText), "f".repeat(64));
  assert.equal(await h.find("searchDesktop", n.fetchText), "f".repeat(64));
  assert.deepEqual(n.fetched, [BASE + "c1.js"]);
});

test("find_notInAnyChunkNoFallback_isNull", async () => {
  const h = create(chunkConfig);
  h.addChunks([BASE + "c1.js"]);
  assert.equal(await h.find("searchDesktop", net({ [BASE + "c1.js"]: "nothing" }).fetchText), null);
});

test("find_failedFetch_isRetriedNextTime", async () => {
  const h = create(chunkConfig);
  h.addChunks([BASE + "c1.js"]);
  const files = { [BASE + "c1.js"]: new Error("offline") };
  const n = net(files);
  assert.equal(await h.find("searchDesktop", n.fetchText), null);
  files[BASE + "c1.js"] = def("searchDesktop", "e");
  assert.equal(await h.find("searchDesktop", n.fetchText), "e".repeat(64));
  assert.deepEqual(n.fetched, [BASE + "c1.js", BASE + "c1.js"]);
});

test("find_twoCallersShareOneScan", async () => {
  const h = create(chunkConfig);
  h.addChunks([BASE + "c1.js", BASE + "c2.js"]);
  const n = net({ [BASE + "c1.js"]: "nothing", [BASE + "c2.js"]: def("searchDesktop", "e") });
  const [a, b] = await Promise.all([h.find("searchDesktop", n.fetchText), h.find("searchDesktop", n.fetchText)]);
  assert.equal(a, "e".repeat(64));
  assert.equal(b, "e".repeat(64));
  assert.deepEqual(n.fetched, [BASE + "c1.js", BASE + "c2.js"]);
});

test("restore_keepsHashesAndSkipsScannedChunks", async () => {
  const first = create(chunkConfig);
  const urls = [BASE + "c1.js", BASE + "c2.js", BASE + "c3.js"];
  first.addChunks(urls);
  await first.find("searchDesktop", net({ [BASE + "c1.js"]: "nothing", [BASE + "c2.js"]: def("searchDesktop", "e") }).fetchText);
  const saved = JSON.parse(JSON.stringify(first.snapshot()));

  const second = create(chunkConfig);
  second.restore(saved);
  second.addChunks(urls);
  const n = net({ [BASE + "c3.js"]: "nothing" });
  assert.equal(await second.find("searchDesktop", n.fetchText), "e".repeat(64));
  assert.equal(await second.find("nowhere", n.fetchText), null);
  assert.deepEqual(n.fetched, [BASE + "c3.js"]); // c1 and c2 came from the snapshot
});

test("restore_ignoresChunksTheNewBundleNoLongerLists", async () => {
  const h = create(chunkConfig);
  h.restore({ chunks: { [BASE + "old.js"]: { searchDesktop: { hash: "e".repeat(64), kind: "query" } } } });
  h.addChunks([BASE + "new.js"]);
  const n = net({ [BASE + "new.js"]: def("searchDesktop", "c") });
  assert.equal(await h.find("searchDesktop", n.fetchText), "c".repeat(64));
  assert.deepEqual(n.fetched, [BASE + "new.js"]);
});

test("scan_chunkDoesNotOverrideMainBundleOp", () => {
  const h = create(chunkConfig);
  h.scan(def("queryArtistOverview", "1"), MAIN);
  h.scan(def("queryArtistOverview", "2"), BASE + "8436.4320cf59.js");
  assert.equal(h.get("queryArtistOverview"), "1".repeat(64));
});

test("scan_newMainBundle_forgetsChunkHashes", async () => {
  const h = create(Object.assign({}, chunkConfig, { fallbackHashes: { searchDesktop: "f".repeat(64) } }));
  h.scan(def("getAlbum", "1"), MAIN);
  h.addChunks([BASE + "c1.js"]);
  await h.find("searchDesktop", net({ [BASE + "c1.js"]: def("searchDesktop", "e") }).fetchText);
  h.scan(def("getAlbum", "2"), BASE + "web-player.22222222.js");
  assert.equal(h.get("getAlbum"), "2".repeat(64));
  assert.equal(h.get("searchDesktop"), "f".repeat(64)); // the old build's chunk hash is gone
});
