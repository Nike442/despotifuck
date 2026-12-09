# DeSpotiFUCK M1: Spotify Bridge and Library Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**For Niko, in plain words:** this is the first part of the real app. When it's done, DeSpotiFUCK opens on its
own Melo-style screens instead of the test screen. It has Home, Search and Library tabs and a mini-player, and it
shows your playlists and Liked Songs with covers. Tap any song and it plays from that point on. To make that
possible, the app first has to learn how Spotify's web player fetches its data. That's Task 1, and it needs about
five minutes of you tapping around the web player once while the app records what Spotify does.

**Goal:** Native Library screens (playlists, playlist pages, Liked Songs) that read from and play through the hidden
web player, inside the new app shell (theme, tabs, mini-player, login gate, Debug screen).

**Architecture:** The built-in Gecko extension (`assets/dsf-ext/`) becomes the bridge. It copies the logged-in page's
auth headers from the page's own requests, reads query hashes from the web player's script bundles, calls Spotify's
internal API (pathfinder GraphQL, connect-state player commands) itself, and turns the answers into a small JSON
format of our own (`"v":1`). Kotlin sends `call` messages over the existing native port, awaits matching `result`
messages and never sees Spotify's raw JSON. The UI is Compose with an immutable back stack.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), GeckoView 161 + its WebExtension (MV2, `webRequest`,
`filterResponseData`, `nativeMessaging`), kotlinx-coroutines (+ `kotlinx-coroutines-test`), Coil 3 (artwork),
`org.json`, JUnit 4, Node 22 `node --test`.

**Spec:** `docs/superpowers/specs/2026-12-02-despotifuck-design.md` (§3 goals 3, 5, 6; §6.2 engine; §6.4 Library,
mini-player; §6.5 name). The spec's superseded parts are listed in `CLAUDE.md`. Also read
`docs/spotify-adapter-notes.md`.

**Scope note:** M1 only. Every later milestone starts with discovery of Spotify endpoints this plan doesn't touch,
so each gets its own plan once M1's bridge exists (see "After M1" at the end).

## Global Constraints

- applicationId `io.github.nike442.despotifuck`; app name exactly `DeSpotiFUCK`; target device Galaxy S23+ only (arm64).
- Never use a Media3 `MediaSession`: the Galaxy Watch can't control one. System controls stay in `engine/SystemMediaSession.kt`.
- **All Spotify knowledge lives in `app/src/main/assets/dsf-ext/`**: hosts, paths, operation names, variables, hashes, header names, command templates and JSON paths (`config.js` for data, `normalize.js` for JSON shapes). Kotlin only parses our `"v":1` format.
- Never block `adstudio-assets.scdn.co` (the player hangs) or the core hosts (`open.spotify.com`, `*.spotifycdn.com`, `api-partner.spotify.com`, `*spclient*.spotify.com`, `*.scdn.co`).
- **No personal data in the DSF log from new code**: no tokens, names, or playlist/track titles. Only operation names, counts, timings and error codes.
- Raw API dumps stay on the phone (app's external files dir) and in `logs/` (git-ignored). Never commit them. Test fixtures are **synthetic**: real JSON structure, fake values (`Fixture …`).
- Builds run only in GitHub Actions (CLAUDE.md "How a change gets onto the phone"). Write and push the failing test first, then the code, as the history does. JS tests also run locally: `node --test "tools/adapter-test/*.test.mjs"` (Git Bash: `"/c/Program Files/nodejs/node.exe" --test …`).
- CLAUDE.md phone rules apply: `adb install -r` only, never clear data, taps only when Niko asks. Ask Niko before anything that changes his Spotify account (M1 changes nothing; play commands only change what plays).
- Pin new versions in `gradle/libs.versions.toml` (latest stable at implementation time).
- Look: background `#0D0A0F`; top gradient `#5A1F33` → `#2E1A47` → background over the first 320dp; cards `#1C1720`; accent `#4F8CFF`; text `#FFFFFF` / secondary `#A9A3B0`; card corners 16dp, pills 28dp; page heading 30sp ExtraBold, section heading 20sp Bold, row title 16sp, row subtitle 13sp. No Spotify green, logo or wordmark.

## Review Focus

1. **Coming back after hours paused** (the page's token expired): Library loads again without restarting the app. Tests `run_http401_reportsHttp401` (Task 2) and `authError_retriedOnceAfterDelay` (Task 4).
2. **Spotify ships a new web player** (hashes change): hashes are re-read from the new bundle, and a missing one shows "Spotify changed something" instead of a blank screen. Tests `get_bundleBeatsFallback`, `run_missingHash_reportsNoHash` (Task 2), `of_spotifyChanged` (Task 6).
3. **Odd playlist items** (podcast episodes, local files, missing covers): episodes are skipped, local files show greyed and can't be tapped, a missing cover shows a placeholder. Tests `playlist_skipsEpisodesKeepsLocalFilesUnplayable`, `normalize_missingImages_giveNullImageUrl` (Task 4).
4. **Big libraries** (hundreds of playlists, playlists with 5,000+ songs): every playlist and every song loads, page by page, without hanging. Tests `playlists_fetchesAllPages`, `playlists_stopsOnEmptyPage` (Task 4), `nextOffsetAdvancesByLimitNotItemCount` (Task 7).
5. **Tapping a song while the player is still starting** (cold start, no device yet): a plain "still loading" message, no crash. Tests `play_beforeDeviceSeen_reportsNoDevice` (Task 5), `call_whenSendFails_returnsNoBridge` (Task 3).

---

### Task 1: Discovery — record the web player's own API traffic

**Files:**
- Create: `app/src/main/assets/dsf-ext/trace.js`, `tools/adapter-test/trace.test.mjs`
- Modify: `app/src/main/assets/dsf-ext/background.js`, `app/src/main/assets/dsf-ext/manifest.json` (add `trace.js` before `background.js`)
- Create: `app/src/main/java/io/github/nike442/despotifuck/engine/DebugCommand.kt`, `engine/DumpWriter.kt`
- Modify: `engine/PageMessage.kt`, `engine/GeckoEngine.kt`, `engine/PlaybackService.kt`, `MainActivity.kt`
- Test: `app/src/test/.../engine/DebugCommandTest.kt`, `DumpWriterTest.kt`, `PageMessageTest.kt`
- Create (outputs): `tools/adapter-test/fixtures/*` (synthetic), a new section in `docs/spotify-adapter-notes.md`

**Interfaces:**
- Produces (JS): `DsfTrace.opFromBody(text): {op, hash} | null` (pathfinder POST body or GET query string); `DsfTrace.describe(method, url): string`. Path segments that look like ids (`/^(hobs_)?[0-9a-f]{32,}$/i` or 22-char base62) become `:id`.
- Produces (port, ext → app): `{"v":1,"type":"dump","name":string,"body":string}`. App → ext: `{"cmd":"trace-api","seconds":int}`.
- Produces (Kotlin): `PageMessage.Dump(name: String, body: String)`; `GeckoEngine.postToExtension(msg: JSONObject): Boolean` (false when no port; `traceRequests` now uses it); `sealed interface DebugCommand { data class TraceApi(val seconds: Int); data object ClearDumps; data object SelfTest }` with `DebugCommand.parse(extra: String?): DebugCommand?`; `DumpWriter.safeName(name: String): String`; `PlaybackService.ACTION_DEBUG = "io.github.nike442.despotifuck.DEBUG"`, extra `EXTRA_DEBUG = "dsf_debug"`.

- [ ] **Step 1: Write the failing JS tests** in `trace.test.mjs`:
  - `opFromBody_pathfinderPost`: `opFromBody('{"operationName":"fetchPlaylist","variables":{},"extensions":{"persistedQuery":{"version":1,"sha256Hash":"' + "a".repeat(64) + '"}}}')` deep-equals `{op:"fetchPlaylist", hash:"a".repeat(64)}`
  - `opFromBody_getQueryString`: `opFromBody("operationName=libraryV3&variables=%7B%7D&extensions=%7B%22persistedQuery%22%3A%7B%22version%22%3A1%2C%22sha256Hash%22%3A%22" + "b".repeat(64) + "%22%7D%7D")` gives `{op:"libraryV3", hash:"b".repeat(64)}`
  - `opFromBody_garbage_returnsNull`: `""`, `"{"`, `"x=1"`, `null` all give `null`
  - `describe_hidesIds`: `describe("POST", "https://gue1-spclient.spotify.com/connect-state/v1/player/command/from/" + "c".repeat(40) + "/to/" + "c".repeat(40))` is `"POST gue1-spclient.spotify.com/connect-state/v1/player/command/from/:id/to/:id"`, and `describe("GET", "https://api-partner.spotify.com/pathfinder/v2/query?x=1")` is `"GET api-partner.spotify.com/pathfinder/v2/query"` (no query string)
- [ ] **Step 2: Run** `node --test "tools/adapter-test/*.test.mjs"`. Expected: `trace.test.mjs` FAILS (module missing); the other files pass.
- [ ] **Step 3: Implement `trace.js`** (same IIFE/export pattern as `filter.js`, global `DsfTrace`). In `background.js`, on `{cmd:"trace-api", seconds}`, for that long: log `trace-api: <describe>` once per distinct line for `api-partner.spotify.com` and `*spclient*.spotify.com` requests; log `trace-api: headers <names>` (names only) for the first api-partner request; for each pathfinder op, dump the first response body (`browser.webRequest.filterResponseData`) as `name = op` and the request body as `name = op + ".request"`; dump every `connect-state/v1/player/command` request body as `command-<n>`. `onBeforeRequest` needs `["blocking","requestBody"]` while tracing.
- [ ] **Step 4: Write the failing Kotlin tests:** `DebugCommandTest`: `"trace-api"` → `TraceApi(180)`, `"clear-dumps"` → `ClearDumps`, `"selftest"` → `SelfTest`, `null`/`""`/`"rm -rf"` → `null`. `DumpWriterTest`: `safeName("fetchPlaylist")` is `"fetchPlaylist"`, `safeName("../a b")` is `"a_b"` (characters outside `[A-Za-z0-9._-]` become `_`, leading dots and underscores stripped), `safeName("")` is `"dump"`, and names are cut to 60 chars. `PageMessageTest.parse_dump`: `{"v":1,"type":"dump","name":"x","body":"{}"}` → `Dump("x","{}")`.
- [ ] **Step 5: Commit and push the tests.** Expected: CI fails with unresolved `DebugCommand`/`DumpWriter`/`Dump`.
- [ ] **Step 6: Implement.** `DumpWriter.write(context, name, body)` writes `getExternalFilesDir("dumps")/<safeName>.json`; `clear(context)` deletes that folder's files. `MainActivity` forwards a `dsf_debug` extra (from `onCreate` and `onNewIntent`) as `startService(Intent(this, PlaybackService::class.java).setAction(ACTION_DEBUG).putExtra(EXTRA_DEBUG, it))`. `PlaybackService.onStartCommand` handles `TraceApi` (clear dumps, then `engine.postToExtension({"cmd":"trace-api","seconds":180})`) and `ClearDumps`. `SelfTest` logs `selftest: not available yet` until Task 3. `onExtensionMessage` writes `Dump` messages with `DumpWriter`.
- [ ] **Step 7: Push, wait for green CI, install** (CLAUDE.md steps 2–4).
- [ ] **Step 8: Record (needs Niko).** Ask Niko to have 5 minutes. Run `adb shell am start -n io.github.nike442.despotifuck/.MainActivity --es dsf_debug trace-api`. Niko opens Debug → Full screen and, in the web player: opens Your Library, opens a playlist and scrolls it, taps a song in the middle, presses the playlist's shuffle-play, opens Liked Songs and taps a song, then searches anything and opens one artist and one album.
- [ ] **Step 9: Collect.** `adb pull /sdcard/Android/data/io.github.nike442.despotifuck/files/dumps logs/api-dumps` (fallback if that's refused: ask Niko, then `adb shell run-as io.github.nike442.despotifuck cat …`) and `adb logcat -d -s DSF > logs/trace-api.txt`. Then `adb shell am start -n io.github.nike442.despotifuck/.MainActivity --es dsf_debug clear-dumps`. Get one bundle from the PC: fetch `https://open.spotify.com/` with a desktop user-agent, find a `open.spotifycdn.com/cdn/build/web-player/…js` URL in it, download that file to `logs/`, and find how operation definitions appear (expected: `"fetchPlaylist","query","<64 hex>"`).
- [ ] **Step 10: Write down what was learned** in a new `docs/spotify-adapter-notes.md` section "Web player API (date)":
  - the header names to copy;
  - the pathfinder URL and method;
  - for each of `profileAttributes` (or whichever op returns the username), `libraryV3`, `fetchPlaylist` and `fetchLibraryTracks`: the operation name and its variables, with `$offset`, `$limit` and `$uri` marking our inputs;
  - the bundle URL pattern and the hash regex;
  - the device-id source (URL of the device registration request);
  - the command URL path with `$device` marked, and the full command body for "play playlist at track", "shuffle-play" and "play Liked Songs at track", with `$context`, `$track`, `$uid` and `$shuffle` marked;
  - the Liked Songs context URI format;
  - ops seen for search, artist and album (for M2).

  **If no `connect-state/v1/player/command` request appeared when Niko tapped a song**, record that: Task 5 then uses its fallback.
- [ ] **Step 11: Write the synthetic fixtures** in `tools/adapter-test/fixtures/`. Each copies the real structure, trims lists to the items below, and replaces every value with these fakes:
  - `profileAttributes.json`: username `fixtureuser`, display name `Fixture Name`
  - `libraryV3.json`: playlist `spotify:playlist:fixtureA` "Fixture Playlist A" by "Fixture Owner" with image `https://i.scdn.co/image/fixtureA`; a folder "Fixture Folder"; playlist `spotify:playlist:fixtureB` "Fixture Playlist B" by "Fixture Owner" with no image; total 3
  - `fetchPlaylist.json`: "Fixture Playlist A" by "Fixture Owner", image `https://i.scdn.co/image/fixtureA`, total 3. Items:
    - track `spotify:track:fixtureT1`, uid `fixtureU1`, "Fixture Song 1" by "Fixture Artist" and "Fixture Feat", album "Fixture Album", image `https://i.scdn.co/image/fixtureC1`, 185000 ms, playable
    - an episode
    - a local file "Fixture Local Song"
  - `fetchLibraryTracks.json`: "Fixture Liked 1" (`spotify:track:fixtureL1`) and "Fixture Liked 2", total 2
  - `bundle-snippet.js`: the real definition shape with `fetchPlaylist`/query/`"1".repeat(64)` and `addToPlaylist`/mutation/`"2".repeat(64)`
  - `play-command.json`: the real command body with `$` placeholders
- [ ] **Step 12: Commit** notes, fixtures and code (`git add docs tools app && git commit -m "diag: record the web player's API traffic; notes and synthetic fixtures"`) and push. Check `git status` shows nothing under `logs/`.

### Task 2: Extension call engine (session, hashes, calls)

**Files:**
- Create: `dsf-ext/config.js` (global `DsfConfig`), `dsf-ext/session.js` (`DsfSession`), `dsf-ext/hashes.js` (`DsfHashes`), `dsf-ext/normalize.js` (`DsfNormalize`, only `me` for now), `dsf-ext/calls.js` (`DsfCalls`)
- Modify: `dsf-ext/background.js`, `dsf-ext/manifest.json` (script order: filter, trace, config, session, hashes, normalize, calls, background)
- Test: `tools/adapter-test/session.test.mjs`, `hashes.test.mjs`, `calls.test.mjs`

**Interfaces:**
- Consumes: Task 1 notes and fixtures (`profileAttributes.json`, `bundle-snippet.js`).
- Produces (JS):
  - `DsfConfig` = `{ pathfinderUrl, copyHeaders: [...], bundle: {host, pathPrefix}, hashPattern, fallbackHashes: {op: hash}, ops: { me: {op, variables}, ... }, deviceIdFrom: [regex...], play: {pathTemplate, body} }`, filled from the notes.
  - `DsfSession.create(config)` → `{ observe(method, url, headers /* [{name,value}] */), ready(), headers() /* object | null */, spclient() /* "https://<host>" | null */, deviceId() }`.
  - `DsfHashes.create(config)` → `{ isBundle(url), scan(jsText) /* count */, get(op) /* hash | null */ }`.
  - `DsfCalls.fill(template, args)`: deep copy where a string `"$name"` becomes `args.name`. A key whose arg is `null`/`undefined` is dropped, and so is an object left empty.
  - `DsfCalls.create({config, session, hashes, normalize, fetch})` → `{ run(msg) }`, where `msg = {cmd:"call", id, fn, args}` resolves to `{v:1, type:"result", id, ok:true, data}` or `{v:1, type:"result", id, ok:false, error}`. Errors: `unknown-fn`, `no-session`, `no-hash:<op>`, `no-device`, `http-<status>`, `api-error`, `bad-response`, `network`.
  - `fn` in this task: `me` → `data = {v:1, userId, name}`.

- [ ] **Step 1: Write the failing JS tests:**
  - session: `observe_capturesConfiguredHeaders` (header names compared case-insensitively; `headers().authorization === "Bearer fixture-token"`), `observe_ignoresOtherHosts` (`https://i.scdn.co/image/x` changes nothing), `headers_beforeAnyToken_isNull`, `observe_keepsLatestToken`, `observe_capturesSpclientOriginAndDeviceId` (from the device-registration URL in the notes: `spclient() === "https://gue1-spclient.spotify.com"`, `deviceId() === "d".repeat(40)`)
  - hashes: `scan_findsDefinitionsInBundle` (`bundle-snippet.js` → `get("fetchPlaylist") === "1".repeat(64)`, `get("addToPlaylist") === "2".repeat(64)`), `get_fallsBackToConfig`, `get_bundleBeatsFallback`, `get_unknown_isNull`, `isBundle_matchesOnlyWebPlayerScripts`
  - calls: `fill_replacesPlaceholdersDeep` (`fill({a:"$offset", b:{c:"$uri"}, d:1}, {offset:5, uri:"x"})` deep-equals `{a:5, b:{c:"x"}, d:1}`), `fill_dropsKeysForMissingArgs` (`fill({a:"$track", b:{c:"$uid"}, d:"keep"}, {})` deep-equals `{d:"keep"}`), `run_unknownFn_reportsUnknownFn`, `run_beforeTokenSeen_reportsNoSession`, `run_postsPersistedQueryWithCapturedHeaders` (fake fetch sees `url === config.pathfinderUrl`, the copied headers, and a body with `operationName` + `extensions.persistedQuery.sha256Hash`), `run_missingHash_reportsNoHash` (`"no-hash:" + config.ops.me.op`), `run_http401_reportsHttp401`, `run_graphqlErrorsWithoutData_reportsApiError`, `run_networkFailure_reportsNetwork`, `run_unexpectedShape_reportsBadResponse` (`{data:{}}`), `run_me_returnsNormalizedUser` (fixture → `{v:1, userId:"fixtureuser", name:"Fixture Name"}`)
- [ ] **Step 2: Run** `node --test "tools/adapter-test/*.test.mjs"`. Expected: the three new files FAIL.
- [ ] **Step 3: Implement** the five modules. `normalize.me(raw)` throws on a missing field, and `run` turns any normalize exception into `bad-response`.
- [ ] **Step 4: Wire `background.js`:** `onBeforeSendHeaders` (`["requestHeaders"]`, api-partner + spclient URLs) → `session.observe`; `onCompleted` for `type:"script"` URLs where `hashes.isBundle(url)` → `fetch(url)` once per URL → `hashes.scan` (log `diag: hashes: <n> from bundle`); port `{cmd:"call"}` → `calls.run(msg).then(send)`.
- [ ] **Step 5: Run** the node tests. Expected: all PASS.
- [ ] **Step 6: Commit and push** (`feat: extension calls Spotify's API with the page's own session`).

### Task 3: Kotlin bridge (calls, results, first end-to-end)

**Files:**
- Create: `app/src/main/java/io/github/nike442/despotifuck/spotify/SpotifyCalls.kt`, `spotify/Models.kt`
- Modify: `engine/PageMessage.kt`, `engine/PlaybackService.kt`, `gradle/libs.versions.toml`, `app/build.gradle.kts` (`testImplementation` kotlinx-coroutines-test, same version as coroutines)
- Test: `app/src/test/.../spotify/SpotifyCallsTest.kt`, `spotify/ModelsTest.kt`, `engine/PageMessageTest.kt`

**Interfaces:**
- Consumes: the `call`/`result` protocol (Task 2), `GeckoEngine.postToExtension` (Task 1).
- Produces:
  - `PageMessage.Result(id: Int, data: String?, error: String?)`: `data` is the `data` object re-serialized; exactly one of the two is non-null.
  - `sealed interface CallResult<out T> { data class Ok<T>(val value: T); data class Failed(val error: String) : CallResult<Nothing> }`
  - `fun interface Caller { suspend fun call(fn: String, args: JSONObject): CallResult<JSONObject> }`
  - `class SpotifyCalls(send: (JSONObject) -> Boolean, timeoutMs: Long = 15_000) : Caller` with `fun onResult(r: PageMessage.Result)`. Ids start at 1 and increase. An unknown id is ignored, `send` returning false gives `Failed("no-bridge")`, and a timeout gives `Failed("timeout")`.
  - `data class Me(val userId: String, val name: String)`; `object Models { fun me(o: JSONObject): Me }`. A wrong `v` or a missing field throws `IllegalArgumentException`.

- [ ] **Step 1: Write the failing tests:** `PageMessageTest`: `parse_resultOk_keepsDataJson`, `parse_resultError`, `parse_resultWithoutId_returnsNull`. `SpotifyCallsTest` (with `runTest`): `call_sendsCommandWithIncreasingIds` (sent JSON has `cmd:"call"`, `fn`, `args`, ids 1 then 2), `call_completesWithMatchingResult`, `call_ignoresUnknownIds`, `call_timesOut` (`advanceTimeBy(15_001)` → `Failed("timeout")`), `call_whenSendFails_returnsNoBridge`. `ModelsTest`: `me_parses`, `wrongVersion_throws`.
- [ ] **Step 2: Commit and push.** Expected: CI red (unresolved references).
- [ ] **Step 3: Implement.** The service creates `SpotifyCalls(send = engine::postToExtension)` and routes `PageMessage.Result` to `onResult`. It gets a `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`, cancelled in `onDestroy`. `SelfTest` now calls `me` and logs `selftest: me ok <ms>ms` or `selftest: me failed <error>` (no names).
- [ ] **Step 4: Push, green CI, install.** Run `adb shell am start -n io.github.nike442.despotifuck/.MainActivity --es dsf_debug selftest` about 15 s after the app starts, then `adb logcat -d -s DSF > logs/dsf.txt`. Expected: `selftest: me ok`.

### Task 4: Library data (playlists, playlist songs, Liked Songs)

**Files:**
- Modify: `dsf-ext/normalize.js`, `dsf-ext/config.js` (`ops.playlists`, `ops.playlist`, `ops.liked`), `dsf-ext/calls.js`
- Create: `spotify/SpotifyLibrary.kt`. Modify: `spotify/Models.kt`, `engine/PlaybackService.kt`
- Test: `tools/adapter-test/normalize.test.mjs`, `calls.test.mjs`; `spotify/ModelsTest.kt`, `spotify/SpotifyLibraryTest.kt`

**Interfaces:**
- Produces (JS fns, all with `args.offset`/`args.limit`):
  - `library.playlists`: data `{v:1, offset, total, items:[{uri, name, owner, imageUrl}]}`. Folders and non-playlists are skipped; playlists inside folders are included (flattened).
  - `playlist.tracks`: `args.uri`. Data `{v:1, offset, total, contextUri, header:{name, owner, imageUrl}|null, items:[Track]}`, where `Track = {uri, uid|null, title, artists:[string], album, imageUrl|null, durationMs, playable}`. Episodes are skipped; local files are kept with `playable:false`. `total` is the server's total.
  - `liked.tracks`: same shape, `header:null`, and `contextUri` in the Liked Songs format from the notes, built from `me().userId` (fetched once per extension run, then cached).
- Produces (Kotlin): `data class PlaylistSummary(val uri: String, val name: String, val owner: String, val imageUrl: String?)`; `data class TrackItem(val uri: String, val uid: String?, val title: String, val artists: List<String>, val album: String, val imageUrl: String?, val durationMs: Long, val playable: Boolean)`; `data class PlaylistHeader(val name: String, val owner: String, val imageUrl: String?)`; `data class Page<T>(val offset: Int, val total: Int, val items: List<T>)`; `data class TrackPage(val page: Page<TrackItem>, val contextUri: String, val header: PlaylistHeader?)`. Also `Models.playlistPage(o): Page<PlaylistSummary>` and `Models.trackPage(o): TrackPage`.
  - `class SpotifyLibrary(caller: Caller, delayMs: suspend (Long) -> Unit = { delay(it) })` with:
    - `suspend fun me(): CallResult<Me>`
    - `suspend fun playlists(): CallResult<List<PlaylistSummary>>`: pages of 50 until `total`, stopping early on an empty page
    - `suspend fun playlistTracks(uri: String, offset: Int, limit: Int = 100): CallResult<TrackPage>`
    - `suspend fun likedTracks(offset: Int, limit: Int = 100): CallResult<TrackPage>`

    Every call retries once, after `delayMs(2_000)`, on `http-401`; other errors aren't retried. `PlaybackService.library` exposes it.

- [ ] **Step 1: Write the failing JS tests** (fixtures from Task 1):
  - `playlists_mapsFixture`: items deep-equal `[{uri:"spotify:playlist:fixtureA", name:"Fixture Playlist A", owner:"Fixture Owner", imageUrl:"https://i.scdn.co/image/fixtureA"}, {uri:"spotify:playlist:fixtureB", name:"Fixture Playlist B", owner:"Fixture Owner", imageUrl:null}]`, total 3
  - `playlist_mapsTracksAndHeader`: header and `items[0]` exactly the Task 1 values, `contextUri:"spotify:playlist:fixtureA"`
  - `playlist_skipsEpisodesKeepsLocalFilesUnplayable`: 2 items, `items[1].title === "Fixture Local Song"`, `items[1].playable === false`, total 3
  - `normalize_missingImages_giveNullImageUrl`
  - `liked_usesUserCollectionContext`: `contextUri` follows the notes' format with `fixtureuser`; `items[0].title === "Fixture Liked 1"`
  - calls: `run_likedTracks_fetchesMeOnceForContext` (two `liked.tracks` runs → `profileAttributes` fetched once)
- [ ] **Step 2: Write the failing Kotlin tests:**
  - `ModelsTest`: `playlistPage_parses`, `trackPage_parsesNullables` (null uid, imageUrl and header)
  - `SpotifyLibraryTest` (fake `Caller` recording calls):
    - `playlists_fetchesAllPages`: total 120 → calls with offsets 0, 50, 100, and 120 items returned
    - `playlists_stopsOnEmptyPage`: total claims 500, page 2 is empty, so 2 calls
    - `authError_retriedOnceAfterDelay`: the first call fails with `http-401`, then succeeds; the result is Ok, with one 2,000 ms delay
    - `otherErrors_notRetried`: `http-500` → 1 call, Failed
- [ ] **Step 3: Run the JS tests** (expected FAIL), then **commit and push** all the new tests (expected CI red).
- [ ] **Step 4: Implement** the JS (JSON paths from the fixtures) and the Kotlin. Run the JS tests (PASS) and push (CI green).
- [ ] **Step 5: Extend `SelfTest`** to log `selftest: <fn> ok items=<n> total=<t> <ms>ms` for `library.playlists` (all pages), `playlist.tracks` (first playlist, limit 5) and `liked.tracks` (limit 5). Install, run selftest, and check the log has three `ok` lines and no names.

### Task 5: Play a playlist or Liked Songs from any song

**Files:**
- Modify: `dsf-ext/config.js` (`play`), `dsf-ext/calls.js`; `spotify/SpotifyLibrary.kt`
- Test: `tools/adapter-test/calls.test.mjs`, `spotify/SpotifyLibraryTest.kt`

**Interfaces:**
- Produces (JS fn `player.play`): args `{context, track?, uid?, shuffle?}`. It POSTs `fill(config.play.body, {context, track, uid, shuffle})` to `session.spclient() + fill(pathTemplate, {device})` with the copied headers. Data is `{v:1}`. Without `deviceId()` or `spclient()` it returns `no-device`.
- Produces (Kotlin): `suspend fun SpotifyLibrary.play(contextUri: String, trackUri: String? = null, trackUid: String? = null, shuffle: Boolean = false): CallResult<Unit>`.

- [ ] **Step 1: Write the failing tests:**
  - JS:
    - `play_postsCommandToOwnDevice`: device `"d".repeat(40)`; the URL is the template filled with that device; the body equals `fill(play-command.json, {context:"spotify:playlist:fixtureA", track:"spotify:track:fixtureT1", uid:"fixtureU1"})`
    - `play_withoutTrack_dropsSkipTo`
    - `play_shuffle_setsShuffleOption`
    - `play_beforeDeviceSeen_reportsNoDevice`
  - Kotlin: `play_sendsArgs` (fn `player.play`, args with `context`, `track`, `uid`, `shuffle`; null ones left out)
- [ ] **Step 2: Run the JS tests** (FAIL), push (CI red), implement, run (PASS), push (CI green).
- [ ] **Step 3: Check on the phone (needs Niko, it starts music).** Add `DebugCommand.PlayTest` (parsed from `"play-test"`, with a `DebugCommandTest` case written and pushed first), which plays the first playlist from its 3rd song via `SpotifyLibrary.play`. Run it with Niko's OK. Expected: that song plays, and `now playing:` appears in the log.
- [ ] **Fallback, only if Task 1 found no player command:** implement `player.play` in a content script (`dsf-ext/page.js`, registered for `https://open.spotify.com/*`). It switches the page to `/playlist/<id>` (or `/collection/tracks`) with `history.pushState` plus a `popstate` event, waits up to 5 s for the song row (`data-testid` selectors in `config.js`), and clicks its play button. `play_*` tests then exercise the content script's pure helpers. The `player.play` protocol stays the same.

### Task 6: App shell (theme, tabs, mini-player, login gate, Debug)

**Files:**
- Create: `ui/theme/DsfTheme.kt` (`object DsfColors`, `DsfTheme { }`), `ui/nav/Nav.kt`, `ui/AppShell.kt`, `ui/MiniPlayer.kt`, `ui/LoginScreen.kt`, `ui/HomeScreen.kt`, `ui/SearchScreen.kt`, `ui/GeckoHost.kt` (moved out of `SpikeScreen.kt`, unchanged), `ui/LoadState.kt` (`sealed interface LoadState<out T> { Loading; Loaded(value); Failed(error) }`), `ui/ErrorText.kt`
- Modify: `MainActivity.kt` (shows `AppShell`), `ui/SpikeScreen.kt` (title "Debug"), `engine/PlaybackService.kt` (`val art: StateFlow<Bitmap?>`, set where artwork arrives), `gradle/libs.versions.toml` + `app/build.gradle.kts` (Coil 3: `coil-compose`, `coil-network-okhttp`)
- Test: `app/src/test/.../ui/nav/NavTest.kt`, `ui/ErrorTextTest.kt`

**Interfaces:**
- Consumes: `PlaybackService.stats`, `art`, `library`, `send(PlayerCommand.*)`; `SpotifyLibrary.playlists()`.
- Produces: `object ErrorText { fun of(code: String): String }` (plain-words message for a bridge error code); `LoadState`.
- Produces:
  - `enum class Tab { HOME, SEARCH, LIBRARY }`
  - `sealed interface Route { data object Home; data object Search; data object Library; data class Playlist(val uri: String, val name: String); data object Liked; data object Debug }`
  - `data class Nav(val stack: List<Route>)` with:
    - `val top: Route`
    - `val tab: Tab`: the tab whose root is `stack.first()`
    - `fun select(tab: Tab): Nav`: that tab's root alone
    - `fun push(r: Route): Nav`
    - `fun back(): Nav?`: pops; from a non-Home root goes to `Home`; returns null at the Home root (the app closes)
    - `companion fun start() = Nav(listOf(Route.Home))`

- [ ] **Step 1: Write the failing tests:**
  - `NavTest`: `startsOnHome`, `pushThenBack_returnsToPrevious`, `selectTab_showsItsRoot`, `selectCurrentTab_popsToRoot`, `backAtLibraryRoot_goesHome`, `backAtHomeRoot_returnsNull`
  - `ErrorTextTest`:
    - `of_stillStarting`: `no-session`, `no-bridge` → "Spotify is still starting…"
    - `of_noDevice`: `no-device` → "The player is still loading. Try again in a few seconds."
    - `of_timeout`: `timeout` → "Spotify didn't answer. Try again."
    - `of_spotifyChanged`: `no-hash:fetchPlaylist`, `api-error`, `bad-response`, `http-400` → "Spotify changed something. Open ··· → Debug and copy the log."
    - `of_expired`: `http-401` → "Spotify session expired. Try again."
    - `of_other`: `network` → "Something went wrong (network)."

  Push (CI red).
- [ ] **Step 2: Implement `Nav`**, then the screens:
  - `AppShell`: background plus the top gradient, the content for `nav.top`, the `MiniPlayer` (only while a title is known) above a bottom bar with Home, Search and Library (material-icons-core `Home`, `Search`, `AutoMirrored.Filled.List`; selected tab in accent). Back is handled with `BackHandler`. When `stats.loggedIn == false` it shows `LoginScreen` instead.
  - `LoginScreen`: the web player full screen plus one line: "If 'Continue with Google' doesn't work, use 'Log in with email code'."
  - `HomeScreen`: a header row with "DeSpotiFUCK" and a `···` menu with "Debug", then "Your playlists" as a 2-column grid of tiles (cover and name; a tap pushes `Playlist`). While loading it shows a spinner; on failure, `ErrorText.of(error)` and a Retry button.
  - `SearchScreen`: "Search arrives in the next update."
  - `MiniPlayer`: a pill (corner 28dp, `#1C1720`) with art 44dp, title/artist on one line each, and ⏮ ⏯ ⏭ sending `PlayerCommand`.
  - `Route.Debug` shows the existing `SpikeScreen`.
- [ ] **Step 3: Push** (CI green), install, `adb exec-out screencap -p > shots/m1-home.png`, and look at it.

### Task 7: Library, playlist and Liked Songs screens

**Files:**
- Create: `ui/LibraryScreen.kt` (tabs "Playlists" and "Liked Songs"), `ui/TrackListScreen.kt` (shared by `Playlist` and `Liked`), `ui/TrackRow.kt`, `ui/TrackPager.kt`, `ui/Format.kt`
- Modify: `ui/AppShell.kt` (routes)
- Test: `ui/TrackPagerTest.kt`, `ui/FormatTest.kt`

**Interfaces:**
- Consumes: `SpotifyLibrary` (Tasks 4–5), `Nav`/`Route`, `LoadState`, `ErrorText` (Task 6).
- Produces:
  - `data class TrackPager(val limit: Int = 100, val items: List<TrackItem> = emptyList(), val loadedUpTo: Int = 0, val total: Int? = null, val contextUri: String? = null, val header: PlaylistHeader? = null)` with `fun nextOffset(): Int?` (null once `loadedUpTo >= total`) and `fun append(p: TrackPage): TrackPager`. A page whose offset isn't `nextOffset()` is ignored; otherwise `loadedUpTo = offset + limit`.
  - `fun formatDuration(ms: Long): String`; `fun songCount(n: Int): String`

- [ ] **Step 1: Write the failing tests:**
  - `TrackPagerTest`: `firstOffsetIsZero`, `nextOffsetAdvancesByLimitNotItemCount` (a 98-item page at offset 0 → next is 100), `doneWhenOffsetReachesTotal`, `staleOrDuplicatePageIgnored`
  - `FormatTest`:
    - `formatDuration`: 185000 → `"3:05"`, 3723000 → `"1:02:03"`, 0 and -5 → `"0:00"`
    - `songCount`: 1 → `"1 song"`, 87 → `"87 songs"`

  Push (CI red).
- [ ] **Step 2: Implement:**
  - `LibraryScreen`: "Library" heading; tabs; Playlists is a list of rows (cover 56dp and name) that push `Playlist`; Liked Songs pushes `Liked`.
  - `TrackListScreen`:
    - header: cover 220dp with 16dp corners; name 26sp bold; `"<owner> · <songCount(total)>"`
    - buttons: Play (accent pill) → `play(contextUri)`; Shuffle (outlined pill) → `play(contextUri, shuffle = true)`
    - rows: `TrackRow` with cover 48dp, title, artists joined by ", ", and `formatDuration` on the right; unplayable rows grey and not tappable; a tap → `play(contextUri, track.uri, track.uid)`
    - loads the next page when the last visible row is within 20 of the end
  - Errors show `ErrorText.of` with a Retry button (load) or a Toast (play).
- [ ] **Step 3: Push** (CI green), install, screenshot to `shots/m1-playlist.png`.

### Task 8: Phone check with Niko, then the docs

**Files:**
- Create: `docs/spike/M1-checklist.md`
- Modify: `docs/spotify-adapter-notes.md`, `CLAUDE.md` (Status), `README.md` ("Current plan")

- [ ] **Step 1: Write `M1-checklist.md`** in the M0 checklist's style (plain words, ✅/❌ column):
  - L1: Home shows your playlists with covers
  - L2: the Library playlist count matches Spotify's
  - L3: the biggest playlist scrolls to its last song
  - L4: a song from the middle of a playlist plays, then the next one plays
  - L5: Play and Shuffle work
  - L6: a song from Liked Songs plays
  - L7: the mini-player buttons work, and the watch and Now Bar still do
  - L8: after 1+ hour paused, opening a playlist still works
  - L9: ··· → Debug still shows the log and the web player
- [ ] **Step 2: Niko runs it.** Fix what fails (each fix test-first, as above).
- [ ] **Step 3: Update the docs:** the notes (what worked, dated), CLAUDE.md Status (M1 done; next is the M2 plan), README's current plan. Commit and push.

---

## After M1 (each gets its own plan, starting with a discovery step like Task 1)

- **M2 Search:** `searchDesktop` with grouped results (top result, songs, artists, albums, playlists); artist and album pages; play any of them. Reuses the `call` bridge, `TrackListScreen` and `play`.
- **M3 Now Playing:**
  - seek bar (Gecko `MediaSession.seekTo`); shuffle and repeat (player commands)
  - lyrics: Spotify's own if the free account gets them, otherwise LRCLIB, with a pure, tested LRC parser
  - queue: reordering only where Spotify allows it
  - Add to playlist, plus the long-press song menu (Add to queue / Add to playlist) on every song list: the first change to Niko's account, so it gets tested on a scratch playlist with his OK
  - tapping the mini-player opens Now Playing
  - "add songs" suggestions at the bottom of your own playlists, like Spotify (Niko, M1 check 2026-12-09)
- **M4 Home, History, Settings:**
  - play history in SQLite via `SQLiteOpenHelper` (not Room: Room needs KSP in CI, for no gain here)
  - Recently played cards; History screen grouped by day; library snapshot cached for an instant Home
  - Settings (autoplay, ad blocker, Debug, clear cache, log out, version); Account page from `me`
- **M5 On this device:** MediaStore browsing and `media3-exoplayer` (player only, no Media3 session). `SystemMediaSession` follows whichever source is playing, one source at a time.
- **M6 Polish:**
  - original icon (the cassette "NO ADS" idea)
  - Melo look pass; error screens; battery prompt
  - rebuild the player after Android reaps it only when the app comes to the front or something asks to play, not right away in the background (M1 check 2026-12-09)
- Dropped from the spec: release keystore (builds stay signed with the committed `signing/debug.keystore`, per CLAUDE.md).
