# Stress test (2026-12-15)

Niko asked for a last stress test of everything after release v0.2.1: hammer the controls, find the skip speed where
the player breaks, check the animations. It ran on the emulated S23+ (see `2026-12-15-emulator-test-and-fixes.md`),
driven from the PC. While I drove the emulator, a second Claude agent read the code looking for things that break
under rapid input. **The fixes are in `main` after v0.2.1. They aren't in a release yet and haven't been tried on
the phone.**

## Results

| What | Before | After the fixes |
|---|---|---|
| 6 skips, 1–1.5 s apart | 6 of 6 land | 6 of 6 |
| 6 skips, 0.7 s apart | 3 of 6 | 6 of 6 expected (sent 1.5 s apart) |
| 6 skips, 0.3 s apart | 1–3 of 6 | 6 of 6 expected |
| 6 skips, as fast as possible | 1 of 6 | **6 of 6** (measured) |
| 21 play/pause presses, 4 a second | ended in the wrong state | ends right (21 → paused, 20 → unchanged, 7 → flipped) |
| Dark-mode switch with Search open | back to Home, search cleared | stays put |
| 20 tab taps + 10 Back presses in a burst | fine | fine |
| Crashes or freezes during the whole test | 0 | 0 |
| Memory (main app process) | ~430 MB, flat | flat |

**Skip limit, in short:** Spotify's page needs about a second per skip. Faster skips used to get lost; the player
never broke. Now every press counts (up to 5 waiting), and they go out 1.5 s apart, so a burst of 6 presses takes
about 8 s to play out. During an ad Spotify takes no skips, so presses during an ad are dropped.

**Animations:** the emulator draws everything slowly. Android's own Settings app had 92% slow frames there, and the
app's screens had about the same. So frame timings from the emulator can't judge the app; that needs the phone.
- **Phone command:** `adb shell dumpsys gfxinfo io.github.nike442.despotifuck` after using a screen.
- **Possible cost found by the code reader:** Now Playing redraws itself every 250 ms and with every log line.

## Found and fixed
1. **Skips got lost.** The old half-second limit passed skips that Spotify's page, still loading the last song, then
   dropped. Waiting for the page to show the new song didn't work, because it reports songs late. `engine/SkipQueue.kt`
   keeps every press and sends them 1.5 s apart; next and previous cancel each other out.
2. **A play Spotify accepted stayed silent.**
   - **What happened:** on some fresh starts in the emulator (a few times among many), our page became Spotify's player,
     "playing" at 0:00, with no sound.
   - **What didn't help:** playing again, the page's own buttons, a page reload.
   - **Cause:** the engine's sound/DRM part (the `:media` process) was stuck. Closing it fixed it at once.
   - **Fix:** after a song pick, the app waits up to 8 s for the music to start (an ad counts). If it doesn't, the
     app closes that part and plays again, at most once a minute.
   - **Not seen live yet:** the silent state didn't come back after this was built. The steps are covered by tests,
     and closing the part by hand fixed it.
3. **Dark mode, turning the phone or a font change reset the screen.** The app went back to its first tab, the search
   was cleared and Now Playing closed. One UI switches dark mode by itself at sunset. Now the screen handles those
   changes itself (manifest `configChanges`; `ManifestTest`).
4. **Play/pause presses in quick succession.** Android flipped the last reported state, which lags behind quick
   presses. Now presses within 1.5 s of each other flip what was last asked for (`engine/PlayPauseToggle.kt`).
5. **From the code reader:**
   - ▶ pressed several times after a player rebuild started several resumes. Now there's one resume at a time; pause
     stops it, and a song picked meanwhile wins.
   - After a rebuild the app could keep showing "playing" (⏸ icon, chip, wake lock) if the resume failed. A rebuild
     now shows paused.
   - A shuffle or repeat that failed ~20 s later put back an old copy of everything. Now it undoes only itself, and
     a newer tap stops the older one's retries.
   - Error messages waited 4 s each in a queue (six failed taps offline meant ~24 s of old messages). Now the
     newest one replaces the one showing.
   - The chip's 5-second timer kept running after the music service closed. It stops now.

## Left for later
- **Landscape:** turning the phone no longer resets anything, but in landscape the picture pushes the controls off
  screen. Either lock the app to portrait or make a landscape layout; Niko's call.
- **Now Playing redraws:** it redraws more than it needs to (every position tick and log line). Worth measuring on
  the phone before changing it.
- **Two small edge cases:** the seek bar can freeze if the song's length changes mid-drag, and a very quick second
  Back can be swallowed while the lyrics fade out.
- **Seen once, not reproduced:** a pause from Now Playing was undone 4 s later, right as Spotify renewed the login
  token. Two more tries paused normally. Worth watching for on the phone.
- **Not testable in the emulator:** real smoothness, the watch, earbuds, and a long screen-off session.

## Tests
- **Kotlin:** 504 tests, all passing.
- **New tests:** `SkipQueueTest`, `PlayPauseToggleTest`, `ManifestTest`, and new cases in `SpotifyLibraryTest` and
  `NowPlayingStateTest`.
- **JS:** 229 tests, all passing.
