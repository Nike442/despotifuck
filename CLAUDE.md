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
Release tags (`v*-spike`) are only for Niko installing by hand; you don't need them.

Tests: Kotlin unit tests run in CI (`:app:testDebugUnitTest`); JS tests run locally with
`node --test "tools/adapter-test/*.test.mjs"`. Write the failing test first, as the existing history does.

## Debugging recipes
- App log: every line the app shows in its debug screen also goes to logcat with tag `DSF`:
  `adb logcat -d -s DSF > logs/dsf.txt`. Gecko engine: `adb logcat -d | grep -iE "gecko|DSF" > logs/gecko.txt`.
- Start the app: `adb shell am start -n io.github.nike442.despotifuck/.MainActivity`.
- Media sessions and which controllers are attached: `adb shell dumpsys media_session > logs/media_session.txt`.
- Notifications, including whether our status-bar chip got `FLAG_PROMOTED_ONGOING`:
  `adb shell dumpsys notification --noredact > logs/notification.txt`, then look at package `io.github.nike442.despotifuck`.
- Screenshot: `adb exec-out screencap -p > shots/name.png`, then view the PNG.
- Taps (only when Niko has asked you to drive the UI): `adb shell input tap X Y`. The screen is 1080×2340.

## Where things are
- `docs/superpowers/specs/2026-12-02-despotifuck-design.md`: original design. **Superseded parts:** the engine is
  GeckoView, not Android WebView. Desktop mode is used (the WebView desktop player never played; the mobile player
  limits free accounts to shuffle). Ad blocking = uBlock Origin (installed from AMO on first run) plus `assets/dsf-ext/`.
- `docs/spotify-adapter-notes.md`: everything learned about Spotify's web player, with dates. Read this first.
- `docs/spike/M0-checklist.md`: the spike's on-phone checklist.
- `app/src/main/java/.../engine/`: `GeckoEngine` (runtime, session, media session bridge, crash rebuild, uBlock install),
  `PlaybackService` (plain service: ad mute, skip throttle, chip), `SystemMediaSession` (Android's own
  `android.media.session.MediaSession` + hand-built MediaStyle card; Media3 was dropped 2026-12-08 for the watch),
  `LiveChip` (Android 16 Live Update), `SystemMediaState`/`PlayerCommand`/`PageMessage`/`AdDetector`/`CommandThrottle`
  (pure, unit-tested).
- `app/src/main/assets/dsf-ext/`: built-in extension: `rules.txt` (extra blocks; **never** block
  `adstudio-assets.scdn.co`, as the player hangs), `background.js` (blocking, `sp_dc` login check, `trace` during ads).

## Status (2026-12-08)
Working on the phone: login, picking specific songs, long screen-off playback, ads (uBlock + mute/skipAd, "almost
seamless"), notification card, lock-screen Now Bar, earbuds, page-process crash recovery, skip throttle,
**Galaxy Watch buttons** (fixed 2026-12-08 by dropping Media3 for the platform `MediaSession`; the log line
`diag: system command … from com.samsung.wearable.watch7plugin` shows each watch press arriving).
Known limit: the status-bar chip shows only the DF icon. Android does promote it (`FLAG_PROMOTED_ONGOING` set,
checked 2026-12-08), so the icon-only look is One UI's rendering, not ours. Not worth more time.

Open, in order:
1. The real app, milestone M1 (Spotify bridge + Library screens): plan in
   `docs/superpowers/plans/2026-12-08-m1-bridge-and-library.md`, waiting for Niko's review. Task 1 needs Niko for
   ~5 minutes of tapping in the web player. M2–M6 (search, now playing, home/history, local music, polish) are
   outlined at the end of that plan and each gets its own plan after M1.
