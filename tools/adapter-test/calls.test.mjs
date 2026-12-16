import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const config = require("../../app/src/main/assets/dsf-ext/config.js");
const sessions = require("../../app/src/main/assets/dsf-ext/session.js");
const hashes = require("../../app/src/main/assets/dsf-ext/hashes.js");
const normalize = require("../../app/src/main/assets/dsf-ext/normalize.js");
const { create, fill } = require("../../app/src/main/assets/dsf-ext/calls.js");

const API = "https://api-partner.spotify.com/pathfinder/v2/query";
const AUTH = [
  { name: "authorization", value: "Bearer fixture-token" },
  { name: "client-token", value: "fixture-client" },
];

function response(status, body) {
  return { ok: status >= 200 && status < 300, status: status, json: async () => body, text: async () => JSON.stringify(body) };
}

const TEST_CONFIG = Object.assign({}, config, { tokenWaitMs: 30, transferWaitMs: 10, deviceSettleMs: 0 });

function setup(answer, { loggedIn = true, bundle = '"profileAttributes","query","' + "9".repeat(64) + '"' } = {}) {
  const session = sessions.create(TEST_CONFIG);
  if (loggedIn) session.observe("POST", API, AUTH);
  const h = hashes.create(Object.assign({}, config, { fallbackHashes: {} }));
  h.scan(bundle);
  const seen = [];
  const fetch = async (url, init) => {
    seen.push({ url: url, init: init, body: init && init.body ? JSON.parse(init.body) : null });
    return answer(url, init, seen.length);
  };
  const logs = [];
  const calls = create({
    config: TEST_CONFIG, session: session, hashes: h, normalize: normalize, fetch: fetch,
    log: function (line) { logs.push(line); },
  });
  return { calls: calls, seen: seen, session: session, logs: logs };
}

const LIBRARY_BUNDLE = ["libraryV3", "fetchPlaylist", "fetchLibraryTracks"]
  .map((op, i) => '"' + op + '","query","' + String(i + 3).repeat(64) + '"').join(";");

const call = (fn, args) => ({ cmd: "call", id: 7, fn: fn, args: args || {} });

test("fill_replacesPlaceholdersDeep", () => {
  assert.deepEqual(fill({ a: "$offset", b: { c: "$uri" }, d: 1 }, { offset: 5, uri: "x" }), { a: 5, b: { c: "x" }, d: 1 });
});

test("fill_dropsKeysForMissingArgs", () => {
  assert.deepEqual(fill({ a: "$track", b: { c: "$uid" }, d: "keep" }, {}), { d: "keep" });
});

test("fill_keepsLiterallyEmptyObjectsAndArrays", () => {
  assert.deepEqual(fill({ m: {}, l: ["$x", "y"], n: null }, { x: 1 }), { m: {}, l: [1, "y"], n: null });
});

test("run_unknownFn_reportsUnknownFn", async () => {
  const { calls } = setup(() => response(200, {}));
  assert.deepEqual(await calls.run(call("explode")), { v: 1, type: "result", id: 7, ok: false, error: "unknown-fn" });
});

test("run_beforeTokenSeen_reportsNoSession", async () => {
  const { calls, seen } = setup(() => response(200, {}), { loggedIn: false });
  assert.equal((await calls.run(call("me"))).error, "no-session");
  assert.equal(seen.length, 0);
});

test("run_postsPersistedQueryWithCapturedHeaders", async () => {
  const { calls, seen } = setup(() => response(200, { data: {} }));
  await calls.run(call("me"));
  assert.equal(seen[0].url, config.pathfinderUrl);
  assert.equal(seen[0].init.method, "POST");
  assert.equal(seen[0].init.headers.authorization, "Bearer fixture-token");
  assert.equal(seen[0].init.headers["client-token"], "fixture-client");
  assert.equal(seen[0].body.operationName, config.ops.me.op);
  assert.deepEqual(seen[0].body.extensions, { persistedQuery: { version: 1, sha256Hash: "9".repeat(64) } });
});

test("run_missingHash_reportsNoHash", async () => {
  const { calls } = setup(() => response(200, {}), { bundle: "" });
  assert.equal((await calls.run(call("me"))).error, "no-hash:" + config.ops.me.op);
});

test("run_http401_reportsHttp401", async () => {
  const { calls, seen } = setup(() => response(401, {}));
  assert.equal((await calls.run(call("me"))).error, "http-401");
  assert.equal(seen.length, 1); // no new token appeared, so no second try
});

test("run_http401_waitsForTheRenewedTokenAndRetries", async () => {
  let s;
  const setupResult = setup((url, init, n) => {
    if (n === 1) {
      setTimeout(() => s.observe("POST", API, [{ name: "authorization", value: "Bearer renewed" }]), 5);
      return response(401, {});
    }
    return response(200, require("./fixtures/profileAttributes.json"));
  });
  s = setupResult.session;
  const answer = await setupResult.calls.run(call("me"));
  assert.equal(answer.ok, true);
  assert.equal(setupResult.seen.length, 2);
  assert.equal(setupResult.seen[1].init.headers.authorization, "Bearer renewed");
  assert.equal(setupResult.seen[1].init.headers["client-token"], "fixture-client");
});

test("run_http401_logsTokenAgeWithoutTheToken", async () => {
  const { calls, logs } = setup(() => response(401, {}));
  await calls.run(call("me"));
  assert.ok(logs.some((l) => /^diag: profileAttributes got http-401 \(token \d+ min old\)/.test(l)), logs.join("\n"));
  assert.ok(logs.every((l) => l.indexOf("fixture-token") === -1));
});

test("run_graphqlErrorsWithoutData_reportsApiError", async () => {
  const { calls } = setup(() => response(200, { errors: [{ message: "PersistedQueryNotFound" }] }));
  assert.equal((await calls.run(call("me"))).error, "api-error");
});

test("run_apiError_logsTheErrorNameOnlyWhenItIsAPlainName", async () => {
  const named = setup(() => response(200, { errors: [{ message: "PersistedQueryNotFound" }] }));
  await named.calls.run(call("me"));
  assert.ok(named.logs.includes("diag: profileAttributes api-error PersistedQueryNotFound"), named.logs.join("\n"));

  const sentence = setup(() => response(200, { errors: [{ message: "Playlist Fixture Name not found" }] }));
  await sentence.calls.run(call("me"));
  assert.ok(sentence.logs.includes("diag: profileAttributes api-error ?"), sentence.logs.join("\n"));
});

test("run_unknownItemTypes_areLoggedByName", async () => {
  const raw = structuredClone(require("./fixtures/fetchPlaylist.json"));
  raw.data.playlistV2.content.items[1].itemV2.__typename = "PodcastClipResponseWrapper";
  raw.data.playlistV2.content.items[1].itemV2.data.__typename = "Clip";
  const { calls, logs } = setup(() => response(200, raw), { bundle: LIBRARY_BUNDLE });
  const answer = await calls.run(call("playlist.tracks", { uri: "spotify:playlist:fixtureA", offset: 0, limit: 100 }));
  assert.equal(answer.ok, true);
  assert.ok(logs.includes("diag: playlist.tracks skipped unknown PodcastClipResponseWrapper/Clip x1"), logs.join("\n"));
});

test("run_networkFailure_reportsNetwork", async () => {
  const { calls } = setup(() => {
    throw new TypeError("NetworkError when attempting to fetch resource.");
  });
  assert.equal((await calls.run(call("me"))).error, "network");
});

test("run_unexpectedShape_reportsBadResponse", async () => {
  const { calls } = setup(() => response(200, { data: {} }));
  assert.equal((await calls.run(call("me"))).error, "bad-response");
});

test("run_me_returnsNormalizedUser", async () => {
  const fixture = require("./fixtures/profileAttributes.json");
  const { calls } = setup(() => response(200, fixture));
  assert.deepEqual(await calls.run(call("me")), {
    v: 1, type: "result", id: 7, ok: true, data: { v: 1, userId: "fixtureuser", name: "Fixture Name", imageUrl: null },
  });
});


test("run_playlists_sendsPagingAndReturnsNormalized", async () => {
  const { calls, seen } = setup(() => response(200, require("./fixtures/libraryV3.json")), { bundle: LIBRARY_BUNDLE });
  const answer = await calls.run(call("library.playlists", { offset: 50, limit: 50 }));
  assert.equal(seen[0].body.operationName, "libraryV3");
  assert.equal(seen[0].body.variables.offset, 50);
  assert.equal(seen[0].body.variables.limit, 50);
  assert.deepEqual(seen[0].body.variables.filters, ["Playlists"]);
  assert.equal(answer.ok, true);
  assert.equal(answer.data.items.length, 2);
});

test("run_playlistTracks_sendsUri", async () => {
  const { calls, seen } = setup(() => response(200, require("./fixtures/fetchPlaylist.json")), { bundle: LIBRARY_BUNDLE });
  const answer = await calls.run(call("playlist.tracks", { uri: "spotify:playlist:fixtureA", offset: 0, limit: 100 }));
  assert.equal(seen[0].body.operationName, "fetchPlaylist");
  assert.equal(seen[0].body.variables.uri, "spotify:playlist:fixtureA");
  assert.equal(seen[0].body.variables.limit, 100);
  assert.equal(answer.data.contextUri, "spotify:playlist:fixtureA");
});

test("run_likedTracks_usesLikedSongsContextWithoutAskingWhoIAm", async () => {
  const { calls, seen } = setup(() => response(200, require("./fixtures/fetchLibraryTracks.json")), { bundle: LIBRARY_BUNDLE });
  const answer = await calls.run(call("liked.tracks", { offset: 0, limit: 100 }));
  assert.deepEqual(seen.map((s) => s.body.operationName), ["fetchLibraryTracks"]);
  assert.equal(answer.data.contextUri, config.likedSongsUri);
  assert.equal(config.likedSongsUri, "spotify:playlist:37i9dQZF1F5p3rmiWPIYgZ");
});

const DEVICE = "d".repeat(40);
const SPCLIENT = "https://gue1-spclient.spotify.com";
const PLAY_URL = SPCLIENT + "/connect-state/v1/player/command/from/" + DEVICE + "/to/" + DEVICE;

function playSetup(status = 200, { deviceSeen = true } = {}) {
  const s = setup(() => response(status, { ack_id: "fixture" }));
  if (deviceSeen) s.session.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  return s;
}

function withoutCommandId(body) {
  const copy = structuredClone(body);
  assert.match(copy.command.logging_params.command_id, /^[0-9a-f]{32}$/);
  delete copy.command.logging_params.command_id;
  return copy;
}

test("play_postsCommandToOwnDevice", async () => {
  const { calls, seen } = playSetup();
  const args = { context: "spotify:playlist:fixtureA", track: "spotify:track:fixtureT1", uid: "fixtureU1", index: 2 };
  const answer = await calls.run(call("player.play", args));
  assert.deepEqual(answer, { v: 1, type: "result", id: 7, ok: true, data: { v: 1 } });
  assert.equal(seen.length, 1);
  assert.equal(seen[0].url, PLAY_URL);
  assert.equal(seen[0].init.method, "POST");
  assert.equal(seen[0].init.headers.authorization, "Bearer fixture-token");
  const expected = fill(require("./fixtures/play-command.json"), Object.assign({ contextUrl: "context://spotify:playlist:fixtureA", commandId: "x" }, args));
  delete expected.command.logging_params.command_id;
  assert.deepEqual(withoutCommandId(seen[0].body), expected);
});

test("play_withoutTrack_sendsEmptySkipTo", async () => {
  const { calls, seen } = playSetup();
  await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }));
  assert.deepEqual(seen[0].body.command.options.skip_to, {});
  assert.equal(seen[0].body.command.context.uri, "spotify:playlist:fixtureA");
});

test("play_shuffle_setsShuffleOptionFirst", async () => {
  for (const shuffle of [true, false]) {
    const { calls, seen } = playSetup();
    await calls.run(call("player.play", { context: "spotify:playlist:fixtureA", shuffle: shuffle }));
    assert.deepEqual(seen.map((x) => x.body.command.endpoint), ["set_options", "play"]);
    assert.equal(seen[0].url, PLAY_URL);
    const expected = fill(require("./fixtures/shuffle-command.json"), { shuffle: shuffle, commandId: "x" });
    delete expected.command.logging_params.command_id;
    assert.deepEqual(withoutCommandId(seen[0].body), expected);
  }
});

// phone test 2026-12-16: the first play after Spotify had seen no player of ours for a while started shuffled (song 9)
// although "shuffle off" was sent first: the play itself says it too, so it can't be lost
test("play_shuffle_isAlsoPartOfThePlay", async () => {
  for (const shuffle of [true, false]) {
    const { calls, seen } = playSetup();
    await calls.run(call("player.play", { context: "spotify:playlist:fixtureA", shuffle: shuffle }));
    assert.deepEqual(seen[1].body.command.options.player_options_override, { shuffling_context: shuffle });
  }
});

test("play_withoutShuffle_overridesNothing", async () => {
  const { calls, seen } = playSetup();
  await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }));
  assert.deepEqual(seen[0].body.command.options.player_options_override, {});
});

test("play_beforeDeviceSeen_reportsNoDevice", async () => {
  const { calls, seen } = playSetup(200, { deviceSeen: false });
  assert.equal((await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }))).error, "no-device");
  assert.equal(seen.length, 0);
});

test("play_httpError_reportsStatus", async () => {
  const { calls } = playSetup(403);
  assert.equal((await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }))).error, "http-403");
});

const TRANSFER_URL = SPCLIENT + "/connect-state/v1/connect/transfer/from/" + DEVICE + "/to/" + DEVICE;

/** Answers player commands with [commands] in turn (the last one repeats) and transfers with 200. */
function refusedSetup(commands) {
  let n = 0;
  const s = setup((url) => {
    if (url.indexOf("/connect/transfer/") !== -1) return response(200, { ack_id: "fixture" });
    const status = commands[Math.min(n, commands.length - 1)];
    n += 1;
    return response(status, status === 200 ? { ack_id: "fixture" } : {});
  });
  s.session.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  return s;
}

// 2026-12-15: after a fresh login, some cold starts and a lost connection, Spotify refused every command for the
// page's player (404, or 410 "gone") until the page made itself the active player with a transfer, as it does
// before its own first play. Play then worked at once.
test("play_refused404_transfersPlaybackHereThenTriesAgain", async () => {
  const { calls, seen } = refusedSetup([404, 200]);
  const answer = await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }));
  assert.equal(answer.ok, true);
  assert.deepEqual(seen.map((x) => x.url), [PLAY_URL, TRANSFER_URL, PLAY_URL]);
  assert.equal(seen[1].init.method, "POST");
  assert.equal(seen[1].init.headers.authorization, "Bearer fixture-token");
  assert.match(seen[1].body.command_id, /^[0-9a-f]{32}$/);
  assert.deepEqual(seen[1].body, { transfer_options: { restore_paused: "pause" }, command_id: seen[1].body.command_id });
  assert.deepEqual(seen[2].body.command.context, seen[0].body.command.context);
});

test("play_refused410_alsoTransfers", async () => {
  const { calls, seen } = refusedSetup([410, 200]);
  assert.equal((await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }))).ok, true);
  assert.deepEqual(seen.map((x) => x.url), [PLAY_URL, TRANSFER_URL, PLAY_URL]);
});

test("play_stillRefusedRightAfterTheTransfer_waitsAndTriesOnceMore", async () => {
  const { calls, seen } = refusedSetup([404, 404, 200]); // the page reports its player a moment after the transfer
  assert.equal((await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }))).ok, true);
  assert.deepEqual(seen.map((x) => x.url), [PLAY_URL, TRANSFER_URL, PLAY_URL, PLAY_URL]);
});

test("play_refusedEvenAfterTheTransfer_reportsTheStatus", async () => {
  const { calls, seen } = refusedSetup([404]);
  assert.equal((await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }))).error, "http-404");
  assert.deepEqual(seen.map((x) => x.url), [PLAY_URL, TRANSFER_URL, PLAY_URL, PLAY_URL]);
});

test("play_otherHttpErrors_sendNoTransfer", async () => {
  const { calls, seen } = refusedSetup([403]);
  assert.equal((await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }))).error, "http-403");
  assert.deepEqual(seen.map((x) => x.url), [PLAY_URL]);
});

test("seek_refused_alsoTransfers", async () => {
  const { calls, seen } = refusedSetup([404, 200]);
  assert.equal((await calls.run(call("player.seek", { ms: 1000 }))).ok, true);
  assert.deepEqual(seen.map((x) => x.url), [PLAY_URL, TRANSFER_URL, PLAY_URL]);
});

test("play_transfer_isLoggedWithoutIds", async () => {
  const { calls, logs } = refusedSetup([404, 200]);
  await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }));
  const line = logs.find((l) => l.indexOf("transfer") !== -1);
  assert.ok(line, "a log line about the transfer");
  assert.equal(line.indexOf(DEVICE), -1);
  assert.equal(line.indexOf("fixtureA"), -1);
});

// 2026-12-15: a play sent half a second after a fresh page registered its player was accepted, but the page stayed
// stuck at 0:00; a few seconds later the same play worked.
test("command_toAPlayerJustRegistered_waitsUntilItHasSettled", async () => {
  const s = setup(() => response(200, { ack_id: "fixture" }));
  const settle = 80;
  const calls = create({ config: Object.assign({}, TEST_CONFIG, { deviceSettleMs: settle }), session: s.session, hashes: { get: () => null }, normalize: normalize,
    fetch: async (url, init) => { s.seen.push({ url: url, at: Date.now() }); return response(200, { ack_id: "fixture" }); } });
  const registeredAt = Date.now();
  s.session.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  assert.equal((await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }))).ok, true);
  assert.ok(s.seen[0].at - registeredAt >= settle - 5, "sent " + (s.seen[0].at - registeredAt) + " ms after the player appeared");
});

test("command_toASettledPlayer_goesAtOnce", async () => {
  const s = setup(() => response(200, { ack_id: "fixture" }));
  s.session.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  await new Promise((done) => setTimeout(done, 40));
  const calls = create({ config: Object.assign({}, TEST_CONFIG, { deviceSettleMs: 30 }), session: s.session, hashes: { get: () => null }, normalize: normalize,
    fetch: async () => response(200, { ack_id: "fixture" }) });
  const started = Date.now();
  await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }));
  assert.ok(Date.now() - started < 25);
});

test("play_withoutContext_reportsBadArgs", async () => {
  const { calls, seen } = playSetup();
  assert.equal((await calls.run(call("player.play", {}))).error, "bad-args");
  assert.equal(seen.length, 0);
});

test("probe_returnsRawAnswerOfAQuery", async () => {
  const { calls, seen } = setup(() => response(200, { data: { x: 1 } }));
  const r = await calls.probe("profileAttributes", { a: 1 });
  assert.deepEqual(r, { ok: true, body: '{"data":{"x":1}}' });
  assert.deepEqual(seen[0].body.variables, { a: 1 });
});

test("probe_refusesMutationsAndUnknownOps", async () => {
  const bundle = '"addToPlaylist","mutation","' + "2".repeat(64) + '"';
  const { calls, seen } = setup(() => response(200, {}), { bundle: bundle });
  assert.equal((await calls.probe("addToPlaylist", {})).error, "not-a-query");
  assert.equal((await calls.probe("libraryV3", {})).error, "not-a-query");
  assert.equal(seen.length, 0);
});

// ---- Hashes found in later scripts (M2 Task 2) ----

test("run_hashFromFindHash_isUsed", async () => {
  const session = sessions.create(TEST_CONFIG);
  session.observe("POST", API, AUTH);
  const seen = [];
  const calls = create({
    config: TEST_CONFIG, session: session, hashes: hashes.create(Object.assign({}, config, { fallbackHashes: {} })),
    normalize: normalize,
    fetch: async (url, init) => { seen.push(JSON.parse(init.body)); return response(200, { data: { me: { profile: { username: "fixtureuser", name: "Fixture Name" } } } }); },
    findHash: async () => "d".repeat(64),
  });
  assert.equal((await calls.run(call("me"))).ok, true);
  assert.equal(seen[0].extensions.persistedQuery.sha256Hash, "d".repeat(64));
});

test("run_findHashNull_reportsNoHash", async () => {
  const session = sessions.create(TEST_CONFIG);
  session.observe("POST", API, AUTH);
  const h = hashes.create(Object.assign({}, config, { fallbackHashes: {} }));
  h.scan('"profileAttributes","query","' + "9".repeat(64) + '"'); // known here, but findHash has the last word
  const calls = create({
    config: TEST_CONFIG, session: session, hashes: h,
    normalize: normalize, fetch: async () => response(200, {}), findHash: async () => null,
  });
  assert.equal((await calls.run(call("me"))).error, "no-hash:" + config.ops.me.op);
});

// ---- Search, artist and album (M2 Task 3) ----

const M2_BUNDLE = ["searchDesktop", "queryArtistOverview", "getAlbum"]
  .map((op, i) => '"' + op + '","query","' + String(i + 5).repeat(64) + '"').join(";");
const QUERY = 'AC/DC "live" 🎸';

test("run_search_sendsTheQueryAsAVariable", async () => {
  const { calls, seen } = setup(() => response(200, require("./fixtures/searchDesktop.json")), { bundle: M2_BUNDLE });
  const answer = await calls.run(call("search", { query: QUERY, limit: 10 }));
  assert.equal(answer.ok, true, JSON.stringify(answer));
  assert.equal(seen[0].body.operationName, config.ops.search.op);
  assert.equal(seen[0].body.variables.searchTerm, QUERY);
  assert.equal(seen[0].body.variables.limit, 10);
  assert.equal(answer.data.query, QUERY);
  assert.equal(answer.data.tracks.length, 2);
});

test("run_search_logsNoQueryText", async () => {
  const raw = structuredClone(require("./fixtures/searchDesktop.json"));
  raw.data.searchV2.tracksV2.items[1].item.__typename = "FixtureThingResponseWrapper";
  const { calls, logs } = setup(() => response(200, raw), { bundle: M2_BUNDLE });
  await calls.run(call("search", { query: QUERY, limit: 10 }));
  assert.ok(logs.some((l) => l.includes("search skipped unknown FixtureThingResponseWrapper/Track")), logs.join("\n"));
  assert.equal(logs.some((l) => l.includes("AC/DC") || l.includes("live")), false, logs.join("\n"));
});

test("run_artistOverview_sendsUri", async () => {
  const { calls, seen } = setup(() => response(200, require("./fixtures/queryArtistOverview.json")), { bundle: M2_BUNDLE });
  const answer = await calls.run(call("artist.overview", { uri: "spotify:artist:fixtureAr1" }));
  assert.equal(seen[0].body.operationName, config.ops.artist.op);
  assert.equal(seen[0].body.variables.uri, "spotify:artist:fixtureAr1");
  assert.equal(config.artistTracksContextPrefix, "spotify:list:popular-release-segments-main-roles:artist_");
  assert.equal(answer.data.tracksContextUri, config.artistTracksContextPrefix + "fixtureAr1");
});

test("run_albumTracks_sendsUriOffsetLimit", async () => {
  const { calls, seen } = setup(() => response(200, require("./fixtures/getAlbum.json")), { bundle: M2_BUNDLE });
  const answer = await calls.run(call("album.tracks", { uri: "spotify:album:fixtureAl1", offset: 50, limit: 50 }));
  assert.equal(seen[0].body.operationName, config.ops.album.op);
  assert.deepEqual(
    { uri: seen[0].body.variables.uri, offset: seen[0].body.variables.offset, limit: seen[0].body.variables.limit },
    { uri: "spotify:album:fixtureAl1", offset: 50, limit: 50 }
  );
  assert.equal(answer.data.offset, 50);
  assert.equal(answer.data.next, 52);
});

test("playSong_followsTheRecordedCommand", async () => {
  const { calls, seen } = playSetup();
  const track = "spotify:track:fixtureS1";
  const answer = await calls.run(call("player.playSong", { track: track }));
  assert.deepEqual(answer.data, { v: 1 });
  assert.equal(seen.length, 1); // no shuffle command: shuffle is left as it is
  const recorded = require("./fixtures/song-play-command.json").command;
  const sent = seen[0].body.command;
  assert.equal(sent.context.uri, track);
  assert.equal(sent.context.url, "context://" + track);
  assert.deepEqual(sent.options.skip_to, recorded.options.skip_to);
  assert.equal(sent.endpoint, recorded.endpoint);
});

test("playSong_withoutTrack_isBadArgs", async () => {
  const { calls, seen } = playSetup();
  assert.equal((await calls.run(call("player.playSong", {}))).error, "bad-args");
  assert.equal(seen.length, 0);
});

// ---- GET probe for Spotify's plain web addresses (M3 Task 1) ----

test("probeGet_webApi_sendsSessionHeaders", async () => {
  const { calls, seen } = playSetup(200);
  const r = await calls.probeGet("https://api.spotify.com/v1/me/player");
  assert.equal(seen.length, 1);
  assert.equal(seen[0].url, "https://api.spotify.com/v1/me/player");
  assert.equal(seen[0].init.method, "GET");
  assert.equal(seen[0].init.headers.authorization, "Bearer fixture-token");
  assert.equal(seen[0].init.body, undefined);
  assert.equal(r.ok, true);
  assert.equal(typeof r.body, "string");
});

test("probeGet_spclientPrefix_usesTheSessionsOrigin", async () => {
  const { calls, seen } = playSetup(200);
  await calls.probeGet("spclient:/color-lyrics/v2/track/x");
  assert.equal(seen[0].url, SPCLIENT + "/color-lyrics/v2/track/x");
});

test("probeGet_otherHosts_refusedWithoutFetching", async () => {
  const { calls, seen } = playSetup(200);
  for (const url of ["https://example.com/x", "http://api.spotify.com/x", "https://api.spotify.com.evil.example/x", "spclient:x"]) {
    assert.deepEqual(await calls.probeGet(url), { ok: false, error: "not-allowed" }, url);
  }
  assert.equal(seen.length, 0);
});

test("probeGet_http404_reportsStatus", async () => {
  const { calls } = playSetup(404);
  assert.deepEqual(await calls.probeGet("https://api.spotify.com/v1/me/player"), { ok: false, error: "http-404" });
});

test("probeGet_fillsTheDevice", async () => {
  const { calls, seen } = playSetup(200);
  await calls.probeGet("spclient:/connect-state/v1/devices/hobs_$device");
  assert.equal(seen[0].url, SPCLIENT + "/connect-state/v1/devices/hobs_" + DEVICE);
});

// ---- Player controls (M3 Task 3) ----

function commandSetup() {
  return playSetup(200);
}

function filledFixture(name, args) {
  const expected = fill(require("./fixtures/" + name + ".json"), Object.assign({ commandId: "x" }, args));
  delete expected.command.logging_params.command_id;
  return expected;
}

test("run_seek_sendsTheRecordedCommand", async () => {
  const { calls, seen } = commandSetup();
  const answer = await calls.run(call("player.seek", { ms: 61000 }));
  assert.deepEqual(answer.data, { v: 1 });
  assert.equal(seen[0].url, PLAY_URL);
  assert.deepEqual(withoutCommandId(seen[0].body), filledFixture("seek-command", { ms: 61000 }));
});

test("run_seek_negativeOrMissing_isBadArgs", async () => {
  const { calls, seen } = commandSetup();
  for (const args of [{}, { ms: -1 }, { ms: "5" }, { ms: 1.5 }]) {
    assert.equal((await calls.run(call("player.seek", args))).error, "bad-args", JSON.stringify(args));
  }
  assert.equal(seen.length, 0);
});

test("run_shuffle_sendsSetOptions", async () => {
  for (const on of [true, false]) {
    const { calls, seen } = commandSetup();
    await calls.run(call("player.shuffle", { on: on }));
    assert.deepEqual(withoutCommandId(seen[0].body), filledFixture("shuffle-command", { shuffle: on }));
  }
  const { calls, seen } = commandSetup();
  assert.equal((await calls.run(call("player.shuffle", { on: "yes" }))).error, "bad-args");
  assert.equal(seen.length, 0);
});

test("run_repeat_eachModeSendsItsBody", async () => {
  const modes = { off: [false, false], context: [true, false], track: [true, true] };
  for (const [mode, [repeatContext, repeatTrack]] of Object.entries(modes)) {
    const { calls, seen } = commandSetup();
    await calls.run(call("player.repeat", { mode: mode }));
    assert.deepEqual(withoutCommandId(seen[0].body), filledFixture("repeat-command", { repeatContext, repeatTrack }), mode);
  }
});

test("run_repeat_unknownMode_isBadArgs", async () => {
  const { calls, seen } = commandSetup();
  for (const mode of [undefined, "all", "one", ""]) assert.equal((await calls.run(call("player.repeat", { mode: mode }))).error, "bad-args");
  assert.equal(seen.length, 0);
});

test("run_playerState_readsTheCluster", async () => {
  const s = setup(() => response(200, require("./fixtures/cluster.json")));
  s.session.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  const answer = await s.calls.run(call("player.state"));
  assert.equal(s.seen[0].url, SPCLIENT + "/connect-state/v1/cluster");
  assert.equal(s.seen[0].init.method, "GET");
  assert.equal(answer.ok, true);
  assert.equal(answer.data.trackUri, "spotify:track:fixtureNow1");
  assert.deepEqual(answer.data.next, ["spotify:track:fixtureQ1", "spotify:track:fixtureQ2"]);
});

test("run_playerState_logsSkippedKindsByNameOnly", async () => {
  const s = setup(() => response(200, require("./fixtures/cluster.json")));
  s.session.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  await s.calls.run(call("player.state"));
  assert.ok(s.logs.includes("diag: player.state skipped unknown episode x1"), s.logs.join("\n"));
  assert.ok(s.logs.every((l) => l.indexOf("fixture") === -1));
});

test("run_get_401_waitsForNewTokenThenRetries", async () => {
  let s;
  const r = setup((url, init, n) => {
    if (n === 1) {
      setTimeout(() => s.observe("POST", API, [{ name: "authorization", value: "Bearer renewed" }]), 5);
      return response(401, {});
    }
    return response(200, require("./fixtures/cluster.json"));
  });
  s = r.session;
  s.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  const answer = await r.calls.run(call("player.state"));
  assert.equal(answer.ok, true);
  assert.equal(r.seen.length, 2);
  assert.equal(r.seen[1].init.method, "GET");
  assert.equal(r.seen[1].init.headers.authorization, "Bearer renewed");
});

// ---- Song details (M3 Task 4) ----

const DETAILS_BUNDLE = [
  '"decorateContextTracks","query","' + "a".repeat(64) + '"',
  '"areEntitiesInLibrary","query","' + "b".repeat(64) + '"',
  '"canvas","query","' + "c".repeat(64) + '"',
  '"addToLibrary","mutation","' + "e".repeat(64) + '"',
  '"applyCurations","mutation","' + "f".repeat(64) + '"',
].join(";");

function detailsSetup(answer) {
  const s = setup(answer, { bundle: DETAILS_BUNDLE });
  s.session.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  return s;
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

test("run_like_sendsAddWithTheUri", async () => {
  const { calls, seen } = detailsSetup(() => response(200, { data: {} }));
  const answer = await calls.run(call("track.like", { uri: "spotify:track:fixtureNow1", liked: true }));
  assert.deepEqual(answer.data, { v: 1 });
  assert.match(seen[0].body.variables.interactionId, UUID);
  const expected = fill(require("./fixtures/like-request.json"), { uri: "spotify:track:fixtureNow1", interactionId: seen[0].body.variables.interactionId, hash: "e".repeat(64) });
  assert.deepEqual(seen[0].body, expected);
});

test("run_unlike_sendsRemove", async () => {
  const { calls, seen } = detailsSetup(() => response(200, { data: {} }));
  await calls.run(call("track.like", { uri: "spotify:track:fixtureNow1", liked: false }));
  assert.deepEqual(seen[0].body, fill(require("./fixtures/unlike-request.json"), { uri: "spotify:track:fixtureNow1", hash: "f".repeat(64) }));
});

test("run_like_refusesNonTrackUris", async () => {
  const { calls, seen } = detailsSetup(() => response(200, { data: {} }));
  for (const uri of ["spotify:album:x", "spotify:playlist:x", "", undefined, "spotify:track:"]) {
    assert.equal((await calls.run(call("track.like", { uri: uri, liked: true }))).error, "bad-args", String(uri));
  }
  assert.equal(seen.length, 0);
});

test("run_like_needsABoolean", async () => {
  const { calls, seen } = detailsSetup(() => response(200, { data: {} }));
  for (const liked of [undefined, "true", 1]) {
    assert.equal((await calls.run(call("track.like", { uri: "spotify:track:fixtureNow1", liked: liked }))).error, "bad-args");
  }
  assert.equal(seen.length, 0);
});

test("run_tracksInfo_sendsTheUris", async () => {
  const { calls, seen } = detailsSetup(() => response(200, require("./fixtures/decorateContextTracks.json")));
  const answer = await calls.run(call("tracks.info", { uris: ["spotify:track:fixtureNow1", "spotify:track:fixtureQ2"] }));
  assert.deepEqual(seen[0].body.variables, { uris: ["spotify:track:fixtureNow1", "spotify:track:fixtureQ2"] });
  assert.equal(seen[0].body.operationName, "decorateContextTracks");
  assert.equal(answer.data.tracks.length, 2);
});

test("run_tracksInfo_badUris_isBadArgs", async () => {
  const { calls, seen } = detailsSetup(() => response(200, {}));
  const many = Array.from({ length: 51 }, (_, i) => "spotify:track:t" + i);
  for (const uris of [undefined, [], many, ["spotify:album:x"], "spotify:track:x"]) {
    assert.equal((await calls.run(call("tracks.info", { uris: uris }))).error, "bad-args");
  }
  assert.equal(seen.length, 0);
});

test("run_liked_sendsOneUri", async () => {
  const { calls, seen } = detailsSetup(() => response(200, require("./fixtures/areEntitiesInLibrary.json")));
  const answer = await calls.run(call("track.liked", { uri: "spotify:track:fixtureNow1" }));
  assert.deepEqual(seen[0].body.variables, { uris: ["spotify:track:fixtureNow1"] });
  assert.deepEqual(answer.data, { v: 1, liked: true });
});

test("run_canvas_sendsTrackUri", async () => {
  const { calls, seen } = detailsSetup(() => response(200, require("./fixtures/canvas.json")));
  const answer = await calls.run(call("track.canvas", { uri: "spotify:track:fixtureNow1" }));
  assert.deepEqual(seen[0].body.variables, { trackUri: "spotify:track:fixtureNow1" });
  assert.match(answer.data.videoUrl, /^https:\/\/canvaz\.scdn\.co\//);
});

test("run_lyrics_fillsTheId", async () => {
  const { calls, seen } = detailsSetup(() => response(200, require("./fixtures/lyrics-synced.json")));
  const answer = await calls.run(call("track.lyrics", { uri: "spotify:track:fixtureNow1" }));
  assert.equal(seen[0].url, SPCLIENT + "/color-lyrics/v2/track/fixtureNow1?format=json&vocalRemoval=false&market=from_token");
  assert.equal(seen[0].init.method, "GET");
  assert.equal(answer.data.synced, true);
});

test("run_lyrics_404_isEmpty", async () => {
  const { calls } = detailsSetup(() => response(404, {}));
  const answer = await calls.run(call("track.lyrics", { uri: "spotify:track:fixtureNow1" }));
  assert.deepEqual(answer.data, { v: 1, synced: false, lines: [] });
});

test("run_lyrics_capped_logsTheStatusOnly", async () => {
  const capped = structuredClone(require("./fixtures/lyrics-synced.json"));
  capped.lyrics.capStatus = "CAPPED";
  const { calls, logs } = detailsSetup(() => response(200, capped));
  const answer = await calls.run(call("track.lyrics", { uri: "spotify:track:fixtureNow1" }));
  assert.deepEqual(answer.data.lines, []);
  assert.ok(logs.includes("diag: lyrics capStatus=CAPPED"), logs.join("\n"));
  assert.ok(logs.every((l) => l.indexOf("Fixture") === -1 && l.indexOf("fixtureNow1") === -1));
});

test("run_songDetails_badUri_isBadArgs", async () => {
  const { calls, seen } = detailsSetup(() => response(200, {}));
  for (const fn of ["track.liked", "track.canvas", "track.lyrics"]) {
    assert.equal((await calls.run(call(fn, { uri: "spotify:album:x" }))).error, "bad-args", fn);
  }
  assert.equal(seen.length, 0);
});

// ---- Final review fixes ----

test("run_like_errorsInAnOkAnswer_isAFailure", async () => {
  const answers = [
    { data: { addToLibrary: null }, errors: [{ message: "Forbidden" }] },
    { data: { addToLibrary: { __typename: "AddToLibraryError" } } },
  ];
  for (const body of answers) {
    const { calls } = detailsSetup(() => response(200, body));
    assert.equal((await calls.run(call("track.like", { uri: "spotify:track:fixtureNow1", liked: true }))).error, "api-error", JSON.stringify(body));
  }
});

test("run_like_logsTheAnswersShapeOnly", async () => {
  const { calls, logs } = detailsSetup(() => response(200, { data: { addToLibrary: { __typename: "AddToLibraryResponse", item: "fixtureSecret" } } }));
  await calls.run(call("track.like", { uri: "spotify:track:fixtureNow1", liked: true }));
  assert.ok(logs.includes("diag: track.like answer data=addToLibrary:AddToLibraryResponse errors=0"), logs.join("\n"));
  assert.ok(logs.every((l) => l.indexOf("fixture") === -1));
});

test("run_playerState_afterARebuild_needsNoDevice", async () => {
  // the page was rebuilt: Spotify's player state is still readable; commands wait for the new page's device
  const s = setup(() => response(200, require("./fixtures/cluster.json")));
  s.session.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  s.session.forgetDevice();
  const answer = await s.calls.run(call("player.state"));
  assert.equal(answer.ok, true, JSON.stringify(answer));
  assert.equal(s.seen[0].url, SPCLIENT + "/connect-state/v1/cluster");
  assert.equal((await s.calls.run(call("player.seek", { ms: 1000 }))).error, "no-device");
});

// ---- POST probe for Spotify's read-only POST addresses (M3b Task 1) ----

test("probePost_allowedAddress_postsWithTheSession", async () => {
  const { calls, seen } = playSetup(200);
  const r = await calls.probePost("spclient:/playlistextender/extendp/", { playlistURI: "spotify:playlist:fixtureEd1", numResults: 10 });
  assert.equal(seen.length, 1);
  assert.equal(seen[0].url, SPCLIENT + "/playlistextender/extendp/");
  assert.equal(seen[0].init.method, "POST");
  assert.equal(seen[0].init.headers.authorization, "Bearer fixture-token");
  assert.deepEqual(seen[0].body, { playlistURI: "spotify:playlist:fixtureEd1", numResults: 10 });
  assert.equal(r.ok, true);
  assert.equal(typeof r.body, "string");
});

test("probePost_otherAddresses_refusedWithoutFetching", async () => {
  const { calls, seen } = playSetup(200);
  for (const address of ["spclient:/connect-state/v1/cluster", "https://api.spotify.com/v1/me", "spclient:/playlistextender/extendp/x"]) {
    assert.deepEqual(await calls.probePost(address, {}), { ok: false, error: "not-allowed" }, address);
  }
  assert.equal(seen.length, 0);
});

// ---- M3b: playlist reads ----

const PLAYLIST_BUNDLE = [
  '"editablePlaylists","query","' + "1".repeat(64) + '"',
  '"playlistPermissions","query","' + "2".repeat(64) + '"',
  '"applyCurations","mutation","' + "f".repeat(64) + '"',
  '"addToPlaylist","mutation","' + "4".repeat(64) + '"',
].join(";");

function playlistSetup(answer) {
  const s = setup(answer, { bundle: PLAYLIST_BUNDLE });
  s.session.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  return s;
}

test("run_editable_sendsTheSongAndPage", async () => {
  const { calls, seen } = playlistSetup(() => response(200, require("./fixtures/editablePlaylists.json")));
  const answer = await calls.run(call("playlists.editable", { uri: "spotify:track:fixtureNow1", offset: 0, limit: 50 }));
  assert.equal(answer.ok, true, JSON.stringify(answer));
  assert.equal(seen[0].body.operationName, "editablePlaylists");
  assert.deepEqual(seen[0].body.variables, { offset: 0, limit: 50, textFilter: "", uris: ["spotify:track:fixtureNow1"] });
  assert.equal(answer.data.items.length, 3);
});

test("run_editable_folder_sendsTheFolder", async () => {
  const { calls, seen } = playlistSetup(() => response(200, require("./fixtures/editablePlaylists-folder.json")));
  const folder = "spotify:user:fixtureowner:folder:fixtureF1";
  await calls.run(call("playlists.editable", { uri: "spotify:track:fixtureNow1", offset: 0, limit: 50, folder: folder }));
  assert.equal(seen[0].body.variables.folderUri, folder);
});

test("run_editable_badArgs", async () => {
  const { calls, seen } = playlistSetup(() => response(200, require("./fixtures/editablePlaylists.json")));
  for (const args of [
    { offset: 0, limit: 50 }, // Spotify refuses the list without a song
    { uri: "spotify:album:x", offset: 0, limit: 50 },
    { uri: "spotify:track:fixtureNow1", offset: 0, limit: 50, folder: "x" },
  ]) {
    assert.equal((await calls.run(call("playlists.editable", args))).error, "bad-args", JSON.stringify(args));
  }
  assert.equal(seen.length, 0);
});

test("run_canEdit_asksThePlaylistsPermissions", async () => {
  const { calls, seen } = playlistSetup(() => response(200, require("./fixtures/playlistPermissions.json")));
  const answer = await calls.run(call("playlist.canEdit", { playlist: "spotify:playlist:fixtureEd1" }));
  assert.equal(seen[0].body.operationName, "playlistPermissions");
  assert.deepEqual(seen[0].body.variables, { uri: "spotify:playlist:fixtureEd1" });
  assert.deepEqual(answer.data, { v: 1, canEdit: true });
});

test("run_canEdit_refusesOtherUris", async () => {
  const { calls, seen } = playlistSetup(() => response(200, require("./fixtures/playlistPermissions.json")));
  for (const playlist of ["spotify:album:x", config.likedSongsUri, "spotify:playlist:a/b", undefined]) {
    assert.equal((await calls.run(call("playlist.canEdit", { playlist: playlist }))).error, "bad-args", String(playlist));
  }
  assert.equal(seen.length, 0);
});

test("run_suggestions_sendsPlaylistAndSkips", async () => {
  const { calls, seen } = playlistSetup(() => response(200, require("./fixtures/extendp.json")));
  const answer = await calls.run(call("playlist.suggestions", { playlist: "spotify:playlist:fixtureEd1", skip: ["fixtureS1"] }));
  assert.equal(seen[0].url, SPCLIENT + "/playlistextender/extendp/");
  assert.equal(seen[0].init.method, "POST");
  assert.deepEqual(seen[0].body, fill(require("./fixtures/extendp-request.json"), { playlist: "spotify:playlist:fixtureEd1", skip: ["fixtureS1"] }));
  assert.deepEqual(seen[0].body.trackSkipIDs, ["fixtureS1"]);
  assert.equal(seen[0].body.numResults, 10);
  assert.equal(answer.data.tracks.length, 2);
});

test("run_suggestions_refusesLikedSongsAndBadSkips", async () => {
  const { calls, seen } = playlistSetup(() => response(200, require("./fixtures/extendp.json")));
  const many = Array.from({ length: 201 }, (_, i) => "id" + i);
  for (const args of [
    { playlist: config.likedSongsUri, skip: [] },
    { playlist: "spotify:album:x", skip: [] },
    { playlist: "spotify:playlist:fixtureEd1", skip: ["a/b"] },
    { playlist: "spotify:playlist:fixtureEd1", skip: many },
    { playlist: "spotify:playlist:fixtureEd1", skip: "fixtureS1" },
  ]) {
    assert.equal((await calls.run(call("playlist.suggestions", args))).error, "bad-args", JSON.stringify(args).slice(0, 80));
  }
  assert.equal(seen.length, 0);
});

// ---- M3b: playlist changes ----

const ED1 = "spotify:playlist:fixtureEd1";
const NOW1 = "spotify:track:fixtureNow1";

test("run_curate_add_sendsTheRecordedBody", async () => {
  const { calls, seen } = playlistSetup(() => response(200, { data: { applyCurations: [{ __typename: "ApplyCurationsOk" }] } }));
  const answer = await calls.run(call("playlist.curate", { playlist: ED1, uri: NOW1, add: true }));
  assert.deepEqual(answer.data, { v: 1 });
  assert.deepEqual(seen[0].body, fill(require("./fixtures/curate-request.json"), { playlist: ED1, uri: NOW1, hash: "f".repeat(64) }));
});

test("run_curate_remove_sendsTheRecordedBody", async () => {
  const { calls, seen } = playlistSetup(() => response(200, { data: { applyCurations: [{ __typename: "ApplyCurationsOk" }] } }));
  await calls.run(call("playlist.curate", { playlist: ED1, uri: NOW1, add: false }));
  assert.deepEqual(seen[0].body, fill(require("./fixtures/uncurate-request.json"), { playlist: ED1, uri: NOW1, hash: "f".repeat(64) }));
});

test("run_add_atTheEnd", async () => {
  const { calls, seen } = playlistSetup(() => response(200, { data: {} }));
  const answer = await calls.run(call("playlist.add", { playlist: ED1, uri: NOW1 }));
  assert.deepEqual(answer.data, { v: 1 });
  assert.match(seen[0].body.variables.interactionId, UUID);
  assert.deepEqual(seen[0].body, fill(require("./fixtures/add-request.json"),
    { playlist: ED1, uri: NOW1, interactionId: seen[0].body.variables.interactionId, hash: "4".repeat(64) }));
});

test("run_add_beforeARow", async () => {
  const { calls, seen } = playlistSetup(() => response(200, { data: {} }));
  await calls.run(call("playlist.add", { playlist: ED1, uri: NOW1, beforeUid: "fixtureUid2" }));
  assert.deepEqual(seen[0].body.variables.newPosition, { moveType: "BEFORE_UID", fromUid: "fixtureUid2" });
  assert.deepEqual(seen[0].body.variables.playlistItemUris, [NOW1]);
});

test("run_playlistChanges_refuseOtherUris", async () => {
  const { calls, seen } = playlistSetup(() => response(200, { data: {} }));
  const bad = [
    ["playlist.curate", { playlist: "spotify:album:x", uri: NOW1, add: true }],
    ["playlist.curate", { playlist: config.likedSongsUri, uri: NOW1, add: false }],
    ["playlist.curate", { playlist: "spotify:playlist:a/b", uri: NOW1, add: true }],
    ["playlist.curate", { playlist: ED1, uri: "spotify:episode:x", add: true }],
    ["playlist.curate", { playlist: ED1, uri: NOW1, add: "yes" }],
    ["playlist.add", { playlist: "spotify:collection:tracks", uri: NOW1 }],
    ["playlist.add", { playlist: ED1, uri: "spotify:album:x" }],
    ["playlist.add", { playlist: ED1, uri: NOW1, beforeUid: "a b" }],
  ];
  for (const [fn, args] of bad) assert.equal((await calls.run(call(fn, args))).error, "bad-args", fn + " " + JSON.stringify(args));
  assert.equal(seen.length, 0);
});

test("run_playlistChange_refusalInsideOk_isApiError", async () => {
  for (const body of [
    { data: { applyCurations: [{ __typename: "GenericError", message: "x" }] } },
    { data: { applyCurations: null }, errors: [{ message: "Forbidden" }] },
  ]) {
    const { calls, logs } = playlistSetup(() => response(200, body));
    assert.equal((await calls.run(call("playlist.curate", { playlist: ED1, uri: NOW1, add: true }))).error, "api-error", JSON.stringify(body));
    assert.ok(logs.some((l) => l.indexOf("diag: playlist.curate answer") === 0), logs.join("\n"));
  }
});

// ---- M4: Spotify's Home tiles ----

test("run_homeTiles_asksTheRecordedOp", async () => {
  const bundle = '"home","query","' + "3".repeat(64) + '"';
  const { calls, seen } = setup(() => response(200, require("./fixtures/home-tiles.json")), { bundle: bundle });
  const answer = await calls.run(call("home.tiles"));
  assert.equal(seen[0].body.operationName, "home");
  const v = seen[0].body.variables;
  assert.equal(v.homeEndUserIntegration, "INTEGRATION_WEB_PLAYER");
  assert.equal(v.sectionItemsLimit, 10);
  assert.equal(v.facet, "");
  assert.equal(v.sp_t, "");
  assert.equal(v.includeHomeChapterVideoCards, false);
  assert.equal(v.includeEpisodeContentRatingsV2, true);
  assert.equal(typeof v.timeZone, "string");
  assert.ok(v.timeZone.length > 0);
  assert.equal(answer.data.tiles.length, 6);
});

test("run_searchTracks_asksTheRecordedOp", async () => {
  const bundle = '"searchTracks","query","' + "4".repeat(64) + '"';
  const { calls, seen, logs } = setup(() => response(200, require("./fixtures/search-tracks.json")), { bundle: bundle });
  const answer = await calls.run(call("search.tracks", { query: "fixture words", offset: 100, limit: 100 }));
  assert.equal(seen[0].body.operationName, "searchTracks");
  const v = seen[0].body.variables;
  assert.equal(v.searchTerm, "fixture words");
  assert.equal(v.offset, 100);
  assert.equal(v.limit, 100);
  assert.equal(v.numberOfTopResults, 20);
  assert.equal(v.includePreReleases, false);
  assert.equal(v.includeAlbumPreReleases, false);
  assert.equal(v.includeAudiobooks, true);
  assert.equal(answer.data.items.length, 3);
  assert.equal(answer.data.offset, 100);
  assert.ok(logs.every((l) => l.indexOf("fixture words") === -1), logs.join("\n"));
});

test("run_searchTracks_withoutWords_isRefused", async () => {
  const { calls } = setup(() => response(200, require("./fixtures/search-tracks.json")));
  const answer = await calls.run(call("search.tracks", { query: "", offset: 0, limit: 100 }));
  assert.equal(answer.ok, false);
  assert.equal(answer.error, "bad-args");
});

// review 2026-12-15: "restore_paused":"pause" before a seek, shuffle or repeat would pause the music
test("seek_refused_transferKeepsThePlayingState", async () => {
  const { calls, seen } = refusedSetup([410, 200]);
  await calls.run(call("player.seek", { ms: 1000 }));
  assert.equal(seen.find((r) => r.url === TRANSFER_URL).body.transfer_options.restore_paused, "restore");
});

test("play_refused_transferPausesFirst", async () => {
  const { calls, seen } = refusedSetup([404, 200]);
  await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }));
  assert.equal(seen.find((r) => r.url === TRANSFER_URL).body.transfer_options.restore_paused, "pause"); // the play follows
});

test("command_aPlayerAgeFromAClockSetBack_waitsNoLongerThanTheSettleTime", async () => {
  const s = setup(() => response(200, { ack_id: "fixture" }));
  s.session.observe("PUT", SPCLIENT + "/track-playback/v1/devices/" + DEVICE + "/state", []);
  s.session.deviceAgeMs = () => -600000; // the clock moved back 10 minutes
  const calls = create({ config: Object.assign({}, TEST_CONFIG, { deviceSettleMs: 40 }), session: s.session, hashes: { get: () => null }, normalize: normalize,
    fetch: async () => response(200, { ack_id: "fixture" }) });
  const started = Date.now();
  await calls.run(call("player.play", { context: "spotify:playlist:fixtureA" }));
  assert.ok(Date.now() - started < 200, "waited " + (Date.now() - started) + " ms");
});
