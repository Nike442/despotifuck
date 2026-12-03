# DeSpotiFUCK M0: Foundation and Spike Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Set up the private repo and an automatic APK build, then ship a bare test app that proves the hidden Spotify web player can log in, play DRM audio with ads blocked, and keep playing with the screen off through track changes, controlled from the notification and lock screen.

**Architecture:** A foreground `PlaybackService` owns one hidden `WebView` on `open.spotify.com` (desktop user-agent, Widevine granted, ad requests filtered). An injected `adapter.js` captures the page's `navigator.mediaSession` handlers and metadata and talks to Kotlin over a WebMessage channel. A minimal Media3 `SimpleBasePlayer` exposes that state to a `MediaSession`. A one-screen debug UI shows state, counters and the web view for login.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), AndroidX Media3 (`media3-session`), `androidx.webkit`, JUnit 4, Node 22 built-in test runner (`node --test`) for `adapter.js`, GitHub Actions with `gradle/actions/setup-gradle`, `softprops/action-gh-release`.

**Spec:** `docs/superpowers/specs/2026-12-02-despotifuck-design.md` (§6.2 engine, §6.7 build, §7 risks, §8 M0).

**Scope note:** This plan covers M0 only. The spec requires a stop-and-report after the spike, and the spike results decide the background-keepalive recipe and control mechanism. M1–M6 get their own plans afterwards.

## Global Constraints

- App label: `DeSpotiFUCK` (exact casing). applicationId: `io.github.nike442.despotifuck`.
- minSdk 26. compileSdk/targetSdk: latest stable at implementation time. Pin every version in `gradle/libs.versions.toml`.
- No Spotify logo, colors-as-branding or wordmark anywhere. The launcher icon for M0 is a plain placeholder (white "DF" on #3B1F3A).
- Repo: private `Nike442/despotifuck`, license GPL-3.0.
- **Builds run only on GitHub Actions.** The Claude workspace cannot reach Google Maven, Maven Central or Gradle downloads (checked 2026-12-02). Kotlin/Android code is verified by CI. `adapter.js` tests run locally with `node --test`.
- No Gradle wrapper jar is committed. CI installs Gradle via `setup-gradle` with an explicit `gradle-version`.
- Debug signing uses a **fixed keystore committed at `signing/debug.keystore`** (alias `androiddebugkey`, passwords `android`), so every build installs over the previous one. Release signing is deferred to M1.
- Desktop user-agent string lives in one constant: `SpotifyConfig.DESKTOP_UA`.
- All Spotify-specific selectors, hosts and paths live in `app/src/main/assets/adapter.js` (config block at the top) and `app/src/main/assets/adblock/rules.txt`. Nowhere else.
- Never block the audio CDN or the core page/API hosts (`open.spotify.com`, `*.spotifycdn.com`, `api-partner.spotify.com`, `*.scdn.co`, `audio-*.spotify.com`, `*.akamaized.net` audio paths).

## Review Focus

1. **Screen off for 30+ minutes across track changes**: playback must continue. Covered by checklist item C3 (manual, Task 5). It can't be unit-tested.
2. **Spotify page sends an unexpected or malformed message** (after a site update): the app ignores it and keeps running. Test `parse_malformedJson_returnsNull` and `parse_unknownType_returnsNull` (Task 3).
3. **Logged out or session expired**: the app shows "Log in" instead of a blank, silent player. Test `reportsLoggedOutOnLoginPage` (Task 3, JS).
4. **Weird or empty URLs reaching the ad filter**: never crash, never block. Test `shouldBlock_garbageUrl_returnsFalse` (Task 2).
5. **Another app takes audio (call, YouTube) or the network drops mid-song**: the app pauses cleanly and recovers without crashing. Checklist items C6/C7 (Task 5).

---

### Task 1: Repo, project skeleton and CI build

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/io/github/nike442/despotifuck/MainActivity.kt`, `app/src/main/res/values/strings.xml`, `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` (+ background/foreground drawables)
- Create: `signing/debug.keystore` (generated locally with `keytool`)
- Create: `.github/workflows/build.yml`, `.gitignore`, `LICENSE` (GPL-3.0 text), `README.md`
- Test: `app/src/test/java/io/github/nike442/despotifuck/SmokeTest.kt`

**Interfaces:**
- Produces: a Gradle module `:app` that later tasks add to. The `debug` build type is signed with `signing/debug.keystore`. CI task names are `:app:testDebugUnitTest` and `:app:assembleDebug`.

- [ ] **Step 0: Get the repo.** If `gh repo create Nike442/despotifuck --private` fails (the workspace `gh` token was invalid on 2026-12-02), ask Niko to create an **empty private repo named `despotifuck`** on github.com (no README), then attach it with `add_repo` (owner `Nike442`, repo `despotifuck`, access `push`) and set it as `origin` for `/home/claude/despotifuck`.
- [ ] **Step 1: Write `SmokeTest.appLabel_isExact`**, asserting `"DeSpotiFUCK" == AppInfo.LABEL`.
- [ ] **Step 2: Implement `object AppInfo { const val LABEL = "DeSpotiFUCK" }`** in `AppInfo.kt`, the Gradle files (Compose enabled, Java 17 target, `signingConfigs.debug` pointing at `../signing/debug.keystore`), and a `MainActivity` that renders `Text(AppInfo.LABEL)`. `strings.xml` `app_name` = `DeSpotiFUCK`.
- [ ] **Step 3: Generate the keystore:** `keytool -genkeypair -v -keystore signing/debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"`
- [ ] **Step 4: Write `build.yml`**: on push to any branch, tag `v*`, and `workflow_dispatch`. Steps: checkout → `actions/setup-java` (temurin 17) → `gradle/actions/setup-gradle` with a pinned `gradle-version` → `gradle :app:testDebugUnitTest :app:assembleDebug` → upload `app/build/outputs/apk/debug/*.apk` as artifact `DeSpotiFUCK-debug`. On `v*` tags, also rename the APK to `DeSpotiFUCK-${tag}.apk` and publish it with `softprops/action-gh-release` (`permissions: contents: write`).
- [ ] **Step 5: Commit and push** (`git add -A && git commit -m "chore: project skeleton, CI build, design docs"`, then `git push -u origin main`).
- [ ] **Step 6: Verify CI.** Run: `gh run watch` (or the Actions page through the `gh` API). Expected: the workflow succeeds, `SmokeTest` passes, and the `DeSpotiFUCK-debug` artifact exists.

### Task 2: Ad filter

**Files:**
- Create: `app/src/main/java/io/github/nike442/despotifuck/engine/AdFilter.kt`
- Create: `app/src/main/assets/adblock/rules.txt`
- Test: `app/src/test/java/io/github/nike442/despotifuck/engine/AdFilterTest.kt`

**Interfaces:**
- Produces: `class AdFilter(rules: List<String>)` with `fun shouldBlock(url: String): Boolean` and `companion object { fun fromAsset(context: Context): AdFilter }`. Rule syntax, one per line: `host:<domain>` blocks that domain and all its subdomains. `path:<host>|<pathPrefix>` blocks URLs on that exact host whose path starts with the prefix. `#` starts a comment.

- [ ] **Step 1: Write the failing tests** in `AdFilterTest`, using `AdFilter(listOf("host:doubleclick.net", "path:spclient.wg.spotify.com|/ads/", "path:spclient.wg.spotify.com|/ad-logic/"))`:
  - `shouldBlock_subdomainOfBlockedHost` → `https://pubads.g.doubleclick.net/gampad/ads` is `true`
  - `shouldBlock_adPathOnSpclient` → `https://spclient.wg.spotify.com/ads/v1/ads/hpto` is `true`
  - `allows_nonAdPathOnSpclient` → `https://spclient.wg.spotify.com/connect-state/v1/devices` is `false`
  - `allows_corePage` → `https://open.spotify.com/playlist/abc` is `false`
  - `allows_lookalikeHost` → `https://notdoubleclick.net/x` is `false`
  - `shouldBlock_garbageUrl_returnsFalse` → `""`, `"not a url"`, `"data:text/plain,hi"` are all `false`
  - `parsesCommentsAndBlankLines` → rules `listOf("# c", "", "host:ads.example")` block `https://ads.example/` and nothing else
- [ ] **Step 2: Commit and push. Expected:** CI fails at `AdFilterTest` (unresolved `AdFilter`).
- [ ] **Step 3: Implement `AdFilter`** with `java.net.URI` parsing inside `try/catch`. A null host means `false`. Host match is equality or `endsWith(".$domain")`.
- [ ] **Step 4: Write the seed `rules.txt`**: `host:doubleclick.net`, `host:googlesyndication.com`, `host:adeventtracker.spotify.com`, `host:ads-fa.spotify.com`, `path:spclient.wg.spotify.com|/ads/`, `path:spclient.wg.spotify.com|/ad-logic/`, `path:spclient.wg.spotify.com|/desktop-update/`. The header comment says it's a seed list to be tuned during the spike (Task 5) and must never include the audio CDN or the hosts in Global Constraints.
- [ ] **Step 5: Commit and push. Expected:** CI green, all `AdFilterTest` pass.

### Task 3: Page adapter and the message format

**Files:**
- Create: `app/src/main/assets/adapter.js`
- Create: `tools/adapter-test/adapter.test.mjs`, `tools/adapter-test/fake-page.mjs`
- Create: `app/src/main/java/io/github/nike442/despotifuck/engine/PageMessage.kt`
- Test: `app/src/test/java/io/github/nike442/despotifuck/engine/PageMessageTest.kt`

**Interfaces:**
- Produces (JS → Kotlin, JSON strings on the WebMessage object named `DSF`):
  - `{"v":1,"type":"state","title":string,"artist":string,"album":string,"artUrl":string|null,"playing":bool,"positionMs":number,"durationMs":number,"isAd":bool}`
  - `{"v":1,"type":"auth","loggedIn":bool}`
  - `{"v":1,"type":"log","msg":string}`
- Produces (Kotlin → JS): `DSF.postMessage` replies `{"cmd":"play"|"pause"|"next"|"prev"}`. `adapter.js` invokes the captured `navigator.mediaSession` handler for `play`/`pause`/`nexttrack`/`previoustrack`. If none is captured, it clicks the configured `data-testid` button.
- Produces (Kotlin): `sealed interface PageMessage { data class State(...): PageMessage; data class Auth(val loggedIn: Boolean): PageMessage; data class Log(val msg: String): PageMessage }` and `object PageMessageParser { fun parse(json: String): PageMessage? }`. State fields mirror the JSON exactly (`artUrl: String?`, `positionMs: Long`, `durationMs: Long`).
- `adapter.js` exports for Node tests via `if (typeof module !== "undefined") module.exports = { install }`. `install(window, post)` is the entry point. In the browser it calls `install(window, m => DSF.postMessage(JSON.stringify(m)))`.

- [ ] **Step 1: Write the failing JS tests** in `adapter.test.mjs`, using `fake-page.mjs` (a fake `window` with `navigator.mediaSession`, `document.querySelector`, `location`, and a fake clock):
  - `capturesMediaSessionHandlers`: the page calls `setActionHandler("nexttrack", fn)`, then the command `{cmd:"next"}` calls `fn` once
  - `fallsBackToButtonClick`: with no handler captured, `{cmd:"next"}` clicks the element matching config `selectors.next`
  - `emitsStateOnMetadataChange`: setting `navigator.mediaSession.metadata = {title:"T",artist:"A",album:"B",artwork:[{src:"u"}]}` posts a `state` message with `title:"T"`, `artist:"A"`, `album:"B"`, `artUrl:"u"`
  - `reportsLoggedOutOnLoginPage`: `location.hostname = "accounts.spotify.com"` posts `{type:"auth",loggedIn:false}`
  - `flagsAdWhenConfiguredMarkerPresent`: the element matching `selectors.adMarker` exists, so the next `state` has `isAd:true`
  - `ignoresUnknownCommand`: `{cmd:"explode"}` throws nothing and posts a `log` message
- [ ] **Step 2: Run** `node --test tools/adapter-test/`. Expected: FAIL (no `adapter.js`).
- [ ] **Step 3: Implement `adapter.js`**: a config block at the top (`selectors: { next, prev, playPause, adMarker, loginButton }`, starting from `[data-testid="control-button-skip-forward"]`, `[data-testid="control-button-skip-back"]`, `[data-testid="control-button-playpause"]`, `[data-testid="context-item-info-ad-subtitle"]`, `[data-testid="login-button"]`, each commented "verify in spike"). Wrap `navigator.mediaSession.setActionHandler` to record handlers, intercept the `metadata` and `playbackState` setters, find the playing `<video>`/`<audio>` element for position and duration, post `state` on change plus every 1000 ms while playing, and post `auth` on load and on URL change.
- [ ] **Step 4: Run** `node --test tools/adapter-test/`. Expected: all 6 PASS.
- [ ] **Step 5: Write the failing Kotlin tests** in `PageMessageTest`: `parse_state_allFields` (the full JSON example above maps to equal `State`), `parse_state_nullArt` (`"artUrl":null` gives `artUrl == null`), `parse_auth`, `parse_malformedJson_returnsNull` (`"{"`), `parse_unknownType_returnsNull` (`{"v":1,"type":"zzz"}`), `parse_missingField_returnsNull` (state without `title`), `parse_wrongVersion_returnsNull` (`"v":2`).
- [ ] **Step 6: Implement `PageMessageParser.parse`** with `org.json.JSONObject` (add `testImplementation("org.json:json:<pinned>")` so it runs in JVM tests), catching all exceptions and returning `null`.
- [ ] **Step 7: Commit and push. Expected:** CI green. Locally, `node --test` is green.

### Task 4: Spike engine, service and debug screen

**Files:**
- Create: `engine/SpotifyConfig.kt`, `engine/SpotifyWebViewFactory.kt`, `engine/SpikePlayer.kt`, `engine/PlaybackService.kt` (all under `app/src/main/java/io/github/nike442/despotifuck/`)
- Create: `ui/SpikeScreen.kt`. Modify: `MainActivity.kt`, `AndroidManifest.xml`
- Test: `app/src/test/java/io/github/nike442/despotifuck/engine/SpikePlayerStateTest.kt`

**Interfaces:**
- Consumes: `AdFilter.fromAsset`, `AdFilter.shouldBlock` (Task 2). `PageMessageParser.parse` and `PageMessage.*` (Task 3). The `adapter.js` asset.
- Produces:
  - `object SpotifyConfig { const val HOME_URL = "https://open.spotify.com/"; const val DESKTOP_UA: String /* current desktop Chrome on Windows */ }`
  - `object SpotifyWebViewFactory { fun create(context: MutableContextWrapper, filter: AdFilter, onMessage: (PageMessage) -> Unit, onBlocked: (String) -> Unit): WebView }`. Settings: JS on, DOM storage on, `mediaPlaybackRequiresUserGesture = false`, UA = `DESKTOP_UA`, third-party cookies on. `onPermissionRequest` grants only `RESOURCE_PROTECTED_MEDIA_ID`. `shouldInterceptRequest` returns an empty 204 `WebResourceResponse` when blocked. `adapter.js` is injected with `WebViewCompat.addDocumentStartJavaScript(…, setOf("https://open.spotify.com", "https://accounts.spotify.com"))`, with the listener registered via `WebViewCompat.addWebMessageListener(… "DSF" …)`. Renderer priority is `RENDERER_PRIORITY_IMPORTANT`.
  - `class SpikePlayer(looper: Looper, send: (String) -> Unit) : SimpleBasePlayer` with `fun onPageState(s: PageMessage.State)`. `getState()` maps title/artist/art into `MediaMetadata`, `playing` into `playWhenReady` + `STATE_READY`, and position/duration. `handleSetPlayWhenReady` / `handleSeekToNext` / `handleSeekToPrevious` call `send("""{"cmd":"…"}""")`.
  - `class PlaybackService : MediaSessionService` owns the single `WebView` (inside a `MutableContextWrapper` on the application context), `SpikePlayer` and `MediaSession`, holds a `PARTIAL_WAKE_LOCK` while `playing == true`, and never calls `webView.onPause()`/`pauseTimers()`. It exposes a `StateFlow<SpikeStats>` via a local binder: `data class SpikeStats(val title: String, val artist: String, val playing: Boolean, val loggedIn: Boolean?, val trackChanges: Int, val trackChangesScreenOff: Int, val adsSeen: Int, val requestsBlocked: Int, val log: List<String>)` (log capped at 200 lines).
  - `SpikeScreen`: shows the stats, Prev/Play-Pause/Next buttons, a **Battery: set Unrestricted** button (opens `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` for the app), and a **Show web player** toggle that re-parents the service's WebView into the screen (swapping the `MutableContextWrapper` base to the Activity while shown and back to the application context when hidden). When `loggedIn == false`, show a large **Log in** button that shows the web player.
- Manifest: permissions `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`, `POST_NOTIFICATIONS`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`. The service has `foregroundServiceType="mediaPlayback"` and the `androidx.media3.session.MediaSessionService` intent filter.

- [ ] **Step 1: Write the failing tests** in `SpikePlayerStateTest` (Robolectric is not needed: test the pure mapping function `SpikePlayer.toPlayerSnapshot(s: PageMessage.State): PlayerSnapshot`, extracted for this purpose, `data class PlayerSnapshot(val title: String, val artist: String, val artUri: String?, val playWhenReady: Boolean, val positionMs: Long, val durationMs: Long)`):
  - `snapshot_mapsFields` (all fields carried over)
  - `snapshot_negativeOrZeroDuration_becomesUnknown` (`durationMs = 0` gives `C.TIME_UNSET`)
  - `snapshot_positionClampedToDuration` (`positionMs > durationMs` gives `positionMs == durationMs`)
- [ ] **Step 2: Implement** the interfaces above, plus `toPlayerSnapshot` in `SpikePlayer`'s companion.
- [ ] **Step 3: Track counting rule:** increment `trackChanges` when `(title, artist)` differs from the previous non-ad state. Also increment `trackChangesScreenOff` when `PowerManager.isInteractive == false`. Increment `adsSeen` on each transition into `isAd == true`. While `isAd` is true, also post `{"cmd":"next"}` once as the in-page fallback (spec §6.2).
- [ ] **Step 4: Commit and push. Expected:** CI green (all unit tests from Tasks 1–4).

### Task 5: Spike release and Niko's test run

**Files:**
- Create: `docs/spike/M0-checklist.md`
- Create: `docs/spotify-adapter-notes.md` (start the notes file the spec §6.2 requires)

**Interfaces:**
- Consumes: the whole M0 app.

- [ ] **Step 1: Write `M0-checklist.md`** in plain English for Niko (no jargon). It explains how to download `DeSpotiFUCK-v0.0.1-spike.apk` from the Releases page on his phone and install it, then lists these checks, each with "what you should see" and a ✅/❌ box:
  - C1 Log in (use email code if Google doesn't work), status shows "Logged in"
  - C2 Show web player → play one of your playlists → hide web player, music keeps going
  - C3 Lock the phone for 30+ minutes, then check "Track changes with screen off" ≥ 5 and that the music never stopped
  - C4 Notification, lock screen, **Now Bar** and **watch** each show the song and can pause and skip
  - C5 "Ads seen" count after 30 minutes, and whether you heard any ad audio
  - C6 Play a YouTube video, the music pauses. Close it, then press play, the music resumes
  - C7 Airplane mode for 1 minute mid-song, then off. The app doesn't crash and play works again
  - C8 Skip 10 times quickly. Note whether Spotify ever blocks skipping
  - C9 Tap "Battery: set Unrestricted" and allow it
  - At the end: "Screenshot the status screen and send it to Claude."
- [ ] **Step 2: Write the initial `spotify-adapter-notes.md`**: the selectors, hosts and paths in use and their source ("seed, unverified"), plus a section "Findings from M0" to fill in.
- [ ] **Step 3: Tag and push:** `git tag v0.0.1-spike && git push origin v0.0.1-spike`. **Expected:** the Actions run publishes Release `v0.0.1-spike` with `DeSpotiFUCK-v0.0.1-spike.apk` attached.
- [ ] **Step 4: Hand off to Niko:** send the Release link and the checklist, and **stop**. Wait for his results.
- [ ] **Step 5: Record results.** Fill in "Findings from M0" with the checklist results and anything fixed in `adapter.js` or `rules.txt` during the run (each fix is a commit plus a new `v0.0.x-spike` tag). Then report to Niko: go/no-go for M1, and any spec changes the findings force (keepalive recipe, control mechanism, free-tier limits).
