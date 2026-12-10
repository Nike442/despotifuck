# DeSpotiFUCK M3b: Playlists from the Player Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**For Niko, in plain words:** this lets you change your playlists without leaving the app.
- **"+" on Now Playing:** opens your playlists with a tick on the ones that already hold the song. Tap to add, tap
  a ticked one to remove.
- **Long-press any song:** add it to a playlist, remove it from the playlist (or Liked Songs) you're looking at, or
  go to its artist or album.
- **Recommended songs:** Spotify's suggestions under your own playlists, each with ⊕ to add it and Refresh for more.
- **Undo:** every add and remove shows a short message with an Undo button.

As before, the app first has to learn how Spotify's page does these things. Task 2 needs about ten minutes of you
in Show web player, on a throwaway playlist you make for it.

Choices I made that you might want differently:
- **Folders:** playlists inside folders show up in the same list, as on the Library tab.
- **Where Recommended songs appear:** once the whole playlist has loaded (scroll to the end), as in Spotify.
- **A song put back with Undo** still has its long-press menu. Removing it again removes the song from that
  playlist (every copy), because the app doesn't yet know the new row.

**Goal:** The M3b design: "+" with ticks on Now Playing, Undo, the long-press song menu everywhere, and Recommended
songs under Niko's own playlists, on M1–M3's bridge.

**Architecture:** As M1–M3.
- **The extension** gains two reads and three changes:
  - reads: Niko's editable playlists with the ticks for one song; a playlist's suggestions;
  - changes: put a song in or take it out of a playlist by song; remove one row; add a song at a spot.
- **Kotlin** gains:
  - models and library calls for these;
  - pure, unit-tested logic for the sheet, Undo, the recently-used order, the menu and the list edits;
  - one edits controller in `AppShell` that sends every change and offers Undo in a snackbar;
  - the sheet, the menu and the suggestions section.

**Tech Stack:** as M3 (Kotlin, Compose Material 3, GeckoView + its WebExtension, coroutines, Coil 3, `org.json`,
JUnit 4, `node --test`). **No new libraries:** the snackbar is Material 3's `SnackbarHost`; icons come from
`material-icons-core` (`Add`, `Check`, `Refresh`) or `NpIcons`.

**Spec:** `docs/superpowers/specs/2026-12-10-m3b-playlists-design.md` (approved by Niko 2026-12-10). Also read
`CLAUDE.md`, `docs/spotify-adapter-notes.md` and the M3 plan `docs/superpowers/plans/2026-12-09-m3-now-playing.md`.

## Global Constraints

- applicationId `io.github.nike442.despotifuck`; app name exactly `DeSpotiFUCK`; Galaxy S23+ only (arm64).
- **All Spotify knowledge lives in `app/src/main/assets/dsf-ext/`** (operations, variables, hashes, URLs, bodies,
  answer paths). Kotlin only parses `"v":1`.
- **Account changes:**
  - Only from Niko's tap, and only these: a song in or out of one of his playlists, and (M3's) Liked Songs.
  - The bridge refuses a playlist that isn't `spotify:playlist:<id>`, Liked Songs' stand-in id
    (`config.likedSongsUri`), and a song that isn't `spotify:track:<id>`. Nothing is sent then.
  - Tried on the phone only with Niko's OK, on **a throwaway playlist he makes**. Liked Songs is tried only on a
    song he picks.
- **No personal data in the DSF log from new code:** no tokens, playlist or song names, titles, ids, uids. Only
  function names, counts, timings, error codes, answer type names.
- **No timed polling.** When each thing is asked for:
  - the editable list: once per login, and when the sheet opens (with the ticks);
  - suggestions: when a playlist screen opens, and on Refresh.
- The recently-used order is kept on the phone only (`SharedPreferences` `"dsf-playlists"`, playlist uris), never
  sent or logged.
- Never block `adstudio-assets.scdn.co` or the core hosts. M1–M3, the watch, Now Bar, notification, earbuds, ad
  muting and the "can't play" recovery keep working.
- Raw dumps stay on the phone and in `logs/` (git-ignored). Fixtures are synthetic (`fixture…` values).
- **Testing:**
  - Builds run only in GitHub Actions; push the failing test first, then the code. CI runs JS before Kotlin.
  - JS tests run locally: `"/c/Program Files/nodejs/node.exe" --test "tools/adapter-test/*.test.mjs"` (Git Bash).

## Review Focus

1. **The song changes while the "+" sheet is open:** a tap still changes the song the sheet opened for. Test
   `tap_actsOnTheSongItOpenedFor` (Task 6).
2. **Double taps and refusals:** a busy row ignores taps; a refusal flips the tick back and says so; a timeout asks
   Spotify for the list again instead of guessing. Tests `tap_whileBusy_isIgnored`, `done_refused_rollsBackAndSaysSo`,
   `done_timeout_asksAgain`, `loaded_whileBusy_keepsTheShownTick` (Task 6).
3. **Removing a row, then scrolling on:** later pages neither skip nor repeat a song. Tests
   `without_shiftsTheNextOffsetBack`, `inserted_putsTheRowBack` (Task 7).
4. **Something other than one of his playlists, or not a song:** the bridge refuses it without sending anything. The
   cases are an album, Liked Songs' stand-in id, a bad uid and an episode. Test
   `run_playlistChanges_refuseOtherUris` (Task 4).
5. **Folders nested, or listed twice:** every playlist appears exactly once, and nothing loops. Test
   `editablePlaylists_flattensFoldersOnce` (Task 5).

---

### Task 1: Discovery tool: read-only POST probe

**Files:**
- Modify: `app/src/main/assets/dsf-ext/calls.js`, `config.js`, `background.js`, `engine/DebugCommand.kt`,
  `engine/PlaybackService.kt` (`runDebug`)
- Test: `tools/adapter-test/calls.test.mjs`, `app/src/test/.../engine/DebugCommandTest.kt`

**Interfaces:**
- Produces (JS): `calls.create(deps).probePost(address, body): Promise<{ok:true, body}|{ok:false, error}>`.
  - Sends a POST with the page's session.
  - `address` must be one of `config.probePostAddresses` (initially `["spclient:/extendp/"]`), resolved like
    `spotifyUrl`.
  - Anything else gives `{ok:false, error:"not-allowed"}` with nothing fetched. Only reads go on that list.
- Produces (Kotlin): `DebugCommand.ProbePost(name: String, address: String, bodyJson: String)`.
  - Parsed from `"probe-post <name> <address> <json>"`; `name` as `probe-get`'s; else `null`.
  - Port message `{cmd:"probe-post", name, address, body}` → dump `<name>.response`, or log
    `probe-post <name> failed: <error>`.

- [ ] **Step 1: Write the failing tests.**
  - In `calls.test.mjs`:
    - `probePost_allowedAddress_postsWithTheSession`: method POST, the fake spclient origin + `/extendp/`, the JSON
      body, the session's `authorization`.
    - `probePost_otherAddresses_refusedWithoutFetching`: `spclient:/connect-state/v1/cluster` and
      `https://api.spotify.com/v1/me`.
  - In `DebugCommandTest`: `parse_probePost`, `parse_probePost_badJson_isNull`.
- [ ] **Step 2: Run** the JS tests. Expected: the two new ones FAIL (`probePost` is not a function). Commit and push;
  CI is red.
- [ ] **Step 3: Implement** the above.
- [ ] **Step 4: Run** the JS tests (all pass), push, CI green, install.

### Task 2: Discovery: record the playlist traffic (needs Niko, ~10 minutes)

**Files:**
- Create (synthetic) in `tools/adapter-test/fixtures/`:
  - answers: `editablePlaylists.json`, `editablePlaylists-folder.json`, `extendp.json`, `extendp-empty.json`
    (or a note that none is an empty list);
  - requests: `curate-request.json`, `uncurate-request.json`, `remove-rows-request.json`, `add-request.json`,
    `extendp-request.json`.
- Modify: `docs/spotify-adapter-notes.md` (new section "Playlists (date)"), `config.js` (`probePostAddresses` if the
  suggestions host isn't spclient).

**Interfaces:**
- Consumes: Task 1; `trace-api`, `probe`, `clear-dumps`.
- Produces: the fixtures; the notes; the values Tasks 3–4 put in `config.js`:
  - the editable-list op, its variables and features;
  - where the tick (`curates`) and the folder/pseudo-playlist types sit in its answer, and its paging;
  - the request the "Save in"/"Add to playlist" ticks send (by song: `applyCurations`, V2, `curateItems`, or
    `addToPlaylist`/`removeFromPlaylist`);
  - the row-removal request; the add request and its `newPosition` shape;
  - the suggestions address and body, and the answer's fields;
  - fallback hashes.

- [ ] **Step 1: Ask Niko** for ten minutes and his OK to change **only a throwaway playlist he makes now** (e.g.
  "DSF test", with three or four songs).
  - Run `trace-api`, then Home → ··· → Debug → Show web player.
  - **The sheet:** on a playing song, open its "Add to playlist" / "Save in" list. Tick the throwaway playlist, then
    untick it.
  - **Inside the throwaway playlist:**
    - remove one song with its ··· menu;
    - scroll to Recommended songs and add one;
    - press Refresh.
- [ ] **Step 2: Collect at once.**
  - Run `adb logcat -d -s DSF > logs/trace-m3b.txt`.
  - Run `adb pull /sdcard/Android/data/io.github.nike442.despotifuck/files/dumps logs/api-dumps-m3b`.
  - Then `clear-dumps`.
- [ ] **Step 3: Probe** with values from the recorded requests.
  - `probe editablePlaylists` with the recorded variables, once with `uris: [a song in the throwaway playlist]`.
  - The same again with `uris: []`. Record whether Spotify accepts that.
  - `probe editablePlaylists` with a `folderUri`, only if the answer has folders.
  - `probe-post sugg spclient:/extendp/ <recorded body>`, then again with the first answer's ids as `trackSkipIDs`.
- [ ] **Step 4: Write the notes section:** each request above (op, variables, which ids it needs), the tick field,
  folders, paging, the pseudo-playlists (Liked Songs, Your Episodes), whether untick removes every copy, the
  `newPosition` shape and its `moveType`s (the bundle has `BEFORE_UID`, `AFTER_UID`, `BOTTOM_OF_PLAYLIST`,
  `TOP_OF_PLAYLIST`), the suggestions body and answer fields (cover, length, playable?), and any free-account limit.
- [ ] **Step 5: Write the synthetic fixtures.** Real structure, lists trimmed, every value replaced.
  - **`editablePlaylists.json`**, asked for `spotify:track:fixtureNow1`:
    - Liked Songs' pseudo-playlist;
    - `spotify:playlist:fixtureEd1` "Fixture Gym", cover `https://i.scdn.co/image/fixtureEd1`, holds the song;
    - `spotify:playlist:fixtureEd2` "Fixture Chill", no cover, doesn't hold it;
    - a folder `spotify:user:fixtureowner:folder:fixtureF1` "Fixture Folder";
    - total 4.
  - **`editablePlaylists-folder.json`:** `spotify:playlist:fixtureEd3` "Fixture Inside", doesn't hold it.
  - **`extendp.json`:**
    - `fixtureS1` "Fixture Suggestion 1" (artist "Fixture Artist", album "Fixture Album", cover
      `https://i.scdn.co/image/fixtureS1`, 180000 ms);
    - `fixtureS2` "Fixture Suggestion 2" (no cover, 181000 ms).
  - **Request bodies** use `$playlist`, `$uri`, `$uid`, `$beforeUid`, `$skip` and `$interactionId` where the real
    ones carry those values. Every other id is removed.
- [ ] **Step 6: Commit and push** notes and fixtures. JS tests: all pass.

If the editable list has no tick per song, rule per the spec (approach B as fallback) and record its cost. Approach
B: the sheet reads each editable playlist's songs (at most 10 playlists × 1000 songs) and keeps them for the
session. Task 6's state is unchanged; only `SpotifyLibrary.editablePlaylists` fills `holds` differently.

### Task 3: Playlist reads in the bridge

**Files:**
- Modify: `app/src/main/assets/dsf-ext/config.js`, `normalize.js`, `calls.js`
- Test: `tools/adapter-test/normalize.test.mjs`, `calls.test.mjs`

**Interfaces:**
- Consumes: Task 2's values and fixtures.
- Produces (JS):
  - **`playlists.editable {uri?, offset, limit, folder?}`** → `{v:1, offset, total, next, items:[…]}`.
    - Items are `{kind:"playlist", uri, name, imageUrl|null, holds:true|false|null}` or `{kind:"folder", uri, name}`.
    - `holds` is `null` when no `uri` was given.
    - Pseudo-playlists (Liked Songs, Your Episodes) are skipped without a report. Unknown types are reported by name.
    - `uri`, if given, must be a track uri. `folder`, if given, must match `^spotify:user:[^:]+:folder:[0-9A-Za-z]+$`.
      Otherwise `bad-args`.
    - If Task 2 found `uris: []` refused, a missing `uri` is a ruling: the plan's fallback is that the app passes
      the first song of the list it's asking about.
  - **`playlist.suggestions {playlist, skip}`** → `{v:1, tracks:[track…]}`.
    - Tracks are in the same shape as `playlist.tracks` items, with `uid:null` and `playable:true` unless the answer
      says otherwise.
    - `playlist` must pass `editableUri()` (below). `skip` is an array of at most `config.suggestionsSkipMax` (200)
      ids matching `^[0-9A-Za-z]{1,40}$`. Otherwise `bad-args`.
  - `config.suggestionsCount = 10`; `config.ops.editable`; `config.rest.suggestions` (address + body template);
    `config.editableFeatures` as recorded.
  - Helper `editableUri(u)`: true for `^spotify:playlist:[0-9A-Za-z]+$` other than `config.likedSongsUri`.

- [ ] **Step 1: Write the failing tests.**
  - `normalize.test.mjs`:
    - `editable_readsPlaylistsTicksAndFolders`: fixture → items fixtureEd1 holds true with cover, fixtureEd2 holds
      false with `imageUrl: null`, the folder, no Liked Songs; total 4.
    - `editable_withoutSong_holdsIsNull`.
    - `suggestions_readsTracks`: the two fixture tracks, uris `spotify:track:fixtureS1`/`S2`, the second with
      `imageUrl: null`.
  - `calls.test.mjs`:
    - `run_editable_sendsTheSongAndPage`: the recorded variables with `uris:["spotify:track:fixtureNow1"]`, offset,
      limit.
    - `run_editable_folder_sendsTheFolder`.
    - `run_editable_badArgs`: an album uri as `uri`, `folder:"x"`.
    - `run_suggestions_sendsPlaylistAndSkips`: the body has the playlist uri, `["fixtureS1"]` as the skip list, 10
      results.
    - `run_suggestions_refusesLikedSongsAndBadSkips`: `config.likedSongsUri`, an album uri, `skip:["a/b"]`, 201
      ids; nothing is fetched.
- [ ] **Step 2: Run** the JS tests. Expected: the new ones FAIL (unknown-fn / `normalize.editable` is not a
  function). Commit and push; CI red.
- [ ] **Step 3: Implement** the above (a POST REST helper next to `rest`, sharing its answer reading).
- [ ] **Step 4: Run** the JS tests: all pass. Push.

### Task 4: Playlist changes in the bridge

**Files:**
- Modify: `app/src/main/assets/dsf-ext/config.js`, `calls.js`
- Test: `tools/adapter-test/calls.test.mjs`

**Interfaces:**
- Consumes: Task 2's request fixtures; Task 3's `editableUri`.
- Produces (JS), each answering `{v:1}`:
  - `playlist.curate {playlist, uri, add}`: puts the song in the playlist or takes every copy out, by song. Uses the
    request the ticks sent in Task 2.
  - `playlist.remove {playlist, uid}`: removes one row. `uid` matches `^[0-9A-Za-z]{1,64}$`.
  - `playlist.add {playlist, uri, beforeUid?}`: adds the song before that row, or at the end when `beforeUid` is
    absent. Uses Task 2's `newPosition` shape.
  - Every change checks the answer as `track.like` does (errors next to data, or an `…Error` type is a refusal →
    `api-error`). It logs `diag: <fn> answer data=<names:types> errors=<n>`. Extract that check from `track.like`
    into one helper both use.
  - Bad playlist (`!editableUri`), song (not a track) or uid → `bad-args`, nothing fetched.

- [ ] **Step 1: Write the failing tests.**
  - `run_curate_add_sendsTheRecordedBody` and `run_curate_remove_sendsTheRecordedBody`: equal to the fixtures,
    filled with `spotify:playlist:fixtureEd1` and `spotify:track:fixtureNow1`.
  - `run_removeRow_sendsTheUid`.
  - `run_add_atTheEnd` and `run_add_beforeARow`: the `newPosition` from the fixture with the end move type, then
    the before-row move type with the uid.
  - `run_playlistChanges_refuseOtherUris`:
    - `spotify:album:x`, `config.likedSongsUri` and `spotify:playlist:a/b` as playlist;
    - `spotify:episode:x` as song;
    - `uid:"a b"`;
    - each gives `bad-args` and nothing is fetched.
  - `run_playlistChange_refusalInsideOk_isApiError`.
  - The existing `track.like` tests stay unchanged and pass.
- [ ] **Step 2: Run** the JS tests. Expected: the new ones FAIL (unknown-fn). Commit and push; CI red.
- [ ] **Step 3: Implement** the above.
- [ ] **Step 4: Run** the JS tests: all pass. Push.

### Task 5: The app's side of the bridge

**Files:**
- Modify: `app/src/main/java/.../spotify/Models.kt`, `SpotifyLibrary.kt`
- Test: `app/src/test/.../spotify/ModelsTest.kt`, `SpotifyLibraryTest.kt`

**Interfaces:**
- Consumes: Tasks 3–4's `"v":1` shapes and function names.
- Produces (Kotlin):
  - `data class EditablePlaylist(val uri: String, val name: String, val imageUrl: String?, val holds: Boolean?)`
  - `data class EditableEntry(val uri: String, val name: String, val imageUrl: String?, val folder: Boolean, val holds: Boolean?)`
  - `Models.editablePage(o: JSONObject): Page<EditableEntry>`; `Models.suggestions(o: JSONObject): List<TrackItem>`
    (reuses the track reader).
  - `SpotifyLibrary`:
    - `suspend fun editablePlaylists(songUri: String?): CallResult<List<EditablePlaylist>>`:
      - pages of `EDITABLE_PAGE = 50`;
      - each folder's playlists take the folder's place, in order, at most `FOLDER_DEPTH = 3` levels deep;
      - each folder is asked for once and each playlist uri is kept once;
      - the first failure is returned.
    - `suspend fun setInPlaylist(playlistUri: String, trackUri: String, inIt: Boolean): CallResult<Unit>` →
      `playlist.curate`
    - `suspend fun removeFromPlaylist(playlistUri: String, uid: String): CallResult<Unit>` → `playlist.remove`
    - `suspend fun addToPlaylist(playlistUri: String, trackUri: String, beforeUid: String? = null): CallResult<Unit>`
      → `playlist.add`
    - `suspend fun suggestions(playlistUri: String, skipIds: List<String>): CallResult<List<TrackItem>>` →
      `playlist.suggestions`

- [ ] **Step 1: Write the failing tests.**
  - `ModelsTest`: `editablePage_readsPlaylistsAndFolders`, `suggestions_readsTracks` (synthetic `"v":1` JSON).
  - `SpotifyLibraryTest`:
    - `editablePlaylists_flattensFoldersOnce`: a top page with Ed1, folder F1 and Ed2, where F1 holds Ed3 and F1
      again. Result Ed1, Ed3, Ed2; F1 asked for once.
    - `editablePlaylists_pagesToTheEnd`: 120 items over three pages.
    - `editablePlaylists_sendsTheSong`.
    - `changes_sendTheirArgs`: curate, remove, add with and without `beforeUid` (absent, not null).
    - `suggestions_sendsSkips`.
- [ ] **Step 2: Push**; CI red (unresolved `editablePlaylists`).
- [ ] **Step 3: Implement** the above. **Step 4:** push, CI green.

### Task 6: The sheet's logic, Undo and the recently-used order

**Files:**
- Create: `app/src/main/java/.../ui/playlists/PlaylistEdit.kt`, `RecentPlaylists.kt`, `AddSheetState.kt`
- Test: `app/src/test/.../ui/playlists/PlaylistEditTest.kt`, `RecentPlaylistsTest.kt`, `AddSheetStateTest.kt`

**Interfaces:**
- Consumes: Task 5.
- Produces:
  - **`PlaylistEdit`** (in `PlaylistEdit.kt`):
    ```kotlin
    sealed interface PlaylistEdit {
        val song: String
        /** The playlist it changes; null for Liked Songs. */
        val playlist: String?
        data class InPlaylist(override val playlist: String, override val song: String, val add: Boolean) : PlaylistEdit
        data class RemoveRow(override val playlist: String, override val song: String, val uid: String, val beforeUid: String?) : PlaylistEdit
        data class AddAt(override val playlist: String, override val song: String, val beforeUid: String?) : PlaylistEdit
        data class Liked(override val song: String, val liked: Boolean) : PlaylistEdit { override val playlist: String? get() = null }
    }
    ```
    - `fun PlaylistEdit.undo(): PlaylistEdit` maps:
      - `InPlaylist(add)` → `InPlaylist(!add)`;
      - `RemoveRow` → `AddAt(playlist, song, beforeUid)`;
      - `AddAt` → `InPlaylist(playlist, song, add = false)`;
      - `Liked(l)` → `Liked(!l)`.
    - `fun PlaylistEdit.message(playlistName: String?): String` gives "Added to <name>", "Removed from <name>",
      "Removed from Liked Songs" or "Added to Liked Songs". Without a name it says "playlist".
    - `suspend fun SpotifyLibrary.apply(e: PlaylistEdit): CallResult<Unit>` calls the Task 5 function for each kind;
      `Liked` uses `setLiked`.
  - **`object RecentPlaylists`:** `const val MAX = 20`.
    - `fun used(recent: List<String>, uri: String): List<String>`: the uri moves to the front, no duplicates, at most
      `MAX`.
    - `fun order(all: List<EditablePlaylist>, recent: List<String>): List<EditablePlaylist>`: recent ones first,
      newest first, then the rest in Spotify's order. Uris no longer in `all` are ignored.
  - **`data class SongRef(val uri: String, val title: String, val artist: String, val imageUrl: String?)`**
  - **`data class AddSheetState(val song: SongRef, val rows: List<EditablePlaylist>? = null, val busy: Set<String> = emptySet(), val error: String? = null, val message: String? = null)`**:
    - `fun loaded(list: List<EditablePlaylist>, recent: List<String>): AddSheetState`: rows are ordered with
      `RecentPlaylists.order`. A busy row keeps the tick it shows now.
    - `fun loadFailed(error: String): AddSheetState`
    - `fun tap(playlist: String): Pair<AddSheetState, PlaylistEdit.InPlaylist?>`:
      - flips that row's tick at once and marks it busy;
      - the edit is for `song.uri` (the song the sheet opened for);
      - no edit while loading, for a busy row, or for an unknown uri.
    - `fun done(edit: PlaylistEdit.InPlaylist, result: CallResult<Unit>): Pair<AddSheetState, Boolean>`. The second
      value is `true` when the sheet must ask Spotify for the list again.
      - Ok: clears busy.
      - `timeout`: clears busy, asks again.
      - Other failures: flip back, clear busy, and set `message` to "Couldn't add to <name>" / "Couldn't remove
        from <name>".
    - `fun undone(edit: PlaylistEdit): AddSheetState`: an Undo made while the sheet is open sets that playlist's tick
      back to what it was before `edit` (`InPlaylist`: `!add`; `AddAt`: false; `RemoveRow`: true), if
      `edit.song == song.uri`.
    - `fun messageShown(): AddSheetState`

- [ ] **Step 1: Write the failing tests.**
  - `PlaylistEditTest`: `undo_ofEachKind`, `message_namesThePlaylist`, `message_withoutName`, `apply_callsTheRightFunction`
    (fake `Caller`: fn names and args).
  - `RecentPlaylistsTest`: `used_movesToFrontWithoutDuplicates`, `used_keepsAtMostTwenty`, `order_recentFirstThenSpotifysOrder`,
    `order_ignoresGonePlaylists`.
  - `AddSheetStateTest`:
    - `loading_showsNoTicks` (`rows == null`, `tap` gives null);
    - `tap_flipsAtOnceAndMarksBusy`;
    - `tap_actsOnTheSongItOpenedFor`;
    - `tap_whileBusy_isIgnored`;
    - `done_ok_clearsBusy`;
    - `done_refused_rollsBackAndSaysSo`;
    - `done_timeout_asksAgain`;
    - `loaded_whileBusy_keepsTheShownTick`;
    - `loaded_ordersRecentFirst`;
    - `undone_flipsTheTickBack`;
    - `undone_otherSong_changesNothing`.
- [ ] **Step 2: Push**; CI red (unresolved references).
- [ ] **Step 3: Implement** the above. **Step 4:** push, CI green.

### Task 7: List editing logic: the pager, the menu and the suggestions

**Files:**
- Modify: `app/src/main/java/.../ui/TrackPager.kt`
- Create: `app/src/main/java/.../ui/playlists/SongMenu.kt`, `Suggestions.kt`
- Test: `app/src/test/.../ui/TrackPagerTest.kt`, `ui/playlists/SongMenuTest.kt`, `SuggestionsTest.kt`

**Interfaces:**
- Consumes: Task 5's `TrackItem`.
- Produces:
  - **`TrackPager` edits.** These keep `nextOffset()` right, because Spotify's list shifts too.
    - `fun without(index: Int): TrackPager`: drops the row; `loadedUpTo` and `total` go down by 1.
    - `fun inserted(item: TrackItem, at: Int): TrackPager`: `at` is clamped; both go up by 1.
    - `fun appended(item: TrackItem): TrackPager`: when all is loaded, adds at the end; otherwise only `total` goes
      up by 1.
  - **`SongMenu.kt`:**
    - `enum class ListKind { Playlist, Liked, Album, Artist, Search, Suggestions }`
    - `enum class MenuItem { AddToPlaylist, RemoveFromPlaylist, RemoveFromLiked, GoToArtist, GoToAlbum }`
    - `fun menuItems(kind: ListKind, editable: Boolean): List<MenuItem>`. Always in this order:
      - Playlist + editable: Add, RemoveFromPlaylist, Artist, Album;
      - Playlist, not editable: Add, Artist, Album;
      - Liked: Add, RemoveFromLiked, Artist, Album;
      - Album: Add, Artist;
      - Artist, Search, Suggestions: Add, Artist, Album.
    - `fun removalFor(playlist: String, track: TrackItem, next: TrackItem?): PlaylistEdit`:
      - `RemoveRow(playlist, track.uri, track.uid, next?.uid)` when the row has a uid;
      - else `InPlaylist(playlist, track.uri, add = false)`.
  - **`data class Suggestions(val tracks: List<TrackItem>? = null, val shown: List<String> = emptyList(), val failed: Boolean = false, val busy: Set<String> = emptySet())`**:
    - `fun loaded(list: List<TrackItem>): Suggestions`: their ids are added to `shown`, at most `SHOWN_MAX = 200`
      (oldest dropped).
    - `fun loadFailed()`.
    - `val skipIds: List<String>`: equals `shown`.
    - `fun adding(uri: String): Suggestions?`: null when busy.
    - `fun added(uri: String)`: leaves `tracks`.
    - `fun addFailed(uri: String)`.
    - `val visible: Boolean`: some tracks, or failed.

- [ ] **Step 1: Write the failing tests.**
  - `TrackPagerTest`:
    - `without_shiftsTheNextOffsetBack`: 100 of 250 loaded, `without(5)` → 99 items, `nextOffset() == 99`, total 249;
    - `inserted_putsTheRowBack`: same index; `nextOffset()` back to 100;
    - `appended_whenAllLoaded_addsAtTheEnd`;
    - `appended_whenMoreToLoad_onlyCounts`.
  - `SongMenuTest`:
    - `menuItems_eachKind`: all six kinds, the editable playlist and the other one;
    - `removalFor_rowWithUid_removesThatRowAndKnowsTheNext`;
    - `removalFor_rowWithoutUid_removesBySong`;
    - `removalFor_lastRow_hasNoNext`.
  - `SuggestionsTest`:
    - `loaded_remembersShownIds`;
    - `refresh_skipsEverySongShownSoFar`;
    - `shown_keepsAtMost200`;
    - `added_leavesTheSuggestions`;
    - `adding_whileBusy_isNull`;
    - `empty_isHidden_failed_isVisible`.
- [ ] **Step 2: Push**; CI red. **Step 3: Implement.** **Step 4:** push, CI green.

### Task 8: "+" on Now Playing, the sheet and Undo

**Files:**
- Create: `app/src/main/java/.../ui/playlists/PlaylistEdits.kt`, `AddToPlaylistSheet.kt`
- Modify: `ui/AppShell.kt`, `ui/nowplaying/NowPlayingScreen.kt` (and `NpIcons.kt` if `Add` is drawn there)

**Interfaces:**
- Consumes: Tasks 5–6.
- Produces:
  - **`class PlaylistEdits(library: SpotifyLibrary, scope: CoroutineScope, snackbar: SnackbarHostState, prefs: SharedPreferences)`**:
    - `val recent: StateFlow<List<String>>`, read from and written to `"dsf-playlists"`/`"recent"`
      (newline-joined).
    - `val changed: StateFlow<Map<String, Int>>`: a revision per playlist uri.
    - `val undone: SharedFlow<PlaylistEdit>`: the edit that Undo reversed (the original, not the inverse).
    - `fun run(e: PlaylistEdit, playlistName: String?, fromList: String?, onDone: (CallResult<Unit>) -> Unit = {})`:
      1. Applies the edit (one at a time per song + playlist, in order).
      2. On Ok:
         - records the playlist in `recent` (when the edit has one);
         - bumps `changed[playlist]` (when the edit has one) unless `fromList == playlist`;
         - replaces any current snackbar with `e.message(name)` · "Undo" (`SnackbarDuration.Short`, 4 s).
      3. Undo applies `e.undo()` and emits `e` on `undone`. It always bumps `changed[playlist]`. If Undo fails, it
         shows the failure in plain words.
      4. `onDone(result)` always runs, so callers can roll back.
  - **`@Composable fun AddToPlaylistSheet(song: SongRef, library: SpotifyLibrary, edits: PlaylistEdits, onDismiss: () -> Unit)`**:
    - A `ModalBottomSheet`: "Add to playlist" with [Done], the song's cover, title and artist, then the rows (cover,
      name, `Icons.Filled.Check` when `holds`).
    - It loads `editablePlaylists(song.uri)` when it opens, and again when `done` says to ask again.
    - Shows a spinner while loading, and ErrorBox with Retry on failure. A busy row shows a small spinner.
    - Each tap goes through `edits.run(edit, name, fromList = null)`, whose `onDone` feeds `done`.
    - It shows its `message` as a Toast.
    - It collects `edits.undone` and applies `undone`.
    - Done, Back and swipe-down close it.
  - **AppShell:**
    - creates one `PlaylistEdits`;
    - adds a `SnackbarHost` above the mini-player, and over Now Playing when it is open;
    - keeps `editable: LoadState<List<EditablePlaylist>>`, loaded once per login with `editablePlaylists(null)`;
    - keeps `sheetFor: SongRef?` and draws `AddToPlaylistSheet` over everything when it is set.
  - **NowPlayingScreen:**
    - a new parameter `onAddToPlaylist: (SongRef) -> Unit`;
    - `Heading.lyricsButton` is renamed `songButtons`;
    - when it is true, a `GlassButton(Add, "Add to playlist")` sits left of the lyrics button. So "+" is hidden
      during ads and for unconfirmed songs.
    - The tap passes the `SongRef` of the song shown at that moment.

- [ ] **Step 1:** Build the above. It is wiring on top of Task 6's tested logic; the project has no Compose test
  harness (as M3). Rule in the ledger anything the brief leaves open.
- [ ] **Step 2:** Push; CI green (all existing tests pass). Install.
- [ ] **Step 3: Look**, only with Niko's OK to drive the screen, without changing anything. On Now Playing with a
  song playing, open "+", screenshot
  (`shots/m3b-sheet.png`), close it. Change nothing in this step: changes are Niko's in Task 10.

### Task 9: The long-press menu and Recommended songs

**Files:**
- Create: `app/src/main/java/.../ui/playlists/SongMenuSheet.kt`, `SuggestionsSection.kt`
- Modify: `ui/TrackRow.kt`, `ui/TrackListScreen.kt`, `ui/SearchScreen.kt`, `ui/ArtistScreen.kt`, `ui/AppShell.kt`

**Interfaces:**
- Consumes: Tasks 5–8.
- Produces:
  - **`TrackRow(track, onClick, onLongClick: (() -> Unit)? = null)`** uses `combinedClickable`. A long press works
    on unplayable rows too, so a gone song can still be removed.
  - **`@Composable fun SongMenuSheet(track: TrackItem, items: List<MenuItem>, library: SpotifyLibrary, onPick: (MenuItem, TrackInfo?) -> Unit, onDismiss: () -> Unit)`**:
    - The track's cover, title and artist, then the items.
    - It loads `trackInfo(track.uri)` for the links. Artist and Album are disabled until it arrives, and hidden if
      it fails.
    - With several artists, "Go to artist" opens a list of them in the same sheet.
  - **Wiring:**
    - AppShell passes each list screen `edits`, `editable`, `onAddToPlaylist(SongRef)` and
      `onOpen(Route.Artist|Route.Album)`.
    - **Playlist and Liked screen** (`TrackListScreen`):
      - Gains `kind: ListKind` and `playlistUri: String?` (null for albums and Liked).
      - `editable` = the uri is in the editable list.
      - **Remove from this playlist:** `pager = pager.without(i)`, then
        `edits.run(removalFor(uri, t, pager.items.getOrNull(i)), name, fromList = uri)`; on failure,
        `pager.inserted(t, i)` with a Toast.
      - **Remove from Liked Songs:** `pager.without(i)`, then `edits.run(Liked(t.uri, false), null, fromList = null)`.
      - **A `timeout`** on any change made in the list reloads the list from Spotify (the pager resets) instead of
        guessing whether it went through. Other failures put the row back with a Toast.
      - **Undo**, via `edits.undone` for this list's removals (the screen keeps each removed row and its index):
        - a row removal comes back at its index with `uid = null`;
        - a Liked removal comes back at index 0.
      - Its pager resets when `edits.changed[playlistUri]` goes up.
    - **Album, Search, Artist:** the menu with their kind. Add to playlist goes through the same sheet as "+".
  - **`@Composable fun SuggestionsSection(playlistUri: String, library: SpotifyLibrary, edits: PlaylistEdits, onAdded: (TrackItem) -> Unit)`**:
    - Shown in `TrackListScreen` only for an editable playlist, after the last song, once `nextOffset() == null`.
    - It asks for suggestions when the screen opens, and again on Refresh with `skipIds`.
    - Layout: "Recommended songs" / "Based on what's in this playlist", rows with an ⊕ (`Icons.Filled.Add`), then
      [Refresh].
    - ⊕ → `edits.run(AddAt(uri, t.uri, null), name, fromList = uri)`. On Ok it calls `added` and
      `onAdded(t.copy(uid = null))`, and the screen does `pager.appended`.
    - Undo of a ⊕ removes that row from the list.
    - Tapping a row plays it: `library.playSong`. Long-pressing it opens the menu with `ListKind.Suggestions`.
    - If Spotify sends none, the section is hidden. On failure it shows "Couldn't load suggestions" with Retry.
    - It doesn't appear under Liked Songs, albums, or playlists Niko can't change.

- [ ] **Step 1:** Build the above (wiring on Task 7's tested logic). Rule in the ledger anything left open.
- [ ] **Step 2:** Push; CI green. Install.
- [ ] **Step 3: Look**, only with Niko's OK to drive the screen, without changing anything. Long-press a song in
  search, screenshot the menu
  (`shots/m3b-menu.png`), close it. Open one of Niko's playlists, scroll to the end, screenshot
  (`shots/m3b-suggestions.png`). Tap nothing that changes a playlist.

### Task 10: Phone check with Niko, then the docs

**Files:**
- Create: `docs/spike/M3b-checklist.md`
- Modify: `docs/spotify-adapter-notes.md`, `CLAUDE.md` (Status, Where things are, Open), `README.md` (plans line)

- [ ] **Step 1: Write the checklist**, in plain words, as M3's. Every change happens on the throwaway playlist
  unless the row says otherwise.
  - P1 "+" shows the ticks right (the throwaway playlist is ticked for a song in it).
  - P2 Tap an unticked playlist: added, message with Undo; it shows in the playlist.
  - P3 Tap a ticked one: removed; Undo puts it back.
  - P4 Let the song change with the sheet open, then tap: the change goes to the first song.
  - P5 The playlist used last is at the top next time.
  - P6 Long-press a song in the throwaway playlist → Remove: the row goes. Undo puts it back in its spot (check in
    Show web player).
  - P7 Liked Songs → long-press a song he picks → Remove from Liked Songs. Undo puts it back at the top.
  - P8 Go to artist / Go to album from a playlist, search and an artist page.
  - P9 Recommended songs under the throwaway playlist: tap plays; ⊕ adds (the song joins the list); Refresh gives
    new ones.
  - P10 No Recommended songs under Liked Songs, albums, or someone else's playlist; no Remove there.
  - P11 During an ad, no "+".
  - P12 The watch, earbuds, notification and Now Bar still work.
- [ ] **Step 2: Ask Niko** for his OK, then send the checklist (SendUserFile). After his run, pull
  `adb logcat -d -s DSF > logs/dsf-m3b-checklist.txt` at once, and fix each failure test-first.
- [ ] **Step 3: Docs.**
  - The notes' "Playlists" section gets what the phone check taught.
  - `CLAUDE.md`: M3b done with its checklist result; the new files in "Where things are"; next is M4.
  - README: the M3b plan with its date.
  - Commit and push.

## After M3b

M4 (Home, History, Settings), M5 (On this device) and M6 (Polish) stay as outlined at the end of the M1 plan. Still
wished for: "see all songs" for a search.
