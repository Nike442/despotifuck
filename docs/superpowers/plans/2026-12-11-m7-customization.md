# M7 Customization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Customization page in the Settings tab: Frosted/Solid bars, the background from the song or Niko's own
gradient, the tab order, and two sound rules (pause at zero volume and resume within 5 minutes; pause when headphones
disconnect).

**Architecture:** One immutable `Customization` value, saved per setting in `SharedPreferences` "dsf-settings" through
the existing `KeyValue`, held by `AppShell` (screens read it) and read by `PlaybackService` at each sound event. The
sound rules are a pure `VolumeRule` driven by the service's Android listeners; every pause/play goes through
`PlaybackService.send`.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Android `AudioManager`; no new libraries.

**Spec:** `docs/superpowers/specs/2026-12-11-m7-customization-design.md` (approved by Niko 2026-12-11).

**Start after:** M6's Task 13 (phone check and docs) is done, so M6's fixes and M7 don't mix.

## Global Constraints

- No new libraries; the colour picker is drawn by the app.
- Any background colour shown passes `SongWash.readable` (contrast ≥ 4.5:1 with `#A9A3B0`); panel text keeps ≥ 4.5:1
  over a white cover in Frosted and over the solid plum in Solid.
- Defaults: Frosted; Colours from the song on; gradient "plum"; tabs Home, Search, Library, Settings; both sound
  switches on.
- Volume resume window: 5 minutes (`VOLUME_RESUME_MS = 300_000L`).
- Settings file `dsf-settings`; Log out keeps it; a broken or missing saved value falls back to its default alone.
- The sound rules press pause/play through `PlaybackService.send`; their log lines carry no song names or ids:
  `diag: volume at zero → paused`, `diag: volume up → playing again`, `diag: headphones gone → paused`.
- Now Playing keeps its look. Liquid glass, an Autoplay switch, accent colours and hiding tabs are out (spec non-goals).
- Phone: music plays only with Niko's OK; the phone's volume and earbuds are Niko's to change (CLAUDE.md: Claude
  doesn't touch phone settings), so the sound checks are his or done with his OK.

## Review Focus

1. Earbuds pulled out while the song is paused at zero volume (the speaker has its own volume above zero) → the song
   must not start on the speaker, whatever order Android reports the volume and the device change in. (Task 5
   `upOnAnotherOutput_cancels`.)
2. Niko presses pause (watch, earbuds, notification) after the volume pause, then turns the volume up → stays paused.
   (Task 5 `cancel_thenUp_doesNothing`.)
3. Settings saved by an older build (keys missing) or a broken value → each falls back to its default alone, the rest
   kept. (Task 1 `load_brokenValue_fallsBackForThatSettingOnly`.)
4. Settings moved first in the tab order → the app opens on Settings; Back from another tab's root goes to Settings;
   Back at Settings' root closes the app. (Task 4 `back_withSettingsFirst_goesToSettingsThenCloses`.)
5. A custom gradient of pure white (or top and under the same colour) → a readable wash whose lower colour is never
   lighter than its top. (Task 3 `backgroundWash_customWhite_isReadable`.)

---

### Task 1: The settings value and its store

**Files:**
- Create: `app/src/main/java/io/github/nike442/despotifuck/ui/settings/Customization.kt`
- Modify: `ui/theme/Frost.kt` (add `enum class PanelLook { FROSTED, SOLID }` there: it is the theme's concept)
- Test: `app/src/test/java/io/github/nike442/despotifuck/ui/settings/CustomizationTest.kt`

**Interfaces:**
- Produces:
  - `data class Customization(val look: PanelLook = PanelLook.FROSTED, val songColours: Boolean = true,
    val gradient: String = "plum", val customTop: Int = SongWash.Default.top, val customMid: Int = SongWash.Default.mid,
    val tabs: List<Tab> = Tab.entries, val pauseAtZero: Boolean = true, val pauseOnDisconnect: Boolean = true)`
  - `fun Customization.moveTab(tab: Tab, by: Int): Customization` (by = −1 up, +1 down; past an end: unchanged)
  - `class CustomizationStore(kv: KeyValue) { fun load(): Customization; fun save(c: Customization);
    companion object { const val FILE = "dsf-settings" } }`; keys `look`, `songColours`, `gradient`, `customTop`,
    `customMid`, `tabs` (enum names joined by `,`, valid only as an order of all four), `pauseAtZero`,
    `pauseOnDisconnect`.

- [ ] **Step 1: Write the failing tests**
  - `load_nothingSaved_isDefaults`: `CustomizationStore(MapKeyValue()).load() == Customization()`.
  - `saveThenLoad_keepsEverything`: a value with every field changed (SOLID, false, "ocean", two colours, tabs
    `[SETTINGS, HOME, SEARCH, LIBRARY]`, false, false) round-trips equal.
  - `load_brokenValue_fallsBackForThatSettingOnly`: kv has `look=WOBBLY`, `tabs=HOME,HOME,SEARCH,LIBRARY`,
    `customTop=x`, `songColours=maybe`, `pauseAtZero=false` → `Customization(pauseAtZero = false)`.
  - `moveTab_up_swapsWithTheOneAbove`: `Customization().moveTab(Tab.SEARCH, -1).tabs == listOf(SEARCH, HOME, LIBRARY,
    SETTINGS)`; `moveTab_down_swapsWithTheOneBelow` likewise for `(HOME, +1)`.
  - `moveTab_pastTheEnds_changesNothing`: `(HOME, -1)` and `(SETTINGS, +1)` return an equal value.
- [ ] **Step 2: Push the red commit.** Expected: CI fails, `Customization`/`CustomizationStore` unresolved.
- [ ] **Step 3: Implement** in `Customization.kt`.
- [ ] **Step 4: Push the green commit.** Expected: CI passes.
- [ ] **Step 5: Commit message** `feat: the customization settings and their store (dsf-settings)`.

### Task 2: The Customization page and the Look setting

**Files:**
- Create: `ui/settings/CustomizationScreen.kt`
- Modify: `ui/nav/Nav.kt` (`data object Customization : Route`), `ui/settings/SettingsScreen.kt` (a
  **Customization** row above Log out: subtitle "Colours, tabs and sound"), `ui/AppShell.kt`, `ui/theme/Frost.kt`,
  `ui/theme/PanelColors.kt`
- Test: `ui/nav/NavTest.kt`, `ui/theme/PanelColorsTest.kt`

**Interfaces:**
- Consumes: Task 1's `Customization`, `CustomizationStore`, `PanelLook`.
- Produces: `CustomizationScreen(custom: Customization, onChange: ((Customization) -> Customization) -> Unit,
  onCustomColours: () -> Unit)` (sections Look, Background, Tabs, Sound, in that order; Tasks 3–5 fill theirs);
  `val LocalPanelLook = staticCompositionLocalOf { PanelLook.FROSTED }` in `Frost.kt`;
  `PanelColors.SOLID = 0xFF1E1622.toInt()`. AppShell: `var custom by remember { mutableStateOf(store.load()) }`,
  changes go `custom = change(custom); store.save(custom)`, and `LocalPanelLook provides custom.look`.

- [ ] **Step 1: Write the failing tests**: `customization_isPushedFromSettings_backReturnsToSettings`
  (`Nav.start().select(Tab.SETTINGS).push(Route.Customization)`: tab SETTINGS; `back()!!.top == Route.Settings`);
  `panelText_readsOverSolid` (`SongWash.contrast(c, PanelColors.SOLID) >= 4.5` for white, `SECONDARY`, `SELECTED`).
- [ ] **Step 2: Push the red commit.** Expected: CI fails, `Route.Customization`/`PanelColors.SOLID` unresolved.
- [ ] **Step 3: Implement**: the route and row; the page with the Look section (Frosted / Solid, two choices, the
  chosen one marked); `Modifier.frosted` draws, for SOLID, `Color(PanelColors.SOLID)` with the same edge instead of
  the blur; empty Background/Tabs/Sound headings for later tasks.
- [ ] **Step 4: Push the green commit.** Expected: CI passes. Install; Settings → Customization → Solid: the tab bar
  and mini-player go solid at once and stay so after closing and reopening the app.
- [ ] **Step 5: Commit message** `feat: the Customization page (Settings → Customization) with Frosted or Solid bars`.

### Task 3: The background: song colours or Niko's own gradient

**Files:**
- Create: `ui/theme/Gradients.kt`, `ui/theme/Hsv.kt`, `ui/settings/CustomColoursScreen.kt`
- Modify: `ui/settings/Customization.kt` (`backgroundWash`), `ui/settings/CustomizationScreen.kt`,
  `ui/nav/Nav.kt` (`data object CustomColours : Route`), `ui/AppShell.kt` (the wash drawn from `backgroundWash`)
- Test: `ui/theme/GradientsTest.kt`, `ui/theme/HsvTest.kt`, `ui/settings/CustomizationTest.kt`

**Interfaces:**
- Consumes: Task 1's `Customization`; M6's `Wash`, `WashState`, `SongWash`.
- Produces:
  - `data class Preset(val id: String, val name: String, val wash: Wash)`;
    `object Gradients { val presets: List<Preset>; fun byId(id: String): Preset? }` — about ten, the first is
    `Preset("plum", "Plum", SongWash.Default)`; the others' colours are the builder's (each already readable).
  - `object Hsv { fun toArgb(h: Float, s: Float, v: Float): Int; fun of(argb: Int): FloatArray /* h 0..360, s, v 0..1 */ }`
  - `fun backgroundWash(c: Customization, song: WashState): Wash` in `Customization.kt`: song colours on →
    `song.shown`; off and `gradient == "custom"` → `SongWash.from(listOf(c.customTop, c.customMid))!!`; off and a
    known preset → its wash; unknown id → `SongWash.Default`.
  - `CustomColoursScreen(custom: Customization, onChange: ((Customization) -> Customization) -> Unit)`.

- [ ] **Step 1: Write the failing tests**
  - `presets_areAboutTen_withUniqueIds` (size in 8..12, ids distinct, first is plum = `SongWash.Default`).
  - `presets_areAllReadable` (for each: `readable(top) == top`, `readable(mid) == mid`, mid not lighter than top).
  - `toArgb_primaries` (`(0,1,1)` → `0xFFFF0000`, `(120,1,1)` → `0xFF00FF00`, `(240,1,1)` → `0xFF0000FF`, `(h,0,1)` →
    white, `(h,s,0)` → black); `of_roundTrips` (`0xFF5A1F33`, `0xFF1ED760`, `0xFF808080`: `toArgb(*of(c)) == c`).
  - `backgroundWash_songColoursOn_isTheSongs`, `backgroundWash_off_isThePreset` ("ocean" or the second preset's id),
    `backgroundWash_unknownPreset_isPlum`, `backgroundWash_customWhite_isReadable` (custom white/white: top's
    contrast with `#A9A3B0` ≥ 4.5, mid not lighter than top), `backgroundWash_keepsTheGradientWhenSwitchedBackOn`
    (off with "ocean" → on → off again: still the ocean wash).
- [ ] **Step 2: Push the red commit.** Expected: CI fails, `Gradients`/`Hsv`/`backgroundWash` unresolved.
- [ ] **Step 3: Implement**: the Background section (the switch "Colours from the song"; when off, a sideways row of
  preset swatches and a **Custom** tile, the chosen one ringed; tapping a preset sets `gradient`; Custom pushes
  `Route.CustomColours`); `CustomColoursScreen` (two swatches "Top" and "Under" choose which colour is edited; a hue
  bar and a shade square edit it through `Hsv`; every change sets `gradient = "custom"` and the colour; the page's own
  background is the live wash, so the preview is real); AppShell's wash colours come from
  `backgroundWash(custom, wash)` through M6's 500 ms animation.
- [ ] **Step 4: Push the green commit.** Expected: CI passes. Install; switch off → plum; tap presets (the background
  fades to each); Custom → drag the colours (the background follows); white stays readable; switch on → the song's
  colours; off → the last gradient back.
- [ ] **Step 5: Commit message** `feat: the background from the song or a chosen gradient (ready-made or custom)`.

### Task 4: The tab order

**Files:**
- Modify: `ui/nav/Nav.kt`, `ui/settings/CustomizationScreen.kt`, `ui/AppShell.kt` (`BottomBar` draws
  `custom.tabs` in order; `nav` starts with and follows the first tab)
- Test: `ui/nav/NavTest.kt`

**Interfaces:**
- Consumes: Task 1's `Customization.tabs`, `moveTab`.
- Produces: `data class Nav(val stack: List<Route>, val first: Tab = Tab.HOME)`; `Nav.start(first: Tab = Tab.HOME)`;
  `fun withFirst(tab: Tab): Nav`; `select` keeps `first`; `back()`: one screen back; from another tab's root → the
  first tab's root; null at the first tab's root.

- [ ] **Step 1: Write the failing tests**: `start_withSettingsFirst_opensSettings`;
  `back_fromAnotherTabsRoot_goesToTheFirstTab` (`Nav.start(Tab.SEARCH).select(Tab.HOME).back()!!.top ==
  Route.Search`); `back_atTheFirstTabsRoot_closes` (`Nav.start(Tab.SEARCH).back() == null`);
  `select_keepsTheFirstTab`; `withFirst_changesWhereBackLands`; `back_withSettingsFirst_goesToSettingsThenCloses`
  (start SETTINGS, select HOME, push a playlist: back → Home, back → Settings, back → null). The existing NavTest
  cases stay green unchanged.
- [ ] **Step 2: Push the red commit.** Expected: CI fails, `start(Tab)`/`withFirst`/`first` unresolved.
- [ ] **Step 3: Implement**: Nav; the Tabs section (the four tabs in order, each with ▲ and ▼; ▲ disabled on the first,
  ▼ on the last; a move calls `moveTab` and `nav = nav.withFirst(newFirst)`); the bar in `custom.tabs` order;
  `Nav.start(custom.tabs.first())` at launch and after Log out.
- [ ] **Step 4: Push the green commit.** Expected: CI passes. Install; move Search first: the bar reorders at once;
  close and reopen: the app opens on Search; Back from Home's root goes to Search, then closes the app.
- [ ] **Step 5: Commit message** `feat: the tab order, with the first tab as the app's starting point`.

### Task 5: The sound rules

**Files:**
- Create: `engine/SoundRules.kt`
- Modify: `engine/PlaybackService.kt`, `ui/settings/CustomizationScreen.kt`
- Test: `app/src/test/java/io/github/nike442/despotifuck/engine/SoundRulesTest.kt`

**Interfaces:**
- Consumes: Task 1's `CustomizationStore` (the service reads it at each event:
  `CustomizationStore(getSharedPreferences(CustomizationStore.FILE, MODE_PRIVATE).asKeyValue()).load()`).
- Produces:
  - `enum class SoundAction { PAUSE, PLAY, NONE }`; `const val VOLUME_RESUME_MS = 300_000L`
  - `class VolumeRule(private val windowMs: Long = VOLUME_RESUME_MS) { val pending: Boolean;
    fun volumeChanged(volume: Int, playing: Boolean, output: String, nowMs: Long, enabled: Boolean): SoundAction;
    fun cancel() }`: zero while playing and enabled → PAUSE and remember (time, output); above zero with a pending
    pause, not playing, the same output, within the window, enabled → PLAY; any other change with a pending pause
    (other output, too late, already playing, switched off) → cancel and NONE; zero again while pending → NONE, the
    first pause's time kept.
  - `fun pauseOnNoisy(enabled: Boolean, playing: Boolean): Boolean` (= both).
  - `PlaybackService.send(command: String, byRule: Boolean = false)`: `!byRule` → `volumeRule.cancel()`.

- [ ] **Step 1: Write the failing tests**: `zeroWhilePlaying_pauses`; `upWithinFiveMinutes_resumes` (at 299 999 ms →
  PLAY, then not pending); `upAfterFiveMinutes_doesNothing` (300 001 ms → NONE, not pending);
  `zeroWhilePaused_doesNothing`; `upOnAnotherOutput_cancels` (paused on "speaker", up on "bt" → NONE, not pending;
  then up on "speaker" → NONE); `cancel_thenUp_doesNothing`; `switchedOff_doesNothing` (zero while playing with
  `enabled = false` → NONE; a pending pause then up with `enabled = false` → NONE, not pending);
  `upWhileAlreadyPlaying_cancels`; `zeroAgainWhilePending_keepsTheFirstTime` (pause at 0, zero again at 200 000, up
  at 310 000 → NONE); `pauseOnNoisy_onlyWhenOnAndPlaying` (the four combinations).
- [ ] **Step 2: Push the red commit.** Expected: CI fails, `VolumeRule`/`SoundAction`/`pauseOnNoisy` unresolved.
- [ ] **Step 3: Implement**
  - `SoundRules.kt` as above.
  - The service, registered in `onCreate`, released in `onDestroy`: a `ContentObserver` on
    `Settings.System.CONTENT_URI` (descendants, main looper) reading `AudioManager.getStreamVolume(STREAM_MUSIC)` and
    calling `volumeChanged(volume, stats.playing, mediaOutput(), elapsedRealtime, custom.pauseAtZero)` only when the
    volume differs from the last seen; PAUSE → `send(PAUSE, byRule = true)` + log; PLAY → `send(PLAY, byRule = true)`
    + log. `mediaOutput()`: API 33+ the type and id of `getAudioDevicesForAttributes(USAGE_MEDIA)`'s first device,
    else `"default"`.
  - `ACTION_AUDIO_BECOMING_NOISY` receiver (`ContextCompat.registerReceiver`, `RECEIVER_NOT_EXPORTED`):
    `volumeRule.cancel()`; `pauseOnNoisy(custom.pauseOnDisconnect, stats.playing)` → `send(PAUSE, byRule = true)` + log.
  - `registerAudioDeviceCallback` (added or removed) → `volumeRule.cancel()`.
  - `registerAudioPlaybackCallback`: while `volumeRule.pending` and our song is paused, an active configuration with
    usage MEDIA or GAME is another app's sound → `cancel()`.
  - `onMedia`: playing becoming true → `cancel()`; `logOut` → `cancel()`.
  - The Sound section: "Pause at zero volume" (subtitle "Turning it up within 5 minutes plays again") and "Pause when
    headphones disconnect" (subtitle "Stays paused when they reconnect"), both switches.
- [ ] **Step 4: Push the green commit.** Expected: CI passes. Install. With Niko's OK to play music (the volume and
  earbuds are his to change, or Claude's with his OK): volume to zero → pauses; up within a minute → plays; to zero,
  wait 5+ minutes, up → stays paused; to zero, press pause on the watch, up → stays paused; earbuds out while playing →
  pauses on the speaker, back in → stays paused; earbuds out while paused at zero → nothing starts. Then read
  `adb shell dumpsys audio` while paused: if our own paused player still shows an active playback configuration,
  ledger a `Ruling:` and drop the other-app check (the 5 minutes cover it). If the observer never fires with the
  screen off, switch to the `android.media.VOLUME_CHANGED_ACTION` broadcast and ledger it.
- [ ] **Step 5: Commit message** `feat: pause at zero volume (plays again within 5 minutes) and when headphones disconnect`.

### Task 6: Phone check, then the docs

**Files:**
- Create: `docs/spike/M7-checklist.md`
- Modify: `docs/spotify-adapter-notes.md` (an "M7: Customization" section: the volume observer and playback-callback
  findings), `CLAUDE.md` (status; files: `ui/settings/Customization.kt`, `CustomizationScreen.kt`,
  `CustomColoursScreen.kt`, `theme/Gradients.kt`, `theme/Hsv.kt`, `engine/SoundRules.kt`; the Open list), `README.md`.

- [ ] **Step 1: Write the checklist** (who runs each): C1 Claude: Settings → Customization → Back; C2 Claude:
  Frosted/Solid, kept after a restart; C3 Claude: song colours off → presets, Custom, white readable, on and off
  again; C4 Claude: tab order, start tab and Back after a restart; C5 Niko (or Claude with his OK): volume to zero and
  back within 5 minutes; C6 Niko: after 5 minutes; C7 Niko: pause pressed between; C8 Niko: earbuds out while playing
  and back in; C9 Niko: earbuds out while paused at zero; C10 Niko: a video in another app after the volume pause;
  C11 Niko: Log out and back in keeps the customization.
- [ ] **Step 2: Run Claude's items**, logs to `logs/`, screenshots to `shots/`; fix what fails (each fix red → green).
- [ ] **Step 3: Hand Niko his items**; tick them as he reports.
- [ ] **Step 4: Docs**, then commit `docs: M7 checklist passed; notes and status`.
