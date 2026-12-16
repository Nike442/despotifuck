# Emulator test run and fixes (2026-12-15)

Niko asked for a full test of DeSpotiFUCK on an emulated Galaxy S23+ on the PC instead of the phone, then for the
problems it found to be fixed. This page covers what was found, what was fixed, and what is left.

## How it was tested
- **The emulator:** Android 17 (Google Play image, x86_64), 1080×2340 screen, the S23+'s density, 8 GB. The tools
  live in `E:\Android`. Start it with `E:\Android\start-S23plus.cmd`.
- **The app build:** the phone build is arm64 only, and Gecko stalls under the emulator's ARM translation. Build a
  PC copy with `gradle -PdsfEmulator :app:assembleDebug`. Without the switch nothing changes, and GitHub's build is
  untouched.
- **Login:** Niko signed in to Spotify in the emulator himself.
- **Account changes:** only on "DSF test", plus a liked song for the ♡ test that was unliked afterwards.

## What already worked
Every checklist (M1–M7) passed, apart from the problems below.
- **Areas checked:** Home, Library, Search, artist and album pages, Now Playing (seek, shuffle/repeat, ♡, timed
  lyrics, queue, details), the "+" sheet and Undo, the song menu, Customization, pausing at zero volume, Android's
  media buttons, the notification card and the status-bar chip, and the rebuild after Android kills the sound part.
- **Tests:** all JS and Kotlin tests passed.

**Load times (emulator):**

| What | Time |
|---|---|
| Screen | ~3 s |
| Saved Home | at once |
| Spotify ready | 9–11 s |
| Reopening the app | ~0.2 s |
| Spotify calls | 0.15–0.6 s (a little faster than the phone's average) |
| Music back after the sound part is killed | ~10 s |

## Problems found and fixed

### 1. Tapping a song sometimes wouldn't play ("Spotify couldn't find this…")
**What you'd see:** after a fresh login, after many cold starts, and after the internet dropped out, every tap
failed with a 404 from Spotify. Debug → Reload, or pressing play inside Spotify's page, made it work again.

**Cause:** the extension sent its commands to the wrong id.
- On a cold start, the page registers its player with `POST <spclient>/track-playback/v1/devices`. The id is inside
  the request body (`device.device_id`).
- It also registers a hidden *observer* at `connect-state/v1/devices/hobs_<another id>` (`can_be_player: false`).
- The extension only looked at addresses, so it took the observer's id. Spotify refused commands for that id.
- It only worked once the page sent a request with its real id in the address, for example after its own play or
  a reload.

**Fixed:**
- `session.js` reads the player id from the registration body (`observeBody`, fed by a listener in
  `background.js`). The `hobs_` pattern is gone from `config.deviceIdFrom`.
- **Settle wait:** commands wait until a new player has existed for 4 s (`deviceSettleMs`). A play sent half a
  second after the page registered was accepted, but Spotify's page then sat at 0:00.
- **Transfer and retry:** if a command is still refused (404, or 410 "gone"), the extension sends what the page
  sends before its own first play. That is a transfer to itself:
  `POST connect-state/v1/connect/transfer/from/$device/to/$device` with
  `{"transfer_options":{"restore_paused":"pause"},"command_id":…}`. Then it tries again.
- **Reload as a last resort:** a play still refused after 8 s means Spotify never put the page's player on its list
  (seen when the page loaded just as the internet came back). The app then reloads Spotify's page once and tries for
  up to 20 s (`SpotifyLibrary.playing`). The resume after a rebuild keeps its own wait.
- **Message:** a refused play now says "Spotify's player isn't ready. Try again in a moment." instead of "may have
  been removed".
- **Checked:**
  - 4 of 4 cold starts played at once (before: most failed).
  - Playing after an offline start worked twice.
  - The reload step is covered by tests. The refusal it guards against didn't come back after the other fixes.

### 2. Music could stop by itself in the background
**What happened:**
1. Between songs, the player reports "paused" for about a second. The app left the foreground right away (the
   "keep me alive, I play music" status).
2. With the app off screen, Android 12+ refuses that status back (`ForegroundServiceStartNotAllowedException`).
3. About a minute later Android stopped the music service. About 40 s after that it cut the app's internet, and the
   next song couldn't load.

**Fixed:** `engine/ForegroundHold.kt`. A pause keeps the foreground for 5 minutes (the same window as "turning the
volume up plays again"), then lets it go. Only after that can the card be swiped away.

**Checked:** a song ended with the app on the home screen. The service stayed in the foreground and the internet
wasn't blocked. Three minutes later it was still playing, and the next song change went fine too.

### 3. Starting with no internet: the app never recovered
**What happened:** Spotify's page failed to load while offline, and nothing loaded it again. Every screen kept
saying "Spotify is still starting…", even after the internet came back.

**Fixed:**
- `engine/PageRetry.kt`: when the page's last load failed and Android says the internet works (a network callback
  in `PlaybackService`; new permission `ACCESS_NETWORK_STATE`), the page loads again.
- One reload at a time, at most every 10 s. Nothing happens while the page is fine.

**Checked:** the internet came back at 19:17:10. The app reloaded Spotify by itself 0.6 s later and was working
3 s after that. No unneeded reloads happened in any other run.

## Left for later
- **After the internet drops or switches networks** (Wi-Fi ↔ mobile data), Spotify can forget the page's player
  (410) while it keeps playing. A play recovers (problem 1's reload). Seek, shuffle and repeat stay refused until
  then. A real fix would notice the page's lost connection to Spotify and rebuild it.
- **Offline message:** offline, a playlist still says "Spotify is still starting…" instead of "No internet
  connection".
- **S8:** Spotify always finds something, so the "No results" screen can't be reached.
- **Not testable in the emulator:** the watch, real headphones, the phone's own DRM, One UI's look, and ads.

## Debug additions
- **Device log line:** `diag: player device xxxx… (from …)` appears whenever the extension's player id changes
  (first 4 characters only).
- **Trace dumps:** `trace-api` also saves the page's transfer requests and its first player registration.
- **Probe:** `probe-get cluster spclient:/connect-state/v1/cluster` shows which players Spotify lists (used to find
  problem 1).
