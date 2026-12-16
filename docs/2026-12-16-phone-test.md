# Phone test (2026-12-16)

The same full test as the emulator run, this time on Niko's Galaxy S23+ over USB, on mobile data. It ran on the
build after v0.2.2, with two changes from today: the app is locked to portrait, and the play fix described below.
**Neither change is in a release yet.**

## Numbers

| What | Result |
|---|---|
| Opening the app from closed | screen up in 0.85–1.0 s; Spotify's player ready 5.0–5.5 s after the app starts |
| Spotify's answers (self-test) | 0.17–0.6 s each (playlists 0.3 s, search 0.6 s, artist page 0.5 s) |
| Connection to Spotify's servers | 37–58 ms on average, no losses (mobile data) |
| Tap Play to music | about 3 s |
| Scrolling Home, Library, a playlist | 2–3% of frames late; a typical frame takes 5 ms (the screen runs at 120 Hz) |
| Switching tabs | 3% late |
| Opening and closing Now Playing | 8% late |
| Now Playing just sitting there (song with a moving video) | 14% late, but the worst ones take 13 ms, under the video's own 33 ms per picture |
| **Scrolling lyrics** | **22% late (1 in 10 frames over 20 ms): the least smooth screen** |
| Memory | main part 350–650 MB, Spotify's page 360–480 MB, about 1.2–1.5 GB in all; it went down, not up, during the test |
| Crashes, freezes | none |

## Stress results
- **Skips:**
  - 6 skips 0, 0.3 and 0.7 s apart: 6 of 6 every time.
  - 3 nexts and 2 previouses in a burst: moved 1 song.
  - 10 nexts at once: 6 songs (1 at once plus 5 waiting; extra presses are dropped).
- **Play/pause:** 21, 20 and 7 presses at 4 a second ended paused, unchanged and flipped, as asked.
- **Seek:** three taps on the bar landed within a second or two of where they were tapped (the music plays on
  while you check). Ten quick taps ended at the last one, and none failed.
- **Background and Back:** 5 trips to the background and back, and 3 times backing out of the app: the music
  played on.
- **Screen off:** 2 minutes with the screen off: the music played on into the next song, and the lock screen's
  Now Bar showed it.
- **Notification card:** it showed the same song as the app every time.

## Found and fixed
1. **The first Play could start shuffled.**
   - **What happened:** the first Play on DSF test started at song 9 with shuffle still on. At that point Spotify
     hadn't seen a player of ours for about 15 minutes.
   - **Why:** the app sends "shuffle off" first, then the play, and that time the shuffle setting got lost.
   - **Could it be repeated?** Not on demand; a restart a minute later played song 1 in order.
   - **Fix:** the play itself now says shuffle on or off too (`player_options_override`, `calls.js`). Spotify
     accepts it: Play gave song 1 with shuffle off and Shuffle gave shuffle on, twice each.
2. **Locked to portrait** (Niko's choice). Turning the phone sideways used to push Now Playing's controls off
   screen. Android now reports the app as portrait-only (`ManifestTest`).

## Seen in the app's own log since v0.2.2 was installed (Niko's listening, 12-16 15:13–15:43)
- **Low memory:** once, Android closed the whole app to free memory (15:24). When it was opened again, the player
  rebuilt and played on (15:25). The app uses a lot of memory (above), so this will happen now and then when
  other apps are busy.
- **Skips:** previous and next from the notification, and from another app on the phone that sends media keys,
  all arrived. One of them waited its turn in the new skip queue, as it should.
- **No problems:** no silent plays, no failed calls apart from the seconds right after a start (they retry), and
  no crashes.

## Not tested, or left
- **Lyrics scrolling:** the one screen that isn't fully smooth. The lyrics list redraws every quarter second with
  the song's position. Worth a closer look if it bothers Niko; it isn't jerky enough to see in a screenshot.
- **Watch, earbuds:** these need Niko.
- **Adding to a playlist and Undo:** not repeated. It passed on the phone on 12-10, and nothing near it changed.
- **Dark mode, Wi-Fi off:** not switched, to keep Niko's phone settings untouched. Both passed in the emulator.
- **Left on the phone:** the music paused and the phone locked. Spotify's shuffle is off (it was on before the
  test); I couldn't turn it back on because the phone was locked, and the app's Play and Shuffle buttons set it
  anyway.

## Tests
- **Kotlin:** 505 tests, all passing.
- **JS:** 231 tests, all passing.
- **New tests:** `ManifestTest.theScreen_staysInPortrait`, `play_shuffle_isAlsoPartOfThePlay` and
  `play_withoutShuffle_overridesNothing`.

## Memory trim (after v0.2.3)
Niko asked why the app takes so much memory. It runs a whole browser engine, with Spotify's full desktop website
inside it. Android's figures (PSS) already split shared code between the parts, so the totals below are real.

| | Parts | Memory in all |
|---|---|---|
| Before | 9 (4 page processes) | 1,490 MB |
| After | 6 (1 page process) | 1,200–1,280 MB |

- **What changed:** two of the four page processes were for things we never use. One was a spare kept ready for a
  next tab; the others came from keeping each site in its own process, which only matters for a browser that
  visits many sites. `engine/EnginePrefs.kt` turns both off (`dom.ipc.processPrelaunch.enabled`,
  `fission.autostart`), and GeckoView reads them from a small file at start.
- **Checked afterwards:** the music plays and the ad blocker is on. An ad was muted and the sound came back. Skips
  still land. When I closed the page process, the player rebuilt in about 2.5 s and played on, and every Spotify
  call in the self-test passed.
- **Tried without effect:** turning off the crash-report helper (62 MB) through the engine's settings; it kept
  running.
- **Left alone:** the graphics, sound and utility parts. Each is 70–80 MB, and the moving video, sound and DRM
  need them.
- **Run to run:** the main part varies by 50–100 MB, mostly with how many album covers and pictures are held.
