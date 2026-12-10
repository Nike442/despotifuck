# DeSpotiFUCK M3: Now Playing Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**For Niko, in plain words:** this builds the Melo-style Now Playing screen. Tap the mini-player (or the
notification, the Now Bar or the status-bar chip) and it opens: the song's picture edge to edge (Spotify's moving
video when the song has one), title, artist, the current lyric line, a seek bar you can drag, ⏮ ⏯ ⏭, and the
shuffle | repeat | ♡ pill. The lyric line opens full lyrics that follow the song; the queue button shows what's next;
··· shows the song's album and artist and opens their pages. A new song rolls in with a wave. As in M1 and M2, the
app first has to learn how the web player does these things: Task 2 needs about ten minutes of you tapping in the
web player, including liking one song and unliking it again.

Choices I made that you might want differently:
- The wave sweeps **up from the bottom** of the picture, like water running up the beach. Easy to change after you
  see it.
- Full lyrics open **over the whole screen**; scrolling them by hand pauses the following for 5 seconds.
- The queue says "**N songs** lined up" (the app says "songs" everywhere else).
- Lyrics from the free lyrics site (LRCLIB) say so in small print at the bottom of full lyrics.

**Goal:** The Now Playing screen of the M3 design, on M1/M2's bridge, without disturbing playback, the watch or ads.

**Architecture:** As M1/M2. The extension (`assets/dsf-ext/`) learns the current song's exact id from the page's own
outgoing requests and pushes it to the app; it gains player calls (state, seek, shuffle, repeat) and song calls
(info, liked, like/unlike, moving video, lyrics). Kotlin gains models and library calls for them, a pure lyrics
module (LRC parser, LRCLIB, the choice between sources), a pure Now Playing state that only ever shows the playing
song's details, and the screen with its sheets, the muted video and the wave.

**Tech Stack:** as M2 (Kotlin, Compose Material 3, GeckoView + its WebExtension, coroutines, Coil 3, `org.json`,
JUnit 4, `node --test`). **No new libraries:** the video uses Android's own `MediaPlayer` on a `TextureView`; LRCLIB
uses `HttpURLConnection`.

**Spec:** `docs/superpowers/specs/2026-12-09-m3-now-playing-design.md` (approved by Niko 2026-12-09). Also read
`CLAUDE.md`, `docs/spotify-adapter-notes.md` and the M2 plan `docs/superpowers/plans/2026-12-09-m2-search.md`.

**Scope note:** M3 only. "+" (add to playlist), the long-press menu, queue reordering and "add songs" are M3b.
Connect device, download, radio, pin, share, the sleep timer and the audio-format line are not planned.

## Global Constraints

- applicationId `io.github.nike442.despotifuck`; app name exactly `DeSpotiFUCK`; Galaxy S23+ only (arm64).
- Never use a Media3 `MediaSession`. **`SystemMediaSession`'s actions and hand-built card stay exactly as they are**
  (play, pause, previous, next); only the notification's and chip's tap target change (Task 7).
- **All Spotify knowledge lives in `app/src/main/assets/dsf-ext/`** (operations, variables, hashes, URLs, command
  bodies, answer paths). Kotlin only parses `"v":1`. LRCLIB is not Spotify: it lives in Kotlin (`lyrics/`).
- Never block `adstudio-assets.scdn.co` or the core hosts (`open.spotify.com`, `*.spotifycdn.com`,
  `api-partner.spotify.com`, `*spclient*.spotify.com`, `*.scdn.co`).
- **No personal data in the DSF log from new code:** no tokens, names, titles, song/artist/album ids, lyrics text,
  video URLs. Only function names, counts, timings and error codes.
- **The only change to Niko's account is ♡** (`track.like`: add or remove one `spotify:track:` in Liked Songs, on his
  tap). The bridge refuses any other uri. Tried on the phone only with Niko's OK, on a song he picks.
- **LRCLIB** (`https://lrclib.net/api/get`) gets only title, first artist, album and length; only when Spotify has no
  timed lyrics for the song (or first, if Task 2 finds a free-account lyrics limit); never logged.
- **No timed polling.** The player state is asked for only when Now Playing opens, when the queue opens, after our
  own shuffle/repeat taps, and on each song change while Now Playing is on screen. Nothing on the screen runs while
  it isn't visible (position ticker, video, loads).
- The moving video is **muted, never requests audio focus**, plays only while Now Playing is visible and the app is
  in the foreground, and is released when it closes.
- Raw API dumps stay on the phone and in `logs/` (git-ignored). Fixtures are synthetic (`fixture…` values).
- Builds run only in GitHub Actions; push the failing test first, then the code. JS tests locally:
  `"/c/Program Files/nodejs/node.exe" --test "tools/adapter-test/*.test.mjs"` (Git Bash). CI runs JS before Kotlin.
- CLAUDE.md phone rules apply: `adb install -r` only, never clear data, taps only when Niko asks, anything that starts
  music or changes his account only with his OK.
- Reuse what exists: `SpotifyLibrary.get`'s retry, `retryWhileStarting`, `ErrorText`, `TrackRow`, `Cover`, `Spinner`,
  `formatDuration`, `play.shuffleBody`, `hashes.find`, M1's `track()`/`pickImage` readers.
- Look: "The look" in the spec. Theme values from `ui/theme/DsfTheme.kt`; seek bar played part a horizontal gradient
  `#FF3B5C → #FF7AA8`; glassy buttons white at 15% on the blurred picture; active pill segment white with a dark
  icon. No Spotify green, logo or wordmark.

## Review Focus

1. **The song changes while Now Playing is open and answers arrive late:** lyrics, ♡, video and details of the old
   song never show for the new one. Tests `withLyrics_dropsAnAnswerForAnOlderSong`,
   `withLiked_dropsAnAnswerForAnOlderSong`, `withVideo_dropsAnAnswerForAnOlderSong`,
   `song_newUri_clearsTheOldSongsDetails` (Task 7).
2. **An ad plays:** no ♡, lyrics or video, and a ♡ tap can't like the song that played before the ad. Tests
   `ad_hidesSongDetails`, `likeTapped_duringAnAd_doesNothing` (Task 7); `observe_nonTrackUri_ignored` (Task 3).
3. **♡ tapped twice fast, refused by Spotify, or the song changes mid-request:** the heart ends right and says so when
   it fails. Tests `likeTapped_whileBusy_isIgnored`, `likeDone_failed_rollsBackAndSaysSo`,
   `likeDone_forAnOlderSong_leavesTheNewSongAlone` (Task 7); `run_like_refusesNonTrackUris` (Task 4).
4. **Odd lyrics:** none anywhere, untimed only, instrumental, LRCLIB down, two times on one line, blank lines: the
   right fallback, never a crash. Tests in `LrcTest`, `LrcLibTest`, `LyricsLoaderTest` (Task 6).
5. **Seeking at the edges:** past the end, unknown length (0), a seek answered late: clamped, bar disabled, no jump
   back. Tests `target_clampsToTheEnd`, `target_unknownDuration_isZero`, `shown_holdsTheTargetUntilReported`,
   `shown_dropsTheHoldAfterTwoSeconds` (Task 7).

---

### Task 1: Discovery tools (GET probe, every op timed)

**Files:**
- Modify: `app/src/main/assets/dsf-ext/calls.js`, `background.js`, `app/src/main/java/io/github/nike442/despotifuck/engine/DebugCommand.kt`, `engine/PlaybackService.kt` (`runDebug`)
- Test: `tools/adapter-test/calls.test.mjs`, `app/src/test/java/io/github/nike442/despotifuck/engine/DebugCommandTest.kt`

**Interfaces:**
- Produces (JS): calls.js's `post` becomes `request(method, what, url, body?)` (same 401 wait-and-retry) with `post`
  and `get(what, url)` on top; `calls.create(deps).probeGet(url): Promise<{ok:true, body}|{ok:false, error}>`: GET with
  the page's session headers; `url` must start with `https://api.spotify.com/` or `spclient:/` (replaced by
  `session.spclient()`), anything else is `{ok:false, error:"not-allowed"}` with nothing fetched.
- Produces (Kotlin): `DebugCommand.ProbeGet(name: String, url: String)`, parsed from `"probe-get <name> <url>"`,
  `name` matching `[A-Za-z0-9_-]{1,40}`, else `null`. Port message `{cmd:"probe-get", name, url}` → dump
  `<name>.response`, or log `probe-get <name> failed: <error>`.

- [ ] **Step 1: Write the failing tests.** In `calls.test.mjs`: `probeGet_webApi_sendsSessionHeaders` (fetch gets
  method GET, the URL unchanged, the session's `authorization`; result `{ok:true, body}` with the answer text);
  `probeGet_spclientPrefix_usesTheSessionsOrigin` (`"spclient:/color-lyrics/v2/track/x"` → fetch URL is the fake
  session's spclient origin + `/color-lyrics/v2/track/x`); `probeGet_otherHosts_refusedWithoutFetching`
  (`https://example.com/x`, `http://api.spotify.com/x`, `https://api.spotify.com.evil.example/x`);
  `probeGet_http404_reportsStatus` (`{ok:false, error:"http-404"}`). In `DebugCommandTest`: `parse_probeGet`,
  `parse_probeGet_badName_isNull` (`"probe-get a/b https://api.spotify.com/v1/me"`), `parse_probeGet_missingUrl_isNull`.
- [ ] **Step 2: Run** the JS tests. Expected: the four new ones FAIL (`probeGet` is not a function). Commit and push;
  CI is red (its JS step fails first; `DebugCommand.ProbeGet` is also unresolved).
- [ ] **Step 3: Implement** the above. In `background.js`'s API trace, also log `trace-api: op <name>` for **every**
  pathfinder request (name only), so song-change signals can be timed against `now playing:` lines.
- [ ] **Step 4: Run** the JS tests (all pass), push, CI green. Install (`adb install -r`).

### Task 2: Discovery — record Now Playing traffic (needs Niko, ~10 minutes)

**Files:**
- Create (synthetic) in `tools/adapter-test/fixtures/`: `player-state.json`, `player-state-empty.json` (or a note that
  nothing-playing is an empty answer), `player-queue.json`, `getTrack.json`, `areEntitiesInLibrary.json`,
  `canvas.json`, `canvas-none.json`, `lyrics-synced.json`, `lyrics-unsynced.json`, `seek-command.json`,
  `repeat-command.json`, `like-request.json`, `unlike-request.json`, `song-signal-request.json`
- Modify: `docs/spotify-adapter-notes.md` (new section "Now Playing (date)")

**Interfaces:**
- Consumes: Task 1's tools; M1/M2's `trace-api`, `probe`, `clear-dumps`.
- Produces: the fixtures; the notes; the values Tasks 3–4 put in `config.js`: the song-signal op(s) and variable, the
  player-state and queue URLs, the seek and repeat command bodies, the like/unlike mutation names and variables, the
  lyrics URL template, the canvas answer path, fallback hashes; whether free accounts have a lyrics limit
  (`LyricsLoader.SPOTIFY_FIRST`, Task 6).

- [ ] **Step 1: Ask Niko** for ten minutes and his OK to like one song he picks in the web player and then unlike it
  (the only account change). Run `trace-api`. Niko opens Home → ··· → Debug → Show web player and, in the page: lets a
  song play, presses ⏭; drags the seek bar; turns shuffle on, then off; sets repeat to all, one, off; opens the queue;
  opens lyrics (and says if the page shows any limit message); on his song, ♡ then ♡ again. Then he goes Back (page
  hidden) and presses ⏭ on the mini-player twice; locks the phone, presses ⏭ on the lock screen once, unlocks.
- [ ] **Step 2: Collect at once:** `adb logcat -d -s DSF > logs/trace-m3.txt`,
  `adb pull /sdcard/Android/data/io.github.nike442.despotifuck/files/dumps logs/api-dumps-m3`, then `clear-dumps`.
- [ ] **Step 3: Probe** with ids from the recorded requests: `probe getTrack`, `probe canvas` (a song with a moving
  video and one without), `probe areEntitiesInLibrary`; `probe-get player https://api.spotify.com/v1/me/player`,
  `probe-get queue https://api.spotify.com/v1/me/player/queue`; the lyrics request the page sent, as
  `probe-get lyrics spclient:/color-lyrics/v2/track/<id>…` (a song with timed lyrics, then one without). If the Web
  API refuses (401/403/429), try the GET reads the trace shows the page making on its spclient host and record the
  outcome. If none gives the player state, rule per the spec's fallback (a small in-page listener that only reads
  Spotify's player messages) and record the ruling and its cost.
- [ ] **Step 4: Write the notes section:** the song signal (which op(s) the page sends for each new song, which
  variable holds the uri, whether it also fires with the page hidden and the screen off, whether it comes before or
  after Gecko's `now playing:` line, and whether it's ever sent for a song that isn't playing yet, e.g. prefetching
  the next); the player-state and queue sources (fields, queue length cap, context fields); the seek, shuffle and
  repeat bodies (is shuffle M1's `shuffleBody`?); the like/unlike mutations; the lyrics URL, answer shape
  (`syncType`, lines, times as strings?), the answer when there are none, any free-account limit; the canvas path
  and video host (check `rules.txt` doesn't block it).
- [ ] **Step 5: Write the synthetic fixtures.** Real structure, lists trimmed, every value replaced:
  - player state: playing `spotify:track:fixtureNow1`, shuffle on, repeat all, context `spotify:playlist:fixtureP1`.
  - queue: `spotify:track:fixtureQ1` "Fixture Next 1" (artist "Fixture Artist", album "Fixture Album", cover
    `https://i.scdn.co/image/fixtureAl1`, 200000 ms) and `spotify:track:fixtureQ2` "Fixture Next 2" (no cover,
    201000 ms), then one `spotify:episode:fixtureE1`.
  - `getTrack.json`: fixtureNow1 "Fixture Now Song", artists `spotify:artist:fixtureAr1` "Fixture Artist" and
    `spotify:artist:fixtureAr2` "Fixture Artist Two", album `spotify:album:fixtureAl1` "Fixture Album", cover closest
    to 300 `https://i.scdn.co/image/fixtureAl1`, 215000 ms.
  - `areEntitiesInLibrary.json`: fixtureNow1 saved.
  - `canvas.json`: video `https://canvaz.scdn.co/upload/fixture.cnvs.mp4`; `canvas-none.json`: no canvas.
  - `lyrics-synced.json`: timed lines 1000 "Fixture line one", 4500 "Fixture line two", 9000 "" (a gap);
    `lyrics-unsynced.json`: "Fixture plain one", "Fixture plain two".
  - command and mutation bodies with `$ms`, `$repeatContext`/`$repeatTrack` (or what repeat uses), `$uri`,
    `$commandId` marked and every other id removed; `song-signal-request.json`: the signal request's body for
    `spotify:track:fixtureNow1`.
- [ ] **Step 6: Commit and push** notes and fixtures. JS tests: all pass.

If the song signal turns out unreliable (missing with the page hidden, or sent ahead for the next song), rule: the
screen takes the song id from `player.state` instead, re-asking once a second (at most 3 times) while its song's
title differs from Gecko's. Record the ruling; Task 3 then skips `nowtrack.js`.

### Task 3: Song signal and player controls in the bridge

**Files:**
- Create: `app/src/main/assets/dsf-ext/nowtrack.js`
- Modify: `config.js` (`nowTrack`, `rest.player`, `rest.queue`, `play.seekBody`, `play.repeatBody`), `normalize.js` (`playerState`), `calls.js`, `background.js`, `manifest.json` (script list)
- Test: `tools/adapter-test/nowtrack.test.mjs`, `calls.test.mjs`, `normalize.test.mjs`

**Interfaces:**
- Consumes: Task 1's `get`; Task 2's fixtures and notes; M1's `track()`, `command()`, `play.shuffleBody`.
- Produces:
  - `DsfNowTrack.create(config).observe(url: string, body: string): string|null`: the `spotify:track:` uri a
    configured op carries, when it differs from the last one returned; else `null`. `background.js` watches every
    pathfinder request (`requestBody`, not only during traces) and sends `{v:1, type:"track", uri}` on a non-null.
  - `player.state {}` → `{v:1, trackUri: string|null, shuffle: bool, repeat: "off"|"context"|"track",
    context: {uri, kind, name: string|null}|null, queue: Track[]}`; Track is M1's shape with `uid: null`; `kind` is
    one of `playlist`, `album`, `artist`, `liked`, `track`, `other`; `name` is `"Liked Songs"` for
    `config.likedSongsUri`, otherwise what the source gives, else `null`. Nothing playing → `trackUri: null`,
    `shuffle: false`, `repeat: "off"`, `context: null`, `queue: []`.
  - `player.seek {ms}`, `player.shuffle {on}`, `player.repeat {mode}` → `{v:1}`; bad args → `bad-args`, nothing sent.
  - `normalize.playerState(rawPlayer, rawQueue, likedSongsUri, report)`.

- [ ] **Step 1: Write the failing tests:**
  - `observe_signalRequest_givesTheTrack` (the fixture body → `"spotify:track:fixtureNow1"`),
    `observe_sameTrackTwice_givesNullTheSecondTime`, `observe_otherOps_ignored`, `observe_nonTrackUri_ignored`
    (episode, ad), `observe_badBody_isNull`
  - `playerState_readsTheFixtures` (trackUri, shuffle `true`, repeat `"context"`, context
    `{uri:"spotify:playlist:fixtureP1", kind:"playlist", name:null}`, queue = fixtureQ1 then fixtureQ2 with
    `imageUrl: null`), `playerState_skipsEpisodesAndReportsThem` (report called with the episode's kind),
    `playerState_likedSongsContext_isNamed`, `playerState_nothingPlaying_isEmpty`
  - `run_seek_sendsTheRecordedCommand` (body deep-equals `seek-command.json` with `ms` 61000 filled and any command
    id), `run_seek_negativeOrMissing_isBadArgs`, `run_shuffle_sendsSetOptions`, `run_repeat_eachModeSendsItsBody`
    (off, context, track), `run_repeat_unknownMode_isBadArgs`, `run_playerState_readsBothAnswers` (fake fetch
    serves the two fixtures by URL), `run_get_401_waitsForNewTokenThenRetries`
- [ ] **Step 2: Run** the JS tests. Expected: the new tests FAIL (no `nowtrack.js`, unknown fns, no
  `playerState`); the rest pass. Commit and push.
- [ ] **Step 3: Implement** with Task 2's values in `config.js`.
- [ ] **Step 4: Run** the JS tests (all pass). Commit and push; CI green.

### Task 4: Song details in the bridge

**Files:**
- Modify: `config.js` (ops `trackInfo`, `liked`, `like`, `unlike`, `canvas`; `rest.lyrics`; fallback hashes), `normalize.js`, `calls.js`
- Test: `tools/adapter-test/calls.test.mjs`, `normalize.test.mjs`

**Interfaces:**
- Consumes: Task 2's fixtures; Task 1's `get`; M1's `query()` (mutations go through it too), `pickImage`.
- Produces:
  - `track.info {uri}` → `{v:1, uri, title, artists: [{uri, name}], album: {uri, name}, imageUrl|null, durationMs}`
  - `track.liked {uri}` → `{v:1, liked: bool}`
  - `track.like {uri, liked}` → `{v:1}`: `liked` true adds, false removes; `uri` must start with `spotify:track:` and
    `liked` must be a boolean, else `bad-args` with nothing sent
  - `track.canvas {uri}` → `{v:1, videoUrl: string|null}` (only `https://` URLs; anything else is `null`)
  - `track.lyrics {uri, imageUrl?}` → `{v:1, synced: bool, lines: [{ms: int|null, text}]}`; none (http-404 or no
    lines) → `{v:1, synced: false, lines: []}`

- [ ] **Step 1: Write the failing tests:** `trackInfo_readsArtistsAndAlbum`, `liked_readsSaved`, `canvas_readsTheVideo`,
  `canvas_none_isNull`, `canvas_notHttps_isNull`, `lyrics_synced_readsTimes` (1000/4500/9000, the gap kept as `""`),
  `lyrics_unsynced_hasNoTimes`; `run_like_sendsAddWithTheUri` (body deep-equals `like-request.json` filled),
  `run_unlike_sendsRemove`, `run_like_refusesNonTrackUris` (`spotify:album:x`, `spotify:playlist:x`, `""` → `bad-args`,
  fetch never called), `run_like_needsABoolean`, `run_lyrics_404_isEmpty`, `run_lyrics_fillsIdAndImage`
  (the fetched URL carries the track id and the encoded image URL, when the template uses them).
- [ ] **Step 2: Run** the JS tests. Expected: the new tests FAIL. Commit and push.
- [ ] **Step 3: Implement** with Task 2's values.
- [ ] **Step 4: Run** the JS tests (all pass). Commit and push; CI green. The selftest is **not** extended with
  these calls (they'd log nothing useful and `track.like` must never run unasked).

### Task 5: The app's side of the bridge

**Files:**
- Create: `app/src/main/java/io/github/nike442/despotifuck/lyrics/Lyrics.kt` (types only)
- Modify: `spotify/Models.kt`, `spotify/SpotifyLibrary.kt`, `engine/PageMessage.kt`, `engine/PlaybackService.kt` (`SpikeStats`, `onMedia`, `onExtensionMessage`, `seek`)
- Test: `spotify/ModelsTest.kt`, `spotify/SpotifyLibraryTest.kt`, `engine/PageMessageTest.kt`

**Interfaces:**
- Consumes: Tasks 3–4's answers.
- Produces:
  ```kotlin
  // lyrics/Lyrics.kt
  data class LyricLine(val startMs: Long?, val text: String)
  data class LyricsText(val synced: Boolean, val lines: List<LyricLine>) // synced ⇒ every startMs set, ascending
  // spotify/Models.kt
  enum class Repeat(val wire: String) { OFF("off"), CONTEXT("context"), TRACK("track"); fun next(): Repeat }
  data class PlayingContext(val uri: String, val kind: String, val name: String?)
  data class PlayerState(val trackUri: String?, val shuffle: Boolean, val repeat: Repeat, val context: PlayingContext?, val queue: List<TrackItem>)
  data class NamedUri(val uri: String, val name: String)
  data class TrackInfo(val uri: String, val title: String, val artists: List<NamedUri>, val album: NamedUri, val imageUrl: String?, val durationMs: Long)
  // Models: playerState(o), trackInfo(o), liked(o): Boolean, canvas(o): String?, lyrics(o): LyricsText? (null when no lines)
  // SpotifyLibrary
  suspend fun playerState(): CallResult<PlayerState>
  suspend fun seek(positionMs: Long): CallResult<Unit>
  suspend fun setShuffle(on: Boolean): CallResult<Unit>
  suspend fun setRepeat(mode: Repeat): CallResult<Unit>
  suspend fun trackInfo(uri: String): CallResult<TrackInfo>
  suspend fun isLiked(uri: String): CallResult<Boolean>
  suspend fun setLiked(uri: String, liked: Boolean): CallResult<Unit>
  suspend fun canvas(uri: String): CallResult<String?>
  suspend fun lyrics(uri: String, imageUrl: String?): CallResult<LyricsText?>
  // engine
  PageMessage.Track(val uri: String)            // "track"; a uri not starting "spotify:track:" → null
  SpikeStats(+ positionMs: Long, durationMs: Long, positionAtMs: Long, inAd: Boolean, trackUri: String?)
  fun PlaybackService.seek(positionMs: Long)     // library.seek; a failure logs its code only
  ```
  `positionAtMs` is `SystemClock.elapsedRealtime()` of the Gecko update. `trackUri` is set from `PageMessage.Track`
  (never logged) and reset to `null` when the page's session is replaced after a crash.

- [ ] **Step 1: Write the failing tests:** `ModelsTest`: `playerState_readsAll`, `playerState_badRepeat_isRejected`
  (`IllegalArgumentException`, so the call gives `bad-response`), `repeat_cyclesOffContextTrack`, `trackInfo_reads`,
  `lyrics_synced`, `lyrics_syncedWithAMissingTime_isRejected`, `lyrics_noLines_isNull`, `canvas_null`;
  `SpotifyLibraryTest`: `seek_sendsMs`, `setRepeat_sendsTheWireName`, `setLiked_sendsUriAndFlag`,
  `lyrics_sendsImageUrlOnlyWhenKnown`; `PageMessageTest`: `parse_track`, `parse_track_notATrackUri_isNull`.
- [ ] **Step 2: Push.** Expected: CI fails on the unresolved names.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Push, CI green.**

### Task 6: Lyrics — LRC, LRCLIB and the choice between sources

**Files:**
- Create: `app/src/main/java/io/github/nike442/despotifuck/lyrics/Lrc.kt`, `LrcLib.kt`, `LyricsLoader.kt`
- Modify: `lyrics/Lyrics.kt`
- Test: `app/src/test/java/io/github/nike442/despotifuck/lyrics/LrcTest.kt`, `LrcLibTest.kt`, `LyricsLoaderTest.kt`

**Interfaces:**
- Consumes: Task 5's `LyricsText`, `TrackInfo`, `SpotifyLibrary.lyrics`.
- Produces:
  ```kotlin
  object Lrc { fun parse(text: String): LyricsText? }          // [mm:ss.xx] lines → synced; no time tags → plain; blank → null
  object LrcLib {
      fun url(info: TrackInfo): String                           // https://lrclib.net/api/get?track_name=…&artist_name=<first artist>&album_name=…&duration=<seconds, rounded>
      fun read(json: String): LyricsText?                        // syncedLyrics → Lrc.parse; else plainLyrics; instrumental or none → null
      suspend fun fetch(info: TrackInfo, get: suspend (String) -> HttpAnswer? = ::httpGet): LyricsText? // 404, errors → null
  }
  data class HttpAnswer(val status: Int, val body: String)
  enum class LyricsSource { SPOTIFY, LRCLIB }
  sealed interface Lyrics { data class Found(val text: LyricsText, val source: LyricsSource) : Lyrics; data object None : Lyrics }
  fun LyricsText.lineAt(positionMs: Long): Int                 // last line with startMs ≤ position; -1 before the first or when not synced
  class LyricsLoader(
      private val spotify: suspend (TrackInfo) -> CallResult<LyricsText?>,
      private val lrclib: suspend (TrackInfo) -> LyricsText?,
      private val spotifyFirst: Boolean = SPOTIFY_FIRST,
  ) { suspend fun load(info: TrackInfo): Lyrics; companion object { const val SPOTIFY_FIRST = true } }
  ```
  Order (spec): Spotify timed → LRCLIB timed → Spotify untimed → LRCLIB untimed → `None`. With `spotifyFirst = false`
  (Task 2 found a limit): LRCLIB first, Spotify asked only when LRCLIB has no timed lines. `httpGet` uses
  `HttpURLConnection` on `Dispatchers.IO`, 10 s timeouts, `User-Agent: DSF-lyrics`, nothing logged but a status code.

- [ ] **Step 1: Write the failing tests:**
  - `LrcTest`: `parse_timedLines` (`[00:01.00]a` `[00:04.50]b` → 1000 "a", 4500 "b", synced),
    `parse_twoTimesOnOneLine_givesTwoLinesInOrder`, `parse_timeForms` (`[00:01.234]` 1234, `[00:01.23]` 1230,
    `[01:02]` 62000), `parse_skipsTags` (`[ar:x]`, `[offset:+500]` ignored), `parse_keepsEmptyTimedLinesAsGaps`,
    `parse_sortsByTime`, `parse_plainText_isUnsynced`, `parse_blank_isNull`
  - `LrcLibTest`: `url_encodesAndUsesFirstArtistAndSeconds` (title `Fixture & Song?` → `track_name=Fixture+%26+Song%3F`,
    `artist_name=Fixture+Artist`, `album_name=Fixture+Album`, 215000 → `duration=215`, 215600 → `216`),
    `read_prefersSynced`, `read_plainOnly_isUnsynced`, `read_instrumental_isNull`, `fetch_404_isNull`,
    `fetch_failure_isNull`
  - `LyricsLoaderTest`: `load_spotifyTimed_neverAsksLrclib`, `load_spotifyUntimed_prefersLrclibTimed`,
    `load_spotifyUntimed_lrclibNone_showsSpotifyWords`, `load_spotifyFailed_asksLrclib`,
    `load_bothUntimed_prefersSpotify`, `load_nothing_isNone`, `load_lrclibFirst_spotifyOnlyWhenLrclibUntimed`;
    `lineAt_beforeFirstLine_isMinusOne`, `lineAt_betweenLines`, `lineAt_unsynced_isMinusOne`
- [ ] **Step 2: Push.** Expected: CI fails on unresolved `Lrc`/`LrcLib`/`LyricsLoader`.
- [ ] **Step 3: Implement.** Set `SPOTIFY_FIRST` per Task 2's finding.
- [ ] **Step 4: Push, CI green.**

### Task 7: The Now Playing screen

**Files:**
- Create: `app/src/main/java/io/github/nike442/despotifuck/ui/nowplaying/NowPlayingState.kt` (state, `SeekMath`), `NowPlayingScreen.kt`, `SeekBar.kt`, `engine/PositionClock.kt`, `OpenRequest.kt`
- Modify: `ui/AppShell.kt`, `ui/MiniPlayer.kt` (`onOpen`), `MainActivity.kt`, `engine/SystemMediaSession.kt` and `engine/LiveChip.kt` (tap target only), `engine/PlaybackService.kt` (`refreshChip` uses `PositionClock`)
- Test: `ui/nowplaying/NowPlayingStateTest.kt`, `engine/PositionClockTest.kt`, `OpenRequestTest.kt`

**Interfaces:**
- Consumes: Task 5's models, library calls and `SpikeStats` fields; Task 6's `LyricsLoader`, `Lyrics`, `lineAt`.
- Produces:
  ```kotlin
  object PositionClock { fun estimate(positionMs: Long, durationMs: Long, playing: Boolean, elapsedMs: Long): Long }
  object SeekMath {
      const val END_GUARD_MS = 1_000L
      data class Held(val targetMs: Long, val sinceMs: Long)
      fun target(fraction: Float, durationMs: Long): Long                    // fraction clamped to 0..1; result to 0..duration-END_GUARD; 0 when duration ≤ 0
      fun shown(estimateMs: Long, dragMs: Long?, held: Held?, nowMs: Long): Long // drag wins; else held until the estimate is within 1500 ms of it or 2000 ms passed
  }
  data class NowPlayingState(
      val uri: String? = null, val info: TrackInfo? = null, val liked: Boolean? = null, val likeBusy: Boolean = false,
      val videoUrl: String? = null, val lyrics: Lyrics? = null, val player: PlayerState? = null,
      val inAd: Boolean = false, val message: String? = null,
  ) {
      fun song(uri: String?): NowPlayingState                     // same uri: unchanged; new: info/liked/video/lyrics/likeBusy cleared, player kept
      fun ad(on: Boolean): NowPlayingState
      fun withInfo(uri: String, info: TrackInfo): NowPlayingState  // these four: ignored unless uri == this.uri
      fun withLiked(uri: String, liked: Boolean): NowPlayingState
      fun withVideo(uri: String, url: String?): NowPlayingState
      fun withLyrics(uri: String, lyrics: Lyrics): NowPlayingState
      fun withPlayer(p: PlayerState): NowPlayingState
      fun likeTapped(): NowPlayingState                            // flips liked, likeBusy = true; nothing if liked == null, busy or inAd
      fun likeDone(uri: String, ok: Boolean): NowPlayingState      // this song: busy cleared, a failure flips liked back; another uri: liked/busy untouched. A failure always sets message "Couldn't update Liked Songs"
      fun shuffleTapped(): NowPlayingState                         // optimistic flip of player.shuffle
      fun repeatTapped(): NowPlayingState                          // player.repeat.next()
      fun playerCommandFailed(before: PlayerState?): NowPlayingState // back to before, message "Couldn't change that"
      fun messageShown(): NowPlayingState
      val showsSongDetails: Boolean                                // !inAd && uri != null: ♡, lyrics, video and details are drawn only then
  }
  object OpenRequest { const val EXTRA = "dsf_open"; const val NOW_PLAYING = "now-playing"; fun wantsNowPlaying(extra: String?): Boolean }
  class NowPlayingActions(val onPrev: () -> Unit, val onPlayPause: () -> Unit, val onNext: () -> Unit, val onSeek: (Long) -> Unit, val onOpenArtist: (NamedUri) -> Unit, val onOpenAlbum: (NamedUri) -> Unit, val onClose: () -> Unit)
  @Composable fun NowPlayingScreen(stats: SpikeStats, art: Bitmap?, state: NowPlayingState, onState: ((NowPlayingState) -> NowPlayingState) -> Unit, library: SpotifyLibrary, lyrics: LyricsLoader, a: NowPlayingActions)
  ```

- [ ] **Step 1: Write the failing tests:**
  - `NowPlayingStateTest`: `song_newUri_clearsTheOldSongsDetails`, `song_sameUri_keepsEverything`,
    `withLyrics_dropsAnAnswerForAnOlderSong`, `withLiked_dropsAnAnswerForAnOlderSong`,
    `withVideo_dropsAnAnswerForAnOlderSong`, `withInfo_dropsAnAnswerForAnOlderSong`, `ad_hidesSongDetails`
    (`ad(true)` → `showsSongDetails` false; `ad(false)` → true again),
    `likeTapped_flipsAndMarksBusy`, `likeTapped_unknown_doesNothing`, `likeTapped_whileBusy_isIgnored`,
    `likeTapped_duringAnAd_doesNothing`, `likeDone_ok_clearsBusy`, `likeDone_failed_rollsBackAndSaysSo`,
    `likeDone_forAnOlderSong_leavesTheNewSongAlone`, `repeatTapped_cycles`, `shuffleTapped_flips`,
    `playerCommandFailed_restoresAndSaysSo`; `target_clampsToTheEnd` (1f, 215000 → 214000),
    `target_clampsBelowZero`, `target_unknownDuration_isZero`, `shown_dragWins`, `shown_holdsTheTargetUntilReported`,
    `shown_dropsTheHoldAfterTwoSeconds`
  - `PositionClockTest`: `playing_addsElapsed`, `playing_capsAtDuration`, `paused_staysPut`, `unknownDuration_isNotCapped`
  - `OpenRequestTest`: `nowPlaying_opens`, `otherOrNull_doesNot`
- [ ] **Step 2: Push.** Expected: CI fails on the unresolved names.
- [ ] **Step 3: Implement the plumbing.** `SystemMediaSession.openApp` and `LiveChip`'s tap intent gain
  `putExtra(OpenRequest.EXTRA, OpenRequest.NOW_PLAYING)` and `FLAG_IMMUTABLE or FLAG_UPDATE_CURRENT` (an older
  PendingIntent without the extra would otherwise be reused); nothing else in those files changes. `MainActivity`
  keeps `nowPlayingOpen` and sets it from `intent` in `onCreate` and `onNewIntent`. `AppShell` gets
  `nowPlayingOpen`, `onNowPlaying: (Boolean) -> Unit` and `onSeek`; keeps `NowPlayingState` (so a reopened screen
  shows the same song at once); draws Now Playing over everything (tabs and mini-player included) when open, sliding
  up; its `BackHandler` is declared after the nav one so it wins. The mini-player's body (not its buttons) opens it.
  Artist/album taps close it and push `Route.Artist`/`Route.Album`. `refreshChip` uses `PositionClock`. AppShell
  builds the loader once per library: `LyricsLoader({ library.lyrics(it.uri, it.imageUrl) }, { LrcLib.fetch(it) })`;
  `MainActivity` passes `onSeek = { svc?.seek(it) }`.
- [ ] **Step 4: Implement the screen** per the spec's "The look": top bar (⌄ closes; queue and ··· glassy buttons,
  wired in Task 8), the picture (Gecko's `art`, edge to edge, square, fading into a frosted gradient made from the same
  picture blurred), title row (lyrics button beside it, wired in Task 8), artist, the lyric line (synced: the line at
  the position, or the first before it starts; untimed: the first non-blank line; `None`: "No lyrics for this song";
  loading: empty), `SeekBar` (drag and tap; disabled when the length is 0; times `formatDuration` under its ends),
  ⏮ / big white ⏯ / ⏭, and the shuffle | repeat | ♡ pill (♡ disabled while `liked == null`; repeat-one shows "1").
  During an ad: title "Ad (muted)", no lyric line, pill without ♡. Swipe down on the upper half (past 120 dp, or a
  fast fling) closes. A 250 ms position ticker runs only while composed and playing; the position everywhere is
  `PositionClock.estimate(stats.positionMs, stats.durationMs, stats.playing, now - stats.positionAtMs)`, and the bar
  shows `SeekMath.shown(...)` (a release sets `Held` and calls `onSeek`; a new song drops it). `stats.inAd` is fed
  to `ad(...)` whenever it changes.
  Loads, only while the screen is composed and not in an ad:
  - on open: `retryWhileStarting { library.playerState() }` → `withPlayer`;
  - `uri = stats.trackUri ?: state.player?.trackUri`; on each new uri: `song(uri)`, a player refresh (except the
    first), `trackInfo` → `withInfo` then `lyrics.load(info)` → `withLyrics`; `isLiked` → `withLiked`; `canvas` →
    `withVideo` (shown in Task 9);
  - shuffle/repeat taps: optimistic, then `setShuffle`/`setRepeat`; failure → `playerCommandFailed`; success → player
    refresh. ♡: `likeTapped`, `setLiked(uri, new)`, `likeDone`. `message` shows as a toast, then `messageShown`.
- [ ] **Step 5: Push, CI green, install, screenshot** `shots/m3-now-playing.png` with a song playing (no taps without
  Niko asking: open it from the notification only if he's said so, else wait for Task 10).

### Task 8: Full lyrics, queue and details

**Files:**
- Create: `ui/nowplaying/LyricsView.kt`, `QueueSheet.kt`, `DetailsSheet.kt`, `NowPlayingText.kt`
- Modify: `ui/nowplaying/NowPlayingScreen.kt`
- Test: `ui/nowplaying/NowPlayingTextTest.kt`

**Interfaces:**
- Consumes: Task 7's state and actions; `PlaylistSummary` names from AppShell's playlists for the context chip.
- Produces:
  ```kotlin
  object NowPlayingText {
      fun linedUp(n: Int): String                                  // 0 → "Nothing lined up", 1 → "1 song lined up", n → "n songs lined up"
      fun contextLabel(context: PlayingContext?, knownName: String?): String? // context.name ?: knownName ?: kind word; null context → null
      fun follow(lastHandScrollMs: Long?, nowMs: Long): Boolean    // false for 5000 ms after a hand scroll
  }
  ```
  Kind words: playlist "Playlist", album "Album", artist "Artist", liked "Liked Songs", track "Song", other "Spotify".

- [ ] **Step 1: Write the failing tests:** `linedUp_counts` (0, 1, 12), `contextLabel_prefersSpotifysName`,
  `contextLabel_usesAKnownPlaylistName`, `contextLabel_fallsBackToTheKindWord`, `contextLabel_noContext_isNull`,
  `follow_pausesFiveSecondsAfterAHandScroll`.
- [ ] **Step 2: Push.** Expected: CI fails on `NowPlayingText`.
- [ ] **Step 3: Implement.** `LyricsView`: full screen over Now Playing, same blurred backdrop, ⌄/Back close; synced:
  the current line white and bold, others grey, the list keeps the current line about a third from the top
  (animated) unless `follow` says no; untimed: all lines, no highlight; `None`: "No lyrics for this song"; LRCLIB
  source: "Lyrics from LRCLIB" in small grey text at the end. The lyric line and the lyrics button open it.
  `QueueSheet` (`ModalBottomSheet`): opening it refreshes the player; "Next up", `linedUp(queue.size)`, the context
  chip, the current song highlighted (from `info`), then the queue as `TrackRow`s (look only). `DetailsSheet`: cover,
  title, artists; rows Duration (`formatDuration`), Album, one Artist row per artist; Album/Artist rows call
  `onOpenAlbum`/`onOpenArtist`; disabled with a spinner until `info` arrives.
- [ ] **Step 4: Push, CI green.**

### Task 9: Moving video and the wave

**Files:**
- Create: `ui/nowplaying/CanvasVideo.kt`, `ui/nowplaying/Wave.kt`
- Modify: `ui/nowplaying/NowPlayingScreen.kt`
- Test: `ui/nowplaying/WaveTest.kt`

**Interfaces:**
- Consumes: Task 7's `videoUrl` and picture area.
- Produces:
  ```kotlin
  object VideoCrop { fun scale(videoW: Int, videoH: Int, viewW: Int, viewH: Int): Pair<Float, Float> } // centre-crop factors for the TextureView matrix
  object WaveEdge { fun y(x: Float, width: Float, height: Float, progress: Float): Float }               // the wave front's top edge; progress 0 → below the bottom, 1 → above the top
  @Composable fun CanvasVideo(url: String, onFailed: () -> Unit, modifier: Modifier = Modifier)
  @Composable fun WaveReveal(key: Any?, modifier: Modifier = Modifier, content: @Composable () -> Unit)
  ```

- [ ] **Step 1: Write the failing tests:** `scale_wideVideoInSquare_cropsTheSides`, `scale_sameShape_isOne`,
  `y_atStart_isBelowTheBottom`, `y_atEnd_isAboveTheTop`, `y_isWavy` (two x half a wavelength apart differ).
- [ ] **Step 2: Push.** Expected: CI fails on `VideoCrop`/`WaveEdge`.
- [ ] **Step 3: Implement.** `CanvasVideo`: Android `MediaPlayer` on a `TextureView` in an `AndroidView`;
  `setVolume(0f, 0f)`, `isLooping = true`, no audio-focus request, `prepareAsync`, starts on prepare, fades in on
  the first frame (`MEDIA_INFO_VIDEO_RENDERING_START`) over the cover, pauses at `ON_STOP` and resumes at `ON_START`
  (screen off, app in the background), released on dispose or a new URL; an error calls `onFailed` (the cover stays).
  Shown only while `showsSongDetails` and `videoUrl != null`. `WaveReveal`: `AnimatedContent` keyed by the song
  (`uri`, else the title); the new picture and title draw through a clip whose top edge is `WaveEdge.y`, rising from
  the bottom over 900 ms (fast-out-slow-in), amplitude 14 dp, wavelength two thirds of the width, a 2 dp white line at
  40% along the edge; the old song stays still underneath until covered.
- [ ] **Step 4: Push, CI green, install.**

### Task 10: Phone check with Niko, then the docs

**Files:**
- Create: `docs/spike/M3-checklist.md`
- Modify: `docs/spotify-adapter-notes.md`, `CLAUDE.md` (Status, Where things are, Open), `README.md` (Plans line)

- [ ] **Step 1: Write `M3-checklist.md`** in M2's style (plain words, ✅/❌ column):
  - N1: tap the mini-player → Now Playing opens with the right cover, title and artist; ⌄, swipe down and Back close it
  - N2: tap the media notification, then the lock-screen Now Bar, then the status-bar chip → each opens Now Playing
  - N3: drag the seek bar somewhere → the song jumps there, the times follow, it doesn't jump back
  - N4: shuffle on/off; repeat all → one → off → the pill follows; Debug → Show web player agrees
  - N5 (only with your OK, on a song you pick): ♡ → the song is in Library → Liked Songs; ♡ again → it's gone
  - N6: a song with lyrics → the line under the artist follows the singing; tap it → full lyrics, highlighted and
    following; a song without lyrics → "No lyrics for this song"
  - N7: a song with a moving video → it plays behind the title, silent, the music never stutters; one without → the cover
  - N8: queue → the songs listed are what plays next (press ⏭ and compare)
  - N9: ··· → Album and Artist open their pages
  - N10: let a song end with the screen open → the wave; lyrics, ♡ and video switch to the new song
  - N11: if an ad comes: "Ad (muted)", no ♡ or lyrics, and it goes back to normal after
  - N12: lock the phone with Now Playing open for a song or two, unlock → music never stopped; watch buttons and
    earbuds still work
- [ ] **Step 2: Niko runs it.** Pull the log right after (`adb logcat -d -s DSF`). Fix what fails, each fix test-first.
- [ ] **Step 3: Update the docs:** the notes (what worked, dated), CLAUDE.md (M3 done; next is the M3b plan: "+" add
  to playlist, the long-press menu, queue reordering, "add songs"), README's plans line. Commit and push.

---

## After M3

M3b (the account-changing features above), then M4 (Home, History, Settings), M5 (On this device) and M6 (Polish),
as outlined at the end of the M1 plan.


## Decisions made while building (from the build ledger, 2026-12-09/10)

Every call made without asking, with what it costs if wrong. The final review's minors were all fixed afterwards at
Niko's request (2026-12-09), so none are left deferred. Done: checklist N1–N12 all passed on 2026-12-10.

- Setup: Ruling: work directly on main, no worktree — Niko asked to build M3 "the same way" as M1/M2 (inline on main; CI builds only pushes to main) — cost if wrong: none beyond M2's setup.
- T7→T8: T8 needs AppShell's playlist names for the context chip, but T7's NowPlayingScreen signature has no such input. Ruling: T8 adds a parameter `playlistName: (String) -> String?` to NowPlayingScreen, AppShell passes a lookup over its loaded playlists — smallest change that satisfies the spec's chip — cost if wrong: one parameter.
- Task 1: Ruling: added (after the Web API answered http-429 to every call, even /v1/me) "$device" in probe-get addresses and trace dumps state-<n> of the page's own connect-state/track-playback device reports — Task 2 needs another source for the player state, and the page's outgoing reports are the design's principle — cost if wrong: none, debug-only
- Task 1: Ruling: the $device test was watched failing locally but pushed together with its code (no separate red CI run) — a debug-only addition, a red CI run costs ~5 min — cost if wrong: none
- Task 2: Ruling: the player state comes from GET spclient:/connect-state/v1/cluster (the web API answers http-429 to every call, even after a 10-minute pause) — no in-page listener needed — cost if wrong: the spec's fallback (in-page listener).
- Task 2: Ruling: one op names songs for both the queue and the details: decorateContextTracks {uris} (what the page uses for its queue), not getTrack. JS fn `tracks.info {uris}` → {v:1, tracks: TrackInfo[]} replaces `track.info`; `player.state` gives `next: string[]` (track uris before the first spotify:delimiter, at most 50) instead of `queue: Track[]`; Kotlin `tracksInfo(uris): CallResult<List<TrackInfo>>` with `trackInfo(uri)` on top; PlayerState.queue → PlayerState.next: List<String>; the QueueSheet names them (tracksInfo) when it opens — cost if wrong: one extra call when the queue opens.
- Task 2: Ruling: un-♡ sends applyCurations UNCURATE from spotify:collection:tracks (what the page sends), ♡ sends addToLibrary {libraryItemUris, interactionId: random uuid} — cost if wrong: none, both recorded from the page.
- Task 2: Ruling: seek uses connect-state {command:{value, endpoint:"seek_to"}} (the page sent no command; Spotify Connect's standard), checked on the phone; fallback GeckoView seekTo — cost if wrong: a ruling in Task 10.
- Task 2: Ruling: lyrics GET spclient:/color-lyrics/v2/track/<id>?format=json&vocalRemoval=false&market=from_token (no image part needed); capStatus UNCAPPED → SPOTIFY_FIRST = true; an answer whose capStatus isn't UNCAPPED counts as none (so LRCLIB is asked) and logs `diag: lyrics capStatus=<value>` — cost if wrong: Spotify lyrics skipped while capped.
- Task 2: Ruling: the song signal is canvas {trackUri} (seen shown, hidden, lock screen). It depends on the hidden page's Now Playing panel, so Task 5 adds `engine/SongId.kt`: `object SongId { const val STALE_MS = 3_000L; fun resolve(signalUri: String?, signalAtMs: Long, songChangeAtMs: Long): String? }` (the signal's uri unless it arrived more than 3 s before Gecko's last song change), tests resolve_signalAfterTheChange_isUsed, resolve_signalJustBefore_isUsed (1.3 s), resolve_oldSignal_isNull, resolve_noSignal_isNull; PlaybackService publishes stats.trackUri through it — cost if wrong: a 3-s window in which a stale id could show.
- Task 2: Ruling: the lyrics answer's empty `words` lines are gaps (kept as ""), times are strings — the normalize readers parse them — cost if wrong: none.
- Task 3: Ruling: normalize.playerState(rawCluster, likedSongsUri, artistTracksContextPrefix, maxNext, report) — one raw answer (the cluster), the artist prefix to tell an artist's popular list apart, and the cap passed in (config.queueMax = 50) — follows the Task 2 rulings — cost if wrong: none
- Task 4: Ruling: per Task 2 — tracks.info {uris} (decorateContextTracks, 1..50 track uris) replaces track.info; normalize.saved (not "liked": that name is the Liked Songs list reader); normalize.lyrics(raw, onCapped) returns empty lines and reports the capStatus when it is not UNCAPPED; calls logs it as `diag: lyrics capStatus=<WORD>` — cost if wrong: none
- Task 5: Ruling: SpotifyLibrary.lyrics(uri) without imageUrl, and test isLiked_canvas_lyrics_sendTheUri in place of lyrics_sendsImageUrlOnlyWhenKnown — the lyrics address recorded in Task 2 takes no image — cost if wrong: none
- Task 5: Ruling: Models.saved (not liked: the JS reader is saved too), Models.tracksInfo → List<TrackInfo> with SpotifyLibrary.trackInfo on top, PlayerState.next: List<String> — carries the Task 2 rulings — cost if wrong: none
- Task 5: Ruling: lastMediaAt now marks when Gecko last gave a new position (not every update), so the chip and the Now Playing clock count from the right moment — cost if wrong: the chip ring could lag after a metadata-only update; checked on the phone in N-tests
- Task 5: Ruling: SongIdTest added (5 tests, from the Task 2 ruling); PlaybackService publishes trackUri through SongId.resolve on both the signal and Gecko song change — cost if wrong: none
- Task 6: Ruling: added fetch_asksTheUrlAndReadsTheAnswer and a few extra cases (1-digit fractions, CRLF, tags-only text is null, http-500 and non-JSON are null) — they pin what the brief implies — cost if wrong: none
- Task 7: Ruling: the player state is asked for on open and on every Gecko song change (title+artist) while the screen is visible, not "on each new uri"; its trackUri is trusted only when it was fetched for the current song — otherwise a missing song signal would leave the old song's id (and lyrics) on a new song — cost if wrong: one extra small call per song change while the screen is open
- Task 7: Ruling: NowPlayingScreen takes `scope: CoroutineScope` (AppShell's) so a ♡ or shuffle/repeat call finishes even if the screen is closed right after; otherwise likeBusy could stick — cost if wrong: none
- Task 7: Ruling: after our own shuffle/repeat command the player refresh waits 1.5 s (SETTLE_MS) — an immediate read could still show the old setting and flip the button back — cost if wrong: the queue order after shuffle shows 1.5 s later
- Task 7: Ruling: icons drawn from Material outline paths (NpIcons) — only material-icons-core is in the app and no new libraries are allowed — cost if wrong: none
- Task 7: Ruling: MainActivity opens Now Playing from the intent only on a fresh start (not re-creation, not a Recents relaunch that replays the old tap) and on every onNewIntent — cost if wrong: none
- Task 7: Ruling: install and screenshot moved to Task 10 — the phone showed Niko's song paused, and an install restarts the app (and opening Now Playing would take over his screen); the build itself is green — cost if wrong: layout issues found later, in the phone check
- Task 8: Ruling: QueueSheet names the upcoming songs with tracksInfo(player.next) when it opens (Task 2 ruling) and draws its own look-only QueueRow, not TrackRow (TrackRow is clickable and would look tappable) — cost if wrong: none
- Task 8: Ruling: NowPlayingScreen gains playlistName (pre-flight ruling); LyricsView keeps the sung line a third from the top with content padding instead of a negative scroll offset — cost if wrong: none
- Task 9: Ruling: WaveEdge.y takes the amplitude in pixels as a 5th parameter (a pure function can't turn 14 dp into pixels); y_isWavy samples four points a quarter wavelength apart (two points half a wavelength apart can both sit on the middle line); extra tests scale_tallVideoInSquare_cropsTopAndBottom (Canvas videos are tall) and y_rises — cost if wrong: none
- Task 9: Ruling: WaveReveal is generic — WaveReveal(target: T, key: (T) -> Any?, content: (T) -> Unit) — so the old song keeps drawing its own picture/title under the wave (a plain content lambda would redraw the old one with the new song); the wave is keyed by Gecko's title+artist, not the uri (the uri can arrive a moment after the title, which would give two waves); the picture and the heading each get their own wave, started together — cost if wrong: none
- Task 9: Ruling: install deferred to Task 10 (same reason as Task 7) — cost if wrong: none
- Final: Ruling: Declined #1 (does Firefox show the extension its own canvas fetch?) — filter requests whose originUrl is moz-extension:// in nowtrack — a wrong guess must never become the "exact" id — cost if wrong: none.
- Final: Ruling: Declined #2/#3 (seek_to works; how far the cluster lags) — checked on the phone (N3, N10, log) — cost if wrong: a Task 10 fix.
- Final: Ruling: Declined #4 (like/unlike answer shapes) — the new diag line records them during N5 — cost if wrong: none.
- Final: Ruling: Declined #5 (seeking during an ad) — left enabled; Spotify decides; nothing else depends on it — cost if wrong: a seek inside an ad does nothing.
- Final: Ruling: Declined #6 (look) — the ♡ stays a filled heart (the spec says so); the seek colours change to the plan's #FF3B5C → #FF7AA8 — cost if wrong: none.
- Final: Ruling: Declined #7 (LRCLIB asked when Spotify's lyrics call failed) — stands: a failed call means we don't know Spotify has timed lyrics; only title/artist/album/length go out — cost if wrong: an extra LRCLIB lookup now and then.
- Final: Ruling: existing tests changed with the fix — NowPlayingStateTest.full() now confirms the song (titled "T"), song_newUri_clearsTheOldSongsDetails expects the kept title, likeDone_forAnOlderSong_leavesTheNewSongAlone gives song b its details first — the behaviour they pin changed on purpose (details need a confirmed id) — cost if wrong: none
- Final: Ruling: I1's fix also covers M3 (lyrics/··· no longer blink at each song change), M4 (old details for one frame) and M6b (fast skip keeps the old id: the title check hides its details) — cost if wrong: none
- Final: Ruling: with details needing confirmation, a song whose Spotify title differs from the phone's media title would show no ♡/lyrics/video — preferred to a wrong song's; watched for in the phone check — cost if wrong: missing details for such songs
- Final: Ruling: M1 (tick in the background), M7 (queue refresh on a song change), M8 (late ♡ message) fixed as wiring without a unit test — the project has no Compose test harness and these are one-line placements (withFrameMillis in the tick loop, LaunchedEffect keyed on the song, the toast moved to AppShell) — cost if wrong: a wiring slip, caught on the phone (N8, N5)
