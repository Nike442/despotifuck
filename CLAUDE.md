# DeSpotiFUCK: notes for Claude Code sessions

Niko's personal Android app: a Melo-style interface over **Spotify's desktop web player**, which runs hidden in
**GeckoView** (Firefox's engine) with ads blocked. Free Spotify account. Sideloaded only, never published.
Niko is not an Android developer: explain things in plain words, keep updates short, no jargon dumps.

## Devices (the only targets that matter)
- Phone: **Galaxy S23+** (SM-S916U1), Android 17 / One UI 8, arm64. Usually the only `adb` device.
- Watch: **Galaxy Watch7** (Wear OS). Controls the phone's media through `com.samsung.wearable.watch7plugin`.

## Ground rules (Niko's phone is his daily phone)
- Only touch package `io.github.nike442.despotifuck`. Never uninstall it (that wipes the Spotify login), never
  clear its data, never touch other apps, settings, files or accounts on the phone. No reboots.
- `adb install -r` over the existing app only. Builds are signed with the committed `signing/debug.keystore`,
  so updates install in place. Never change that keystore.
- Push only to `main` of `Nike442/despotifuck`. No force-push, no history rewrites, no repo/release deletion.
- Keep logs and screenshots in `logs/` and `shots/` (git-ignored). Never commit them; they can contain account info.
- Stop and ask Niko before anything irreversible or anything that needs him to tap something on the phone.

## How a change gets onto the phone
The PC has no Android SDK; **GitHub Actions builds every push** (`.github/workflows/build.yml`).
1. Commit and `git push origin main`.
2. Find the run for that commit: `gh run list -R Nike442/despotifuck -L 5`. GitHub sometimes doesn't start the
   build on its own; if there's no run for your commit after ~2 min, `gh workflow run build.yml -R Nike442/despotifuck --ref main`.
3. `gh run watch <id> -R Nike442/despotifuck --exit-status`, and on failure read `gh run view <id> --log-failed`.
4. `gh run download <id> -R Nike442/despotifuck -n DeSpotiFUCK-debug -D build-out` and then
   `adb install -r build-out/app-debug.apk`.
Release tags are for Niko installing by hand: pushing a `v*` tag builds a GitHub release with the APK (`-spike` in the
name makes it a pre-release). Latest: `v0.2.4` (2026-12-16, the memory trim; `v0.2.3` had the portrait lock and the shuffle-on-play fix). Only when Niko asks for one.

Tests: Kotlin unit tests run in CI (`:app:testDebugUnitTest`); JS tests run locally with
`node --test "tools/adapter-test/*.test.mjs"`. Write the failing test first, as the existing history does.

## Debugging recipes
- App log: every line the app shows in its debug screen also goes to logcat with tag `DSF`:
  `adb logcat -d -s DSF > logs/dsf.txt`. It is also kept in a file that survives the app being closed or swiped away
  (since 2026-12-13; up to ~1 MB, then the previous file is `dsf-log.old.txt`):
  `adb shell run-as io.github.nike442.despotifuck cat files/dsf-log.txt > logs/dsf-file.txt`. Read it first when Niko
  reports something that happened earlier (logcat only holds a few minutes). Gecko engine: `adb logcat -d | grep -iE "gecko|DSF" > logs/gecko.txt`.
- Start the app: `adb shell am start -n io.github.nike442.despotifuck/.MainActivity`.
- Which engine processes Android closed, when and why (the page, `:media` = sound + DRM, `:gpu`…):
  `adb shell dumpsys activity exit-info io.github.nike442.despotifuck`. The app logs the same as `diag: Android closed …`.
  See "Spotify can't play this right now" in `docs/spotify-adapter-notes.md`.
- Media sessions and which controllers are attached: `adb shell dumpsys media_session > logs/media_session.txt`.
- Notifications, including whether our status-bar chip got `FLAG_PROMOTED_ONGOING`:
  `adb shell dumpsys notification --noredact > logs/notification.txt`, then look at package `io.github.nike442.despotifuck`.
- Screenshot: `adb exec-out screencap -p > shots/name.png`, then view the PNG.
- Taps: Niko lets Claude drive the app on the phone to test it (standing OK, 2026-12-10). `adb shell input tap X Y`,
  long-press `adb shell input swipe X Y X Y 900`; the screen is 1080×2340. `adb exec-out uiautomator dump /dev/tty`
  lists what's on screen. Account changes only on the "DSF test" playlist (Liked Songs: a song you liked for
  the test, unliked after). Never tap blindly where a message may vanish (the Undo message lasts ~4 s): look first.
- Check the Spotify bridge without touching the screen (read-only, no names in the log):
  `MSYS_NO_PATHCONV=1 adb shell "am start -n io.github.nike442.despotifuck/.MainActivity --es dsf_debug selftest"`,
  then look for `selftest:` lines. `play-test` starts music: only with Niko's OK. Other commands: `trace-api`,
  `probe <op> <json>`, `clear-dumps` (see `engine/DebugCommand.kt`).
- The phone's logcat buffer holds only a few minutes when the phone is busy: pull the log right after a test.

## Where things are
- `docs/superpowers/specs/2026-12-02-despotifuck-design.md`: original design. **Superseded parts:** the engine is
  GeckoView, not Android WebView. Desktop mode is used (the WebView desktop player never played; the mobile player
  limits free accounts to shuffle). Ad blocking = uBlock Origin (installed from AMO on first run) plus `assets/dsf-ext/`.
- `docs/spotify-adapter-notes.md`: everything learned about Spotify's web player, with dates. Read this first.
- `docs/spike/M0-checklist.md` … `M4-checklist.md`: the on-phone checklists.
- `docs/superpowers/specs/2026-12-09-m3-now-playing-design.md`: Now Playing's design (M3b's list is under Non-goals).
- `docs/superpowers/plans/`: one plan per milestone. M2–M6 are outlined at the end of the M1 plan.
- `app/src/main/java/.../engine/`: `GeckoEngine` (runtime, session, media session bridge, crash rebuild, uBlock install),
  `PlaybackService` (plain service: ad mute, skip throttle, chip), `SystemMediaSession` (Android's own
  `android.media.session.MediaSession` + hand-built MediaStyle card; Media3 was dropped 2026-12-08 for the watch),
  `LiveChip` (Android 16 Live Update), `SystemMediaState`/`PlayerCommand`/`PageMessage`/`AdDetector`/`CommandThrottle`
  /`SongId`/`PositionClock` (pure, unit-tested). `ProcessExits` + `Resume`: when Android closes the engine's sound part
  (`:media`) or the page and the music failed, rebuild the player and play the song again at its spot. `LogTime`.
- `app/src/main/assets/dsf-ext/`: built-in extension: `rules.txt` (extra blocks; **never** block
  `adstudio-assets.scdn.co`, as the player hangs), `background.js` (blocking, `sp_dc` login check, `trace` during ads,
  the `call` bridge), `nowtrack.js` (the page's `canvas` request names the playing song), `failures.js` (Spotify's
  failed requests, logged by host and service), `session.js` (copies the page's login headers, waits for a renewed
  token on http-401; forgets the device when the page is rebuilt),
  `hashes.js` (query hashes scanned from Spotify's main bundle and, when an operation is missing, its later "chunk"
  scripts, remembered in the extension's storage), `calls.js` (queries and player commands), `normalize.js`
  (Spotify's answers → our own `"v":1` format), `config.js` (operations incl. search/artist/album, fallback
  hashes, the chunk map pattern, Liked Songs context, M3b's playlist reads and changes).
- `app/src/main/java/.../spotify/`: `SpotifyCalls` (asks the extension, 15 s timeout), `SpotifyLibrary` (playlists,
  songs, search, artist, album, play; player state, seek, shuffle, repeat, ♡, moving video, lyrics; the playlists a
  song can go in, can-edit, add/remove, recommended songs; one retry on an expired login), `Models` (reads the `"v":1` format). All unit-tested.
- `app/src/main/java/.../lyrics/`: Spotify's lyrics first, LRCLIB as the fallback (`LyricsLoader`, `Lrc`, `LrcLib`).
- `app/src/main/java/.../ui/`: `AppShell` (tabs, back, login gate, mini-player, keeps the search state), the screens
  (`SearchScreen` + `SearchState`, `ArtistScreen`, `TrackListScreen` for playlists/albums/Liked Songs), `ListHeader`,
  `Shelves` (sideways rows), `nav/` and `theme/`. `nowplaying/`: Now Playing (`NowPlayingScreen` + `NowPlayingState`,
  seek bar, pill, lyrics view, queue and details sheets, the moving video, the wave). `playlists/`: M3b
  (`PlaylistEdits`: every change, its Undo message and the "changed" signal; `AddToPlaylistSheet` + `AddSheetState`;
  `SongMenuSheet` + `SongMenu`; `SuggestionsSection` + `Suggestions`; `PlaylistEdit`, `RecentPlaylists`).
  `TrackPager` keeps a list right through edits (`without`, `inserted`, `appended`, `take`).
  `home/`: M4 (`HomeData`: the saved Home, then fresh answers, and the quiet note on failure; `HomeSnapshot` +
  `HomeStore` (prefs "dsf-home"); `TileRefresh` (at most once a minute); `HomeTiles` + `routeFor`).
  `settings/`: `SettingsScreen` (account, Log out, Debug, About) and `forgetAccount`. Log out itself is
  `GeckoEngine.logOut`.
  `SpikeScreen` is the Debug screen (Home → ··· → Debug).

## Status (2026-12-13)
Working on the phone: login, picking specific songs, long screen-off playback, ads (uBlock + mute/skipAd, "almost
seamless"), notification card, lock-screen Now Bar, earbuds, page-process crash recovery, skip throttle,
**Galaxy Watch buttons** (fixed 2026-12-08 by dropping Media3 for the platform `MediaSession`; the log line
`diag: system command … from com.samsung.wearable.watch7plugin` shows each watch press arriving).
**M1 done (2026-12-09, checklist L1–L9 all passed):** Home and Library show Niko's playlists with covers, song lists
load page by page to the end, tapping a song plays it and then the rest of the list, Play/Shuffle, Liked Songs,
mini-player, and the app recovers after an hour-plus pause.
**M2 done (2026-12-09, checklist S1–S9 all passed):** Search (top result, songs, artists, albums, playlists; the
newest words win), artist pages (popular songs, releases), album pages, public playlists from search; Back keeps the
search. Small gaps left for later are listed at the end of `docs/spotify-adapter-notes.md`.
**M3 done (2026-12-10, checklist N1–N12 all passed):** Now Playing (opens from the mini-player, notification, Now Bar
and chip; seek, shuffle/repeat, ♡, timed lyrics, moving video, queue, details, the wave).
**"Spotify can't play this right now" fixed (2026-12-10):** Android closing the engine's sound part under a live page
broke playback until the app restarted; now the player rebuilds and resumes (see the notes' section on it).
**M3b done (2026-12-10, P1–P10 passed, run by Claude on the phone; P11 ad and P12 watch passed by Niko):** "+"
on Now Playing (Niko's playlists with ticks; tap adds or removes; recently used first), Undo for every change, the
long-press song menu (Add to playlist, Remove from this playlist / Liked Songs, Go to artist / album), Recommended
songs under Niko's own playlists (⊕, tap plays, Refresh). Queue editing was left out (Niko never uses the queue).
Known limit: the status-bar chip shows only the DF icon. Android does promote it (`FLAG_PROMOTED_ONGOING` set,
checked 2026-12-08), so the icon-only look is One UI's rendering, not ours. Not worth more time.

**M4 done (2026-12-10; H1–H9 passed, H1–H3 and H6 run by Claude, the rest by Niko):** Home
starts with Spotify's own top six tiles (the extension's `home.tiles`, from the `home` op), then the playlists;
it opens at once from the saved copy and refreshes when shown (at most once a minute); ··· opens Settings (account,
Log out, Debug, About). History was dropped (Niko). The web player has no Autoplay setting, so there is no switch.

**M6 done (2026-12-11):** frosted mini-player and tab bar, the background in the song's colours, tap a lyric line,
Settings as the fourth tab (Debug inside), plain-word errors with Retry, "See all songs" for a search, the new icon,
the put-off rebuild while paused in the background, Log out forgets the song. Claude's checks Q1, Q2, Q5, Q6, Q8–Q10
and Niko's (2026-12-11) passed (`docs/spike/M6-checklist.md`).
**M7 done (2026-12-11):** Settings → Customization: Frosted/Solid bars, the background from the song or a gradient
(11 ready-made or two picked colours), the tab order (the first tab is where the app opens and Back lands), pause at
zero volume (turning it up within 5 minutes plays again) and when headphones disconnect. Autoplay stays always on
(Niko). Claude's checks C1–C4 and Niko's C5–C13 (2026-12-11) passed (`docs/spike/M7-checklist.md`). Every decision Claude made for M6 and M7 and the
small findings left for later: `docs/spike/M6-M7-decisions.md`.
Files added: `ui/theme/` `Frost.kt` (panels, `PanelLook`), `SongWash.kt`, `PanelColors.kt`, `Gradients.kt`, `Hsv.kt`;
`ui/Messages.kt`; `ui/nav/TabLook.kt`; `ui/settings/` `Customization.kt` (settings + store + `backgroundWash`),
`CustomizationScreen.kt`, `CustomColoursScreen.kt`; `engine/` `RebuildGate.kt`, `PageMedia.kt`, `SoundRules.kt`.

**"Starting Spotify…" that never ended, fixed (2026-12-13):** Android stopped the music service of the app left in
the background and later started a new one in the same process; Gecko's extension stayed wired to the closed engine,
so every call failed `no-bridge`. `engine/ExtensionLink.kt` (the closing engine hangs up); see the notes' section on it.
The app's log is now also kept in a file (`engine/LogFile.kt`; see Debugging recipes).

**Cleanup round (2026-12-13):** a lyric tap after a rebuild plays from that line (`engine/Resume.kt` `AskedSpot`), an
Undo shows at once, "See all songs" only when there are more, recommended songs refill, local files get no menu, the
Undo message stays frosted with Solid, an artist page is kept for Back (`ui/PageMemory.kt`), the picker avoids the
side gesture zone. `ui/theme/PanelFill.kt`. See the notes' "Cleanup round" section.

**Emulator test run + fixes (2026-12-15):** everything was tested on an emulated S23+ on the PC (`E:\Android`,
`-PdsfEmulator` build). Fixed: refused plays (the extension took the hidden observer's `hobs_` id; it now reads the
page's registration body, waits for a new player to settle, and transfers/retries, reloading the page as a last
resort), music stopping in the background after a song change (`engine/ForegroundHold.kt`), no recovery after
an offline start (`engine/PageRetry.kt`), and seek/shuffle/repeat refused after the internet came back (the player is
rebuilt, `SpotifyLibrary.repaired`). Release `v0.2.1` has these.
**Stress test (2026-12-15, after v0.2.1):** skips now queue 1.5 s apart (`engine/SkipQueue.kt`, replaces the throttle),
a silent accepted play closes the stuck `:media` part and plays again, quick play/pause keys (`engine/PlayPauseToggle.kt`),
dark mode/rotation/font changes no longer reset the screen, plus the code reader's fixes. See `docs/2026-12-15-stress-test.md`. Release `v0.2.2` has these.
**Phone test (2026-12-16, after v0.2.2):** the full test on the S23+ passed (`docs/2026-12-16-phone-test.md`). The app is
locked to portrait, and a play now says shuffle on or off itself (the first play after a while once started shuffled). Release `v0.2.3` has these.
**Memory trim (2026-12-16, after v0.2.3):** no spare page process and no process per site (`engine/EnginePrefs.kt`, read
by GeckoView from `files/gecko-config.yaml`): 9 parts / 1.5 GB → 6 parts / 1.2 GB. See the phone test doc. Release `v0.2.4` has it. The emulator run: `docs/2026-12-15-emulator-test-and-fixes.md`.

Open, in order:
1. Any of the deferred small findings Niko wants (`docs/spike/M6-M7-decisions.md`). **M5 (local music files, "On this device") is skipped** (Niko, 2026-12-10: no local
   player until he decides it's really needed; Spotify playlists' local files stay greyed out). Small M3b leftovers:
   end of the notes' "Playlists" section.
