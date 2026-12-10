# M4 Home and Settings Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Home shows Spotify's own six top tiles above Niko's playlists and opens at once from a saved copy; a new
Settings screen has Account, Log out, Debug, About (and Autoplay only if Spotify keeps it per account).

**Architecture:** As M1–M3b: the extension (`assets/dsf-ext/`) asks Spotify and answers in our `"v":1` format;
`SpotifyLibrary`/`Models` read it; pure, unit-tested state classes drive Compose screens. The saved Home copy is a
small JSON string in the app's own preferences. Log out clears Spotify's site data in GeckoView's storage.

**Tech Stack:** Kotlin, Jetpack Compose, GeckoView, a WebExtension (JS, `node --test`), GitHub Actions CI.

**Spec:** `docs/superpowers/specs/2026-12-10-m4-home-and-settings-design.md`

## Global Constraints

- All Spotify knowledge (operations, hashes, variables, hosts, answer shapes) lives in the extension
  (`assets/dsf-ext/`). Kotlin reads only our own `"v":1` format.
- Tests first: JS red/green locally (`"/c/Program Files/nodejs/node.exe" --test "tools/adapter-test/*.test.mjs"`);
  Kotlin red commit pushed (CI fails), then green commit (CI passes). No new libraries.
- **No personal data in the `DSF` log**: no names, titles, ids, tokens. Fixtures are synthetic; raw recordings stay
  in `logs/` and are never committed.
- The saved Home copy is kept only in the app's own storage on the phone and never sent anywhere.
- Phone driving (Niko's standing OK): before any tap or screenshot, `adb shell dumpsys activity activities | grep -m1
  topResumedActivity` must name `io.github.nike442.despotifuck`; otherwise don't touch the phone.
- Log out clears **only** Spotify's login/site data in the engine: uBlock, its filters, `dsf-ext` and its storage stay.
- Commit messages end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Push only to `main`.

## Review Focus

1. Spotify's tiles include things the app can't open (podcast, episode, the DJ, an unknown type) → skipped, the
   next item fills the place; never a dead tile. (Task 2 `homeTiles_skipsKindsTheAppCantOpen`.)
2. The saved copy is from an older format or damaged → ignored, Home behaves as on first start, no crash.
   (Task 4 `fromJson_damagedOrOldFormat_isNull`.)
3. Coming back to Home over and over (Now Playing, a playlist, back) → tiles asked at most once a minute.
   (Task 4 `refresh_atMostOncePerMinute`.)
4. Playlists load but tiles fail, or the other way round → what succeeded shows; a quiet note only when something
   failed and a saved copy is on screen. (Task 4 `HomeData` tests.)
5. Log out, then log in to another account → nothing of the old account shows (saved Home, recently used order).
   (Task 6 `forgetAccount_clearsHomeAndRecent`.)

---

### Task 1: Discovery: record Home's tiles, the profile picture and Autoplay (Claude drives, ~15 minutes)

**Files:**
- Create (synthetic) in `tools/adapter-test/fixtures/`: `home-tiles.json` (the tiles answer, with one playlist,
  album, artist, Liked Songs and one kind the app can't open), `home-tiles-request.json`; if Autoplay is per account:
  `autoplay-read.json`, `autoplay-set-request.json`.
- Modify: `docs/spotify-adapter-notes.md` (new section "Home and Settings (date)"), `profileAttributes.json` fixture
  if the picture field isn't in it.

**Interfaces:**
- Consumes: `trace-api`, `probe <op> <json>`, `probe-post`, `clear-dumps` (`engine/DebugCommand.kt`).
- Produces for Tasks 2–3: the tiles' op, variables and fallback hash; where the six tiles sit in the answer and
  their item types; the profile picture field; **the Autoplay verdict**: one account value with a read and a write
  request, or not (its own storage, per device, or inside play commands).

- [ ] **Step 1: Record.** With DeSpotiFUCK in front: `trace-api`, then Debug → Show web player.
  - Let Spotify's Home load (open.spotify.com); scroll it once.
  - Open the profile (avatar → Profile).
  - Settings → Autoplay: flip it once and flip it back at once. Tell Niko it happened (time, "off then on again").
- [ ] **Step 2: Collect at once:** `adb logcat -d -s DSF > logs/trace-m4.txt`;
  `adb pull /sdcard/Android/data/io.github.nike442.despotifuck/files/dumps logs/api-dumps-m4`; `clear-dumps`.
- [ ] **Step 3: Probe** the tiles op with the recorded variables twice (same answer twice = readable); probe
  `profileAttributes` and note the picture field. For Autoplay, probe the read request if there is one.
  Expected: the tiles answer lists ≥ 6 items in Spotify's order.
- [ ] **Step 4: Rule on Autoplay** in the ledger: `Ruling: Autoplay is <per account | not per account> — <evidence>`.
  Not per account → Task 3 is skipped (spec: no Autoplay row in M4).
  If the tiles can't be read reliably → ledger ruling to use Spotify's strict recently-played list instead (the
  spec's fallback), record that request too, and tell Niko.
- [ ] **Step 5: Write the notes section and the synthetic fixtures; commit** (`docs: M4 recording …`).

### Task 2: The extension: Home tiles and the profile picture

**Files:**
- Modify: `app/src/main/assets/dsf-ext/config.js` (op `homeTiles` + fallback hash; `homeTilesMax: 6`),
  `normalize.js` (`homeTiles(raw)`, `me` adds `imageUrl`), `calls.js` (fn `home.tiles`).
- Test: `tools/adapter-test/normalize.test.mjs`, `calls.test.mjs`.

**Interfaces:**
- Produces: bridge fn `home.tiles {}` → `{v:1, tiles:[{kind:"playlist"|"album"|"artist"|"liked", uri, name,
  imageUrl}]}` (≤ 6, Spotify's order; `imageUrl` https or null); `me` → `{v:1, userId, name, imageUrl}`.

- [ ] **Step 1: Write the failing tests**
  - `homeTiles_readsTheTiles`: the fixture gives the playlist, album, artist and Liked Songs in order with names
    and https covers; Liked Songs (Spotify's collection uri) has `kind:"liked"`.
  - `homeTiles_skipsKindsTheAppCantOpen`: the podcast/episode/unknown item is absent and the next item follows.
  - `homeTiles_keepsAtMostSix`: a fixture with nine openable items gives six.
  - `homeTiles_refusedAnswer_throws` (GenericError / missing data → `bad-response`, as `editable`).
  - `me_readsThePicture` (and `imageUrl: null` without one).
  - `run_homeTiles_asksTheRecordedOp` (calls.test: the op and variables from Task 1 are sent).
- [ ] **Step 2: Run** the JS tests. Expected: the new tests FAIL (`homeTiles is not a function`).
- [ ] **Step 3: Implement** `normalize.homeTiles`, the `me` picture, config op, `fns["home.tiles"]` (no args).
- [ ] **Step 4: Run** the JS tests. Expected: all PASS.
- [ ] **Step 5: Commit** (`feat: the extension reads Spotify's Home tiles and the profile picture`).

### Task 3 (only if Task 1 ruled Autoplay per account): Autoplay read and change

**Files:** `config.js`, `normalize.js` (`autoplay(raw)` → `{v:1, on}`), `calls.js` (fns `settings.autoplay`,
`settings.setAutoplay {on:boolean}` through the shared `change()` refusal check); `SpotifyLibrary.kt`, `Models.kt`;
tests in `normalize.test.mjs`, `calls.test.mjs`, `ModelsTest.kt`, `SpotifyLibraryTest.kt`.

**Interfaces:**
- Produces: `SpotifyLibrary.autoplay(): CallResult<Boolean>`, `SpotifyLibrary.setAutoplay(on: Boolean):
  CallResult<Unit>`, `Models.autoplay(o): Boolean`.

- [ ] **Step 1: Failing tests:** `autoplay_reads` (true/false from the fixture), `run_setAutoplay_sendsTheValue`,
  `run_setAutoplay_refusesNonBoolean` (nothing sent), `run_setAutoplay_refusalInsideOk_isApiError`;
  Kotlin `autoplay_reads`, `setAutoplay_sendsOn`.
- [ ] **Step 2: Run** JS tests locally (FAIL), push the Kotlin red commit (CI FAIL: unresolved `autoplay`).
- [ ] **Step 3: Implement.** If Task 1 showed the page reads the value only when it loads, add
  `GeckoEngine.reloadWhenIdle()` (reload the page the next time `playing == false`; once) and call it after a
  successful `setAutoplay`. Otherwise no reload.
- [ ] **Step 4: Run** JS tests (PASS); push green (CI PASS). **Step 5: Commit.**

### Task 4: Home's data: tiles in the app, the saved copy, refresh pacing

**Files:**
- Modify: `spotify/Models.kt` (`HomeTile`, `TileKind`, `Models.homeTiles`, `Me.imageUrl`), `spotify/SpotifyLibrary.kt`
  (`homeTiles()`).
- Create: `ui/home/HomeSnapshot.kt`, `ui/home/HomeData.kt`, `ui/home/TileRefresh.kt`, `ui/home/HomeStore.kt`.
- Test: `ModelsTest.kt`, `SpotifyLibraryTest.kt`, `ui/home/HomeSnapshotTest.kt`, `HomeDataTest.kt`,
  `TileRefreshTest.kt`, `HomeStoreTest.kt`.

**Interfaces:**
- Produces:
  - `enum class TileKind { Playlist, Album, Artist, Liked }`; `data class HomeTile(val kind: TileKind, val uri:
    String, val name: String, val imageUrl: String?)`; `data class Me(val userId: String, val name: String,
    val imageUrl: String? = null)`.
  - `SpotifyLibrary.homeTiles(): CallResult<List<HomeTile>>` (fn `home.tiles`).
  - `data class HomeSnapshot(val tiles: List<HomeTile>, val playlists: List<PlaylistSummary>)` with
    `fun toJson(): String` and `companion fun fromJson(s: String?): HomeSnapshot?` (JSON with `"v":1`; null when
    missing, damaged or another `v`).
  - `interface KeyValue { fun get(key: String): String?; fun put(key: String, value: String); fun remove(key: String) }`
    and `fun SharedPreferences.asKeyValue(): KeyValue`.
  - `class HomeStore(kv: KeyValue)`: `load(): HomeSnapshot?`, `save(s: HomeSnapshot)`, `clear()`; key `"home"` in
    prefs file `"dsf-home"`.
  - `data class HomeData(val tiles: List<HomeTile>?, val playlists: LoadState<List<PlaylistSummary>>, val note:
    String?)` with `companion fun start(saved: HomeSnapshot?)`, `tilesLoaded(t)`, `tilesFailed(error)`,
    `playlistsLoaded(p)`, `playlistsFailed(error)`, `retrying()`, `snapshot(): HomeSnapshot?` (only when both
    tiles and playlists came fresh in this run).
  - `class TileRefresh(private val minGapMs: Long = 60_000)`: `fun shouldAsk(nowMs: Long): Boolean` (true the
    first time, then only `minGapMs` after the last true).

- [ ] **Step 1: Failing tests:**
  - Models: `homeTiles_reads` (kinds mapped from `"playlist"|"album"|"artist"|"liked"`; an unknown kind is
    skipped), `me_readsThePicture`. SpotifyLibrary: `homeTiles_asksTheBridge`.
  - `HomeSnapshotTest`: `roundTrip_keepsEverything`, `fromJson_damagedOrOldFormat_isNull` (`"{"`, `""`, `null`,
    `{"v":2,…}`).
  - `HomeDataTest`:
    - `start_withSaved_showsItAtOnce` (tiles and playlists from the copy, playlists `Loaded`, note null);
    - `start_withoutSaved_isLoading` (tiles null, playlists `Loading`);
    - `fresh_replacesSaved`; `playlistsFailed_withSaved_keepsThemWithANote`;
    - `playlistsFailed_withoutSaved_isTodaysError` (playlists `Failed`, note null);
    - `tilesFailed_withoutSaved_hidesTiles_playlistsStillShow` (tiles empty, playlists unaffected);
    - `snapshot_onlyWhenBothFresh`.
  - `TileRefreshTest`: `refresh_atMostOncePerMinute` (0 → true, 30 s → false, 61 s → true).
  - `HomeStoreTest` (a map-backed `KeyValue`): `save_thenLoad`, `clear_forgetsIt`, `load_damaged_isNull`.
- [ ] **Step 2: Push the red commit.** Expected: CI FAIL (unresolved `HomeTile`, `HomeSnapshot`, …).
- [ ] **Step 3: Implement** the types above. The note's text: `"Couldn't refresh. Showing your last Home."`.
- [ ] **Step 4: Push green.** Expected: CI PASS. **Step 5:** (the commits are the steps above).

### Task 5: Home on screen: tiles, instant start, refresh when shown

**Files:**
- Modify: `ui/HomeScreen.kt` (tile grid above "Your playlists"; the note with Retry; ··· opens Settings),
  `ui/AppShell.kt` (load the store at start; `HomeData`; ask tiles when Home is shown through `TileRefresh`; save
  the snapshot), `ui/nav/Route.kt` (`data object Settings : Route`).
- Create: `ui/home/HomeTiles.kt` (the 2×3 grid of compact tiles; `fun routeFor(t: HomeTile): Route`).
- Test: `ui/home/HomeTilesTest.kt` (`routeFor`), `ui/nav` test if `Settings` changes the back stack rules.

**Interfaces:**
- Consumes: Task 4's types; `Route.Playlist(uri, name)`, `Route.Album`, `Route.Artist`, `Route.Liked`.
- Produces: `HomeScreen(data: HomeData, onRetry, onOpen: (Route) -> Unit, onSettings: () -> Unit, gridState)`.

- [ ] **Step 1: Failing test** `routeFor_eachKind` (playlist → `Route.Playlist(uri, name)`, album → `Route.Album`,
  artist → `Route.Artist`, liked → `Route.Liked`). Push red (CI FAIL).
- [ ] **Step 2: Implement** `routeFor` and the screen. Tiles: two columns, three rows, 52 dp high, cover square on
  the left, name (max 2 lines) on the right, `Color.White.copy(alpha = 0.09f)` rounded 8 dp (sketch C). No heading.
  Tiles hidden when the list is empty or null. The playlists grid is today's. Tiles are asked when Home becomes
  the top route and `TileRefresh.shouldAsk(now)`; playlists keep today's loading, starting from the saved copy.
  Every fresh pair is saved with `HomeStore.save`.
- [ ] **Step 3: Push green** (CI PASS), install, and **look** (DeSpotiFUCK in front): cold start shows the saved Home
  at once; tiles match the top of Spotify's Home (Show web player); a tile opens its page; Back returns to Home.
- [ ] **Step 4: Commit** (the pushes above).

### Task 6: Settings and Log out

**Files:**
- Create: `ui/settings/SettingsScreen.kt`, `ui/settings/Account.kt` (`fun forgetAccount(home: HomeStore, recent:
  KeyValue)`).
- Modify: `engine/GeckoEngine.kt` (`fun logOut(onDone: () -> Unit)`), `engine/PlaybackService.kt` (pass-through),
  `ui/AppShell.kt` (Route.Settings; Debug opens from Settings; `forgetAccount(HomeStore(…), getSharedPreferences(
  "dsf-playlists").asKeyValue())`), `ui/HomeScreen.kt` (··· → Settings, the old menu goes).
- Test: `ui/settings/AccountTest.kt`.

**Interfaces:**
- Consumes: `SpotifyLibrary.me()` (with `imageUrl`), Task 3's `autoplay`/`setAutoplay` if it ran, `HomeStore`.
- Produces: `SettingsScreen(me: LoadState<Me>, autoplay: LoadState<Boolean>?, onAutoplay: (Boolean) -> Unit,
  onLogOut: () -> Unit, onDebug: () -> Unit, version: String)` (`autoplay == null` → no row).

- [ ] **Step 1: Failing test** `forgetAccount_clearsHomeAndRecent` (`"home"` gone from the home store and `"recent"`
  from the playlists prefs, M3b's recently-used order; any other key untouched). Push red.
- [ ] **Step 2: Implement.**
  - Rows top to bottom: Account (picture, name), Autoplay (only when Task 3 ran and the read worked; subtitle
    `"Keep playing similar songs when a playlist or album ends"`; a refused flip flips back with
    `"Couldn't change Autoplay"`), Log out, Debug, About (`"DeSpotiFUCK"` + `BuildConfig.VERSION_NAME`).
  - Log out dialog: title `"Log out of Spotify?"`, text `"You'll need your password to log back in."`, buttons
    **Log out** / **Cancel**.
  - `GeckoEngine.logOut`: pause, then `runtime.storageController.clearDataFromBaseDomain("spotify.com",
    StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.DOM_STORAGES or
    StorageController.ClearFlags.SITE_DATA)`, then reload the page; the existing `sp_dc` check reports logged out
    and AppShell shows the login screen. Then `forgetAccount(...)`. Log only `logout: done` / `logout: failed <type>`.
- [ ] **Step 3: Push green** (CI PASS), install, look at Settings (DeSpotiFUCK in front). **Do not tap Log out**:
  that check is Niko's, in Task 7.
- [ ] **Step 4: Commit** (the pushes above).

### Task 7: Phone check, then the docs

**Files:** Create `docs/spike/M4-checklist.md`; modify `docs/spotify-adapter-notes.md`, `CLAUDE.md` (Status, Where
things are, Open), `README.md` (plans line).

- [ ] **Step 1: Write the checklist** (plain words, as M3b's): H1 cold start shows Home at once; H2 tiles match
  Spotify's Home; H3 a tile opens its page (playlist, album, artist, Liked Songs); H4 playing something then coming
  back updates the tiles; H5 Wi-Fi off → saved Home with the quiet note, Retry works with Wi-Fi on; H6 Settings
  shows the name and picture, version; H7 Autoplay (if present) flips and the music isn't stopped; H8 **Log out
  (with Niko, who logs back in with the password)**: login screen, then everything back after logging in; H9 the
  watch, earbuds, notification and Now Bar still work.
- [ ] **Step 2: Run H1–H7 and H9's media keys** (DeSpotiFUCK in front before every tap), then ask Niko for H8 and
  the watch. Pull `adb logcat -d -s DSF > logs/dsf-m4-checklist.txt` at once; fix failures test-first.
- [ ] **Step 3: Docs:** the notes section gets what the check taught; `CLAUDE.md`: M4 done, new files, next M5;
  README plans line. Commit and push.

## After M4

M5 (On this device) and M6 (Polish) as outlined at the end of the M1 plan. Still wished for: "see all songs" for a
search; more customization in Settings, including the Autoplay switch if M4 left it out.
