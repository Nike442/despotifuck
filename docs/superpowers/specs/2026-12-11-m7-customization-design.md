# M7: Customization (design)

Date: 2026-12-11. Status: approved by Niko (2026-12-11). Follows M6 (polish, `2026-12-10-m6-polish-design.md`).

## Intent

Niko wants to make DeSpotiFUCK his own and to stop the music from doing things he doesn't want. M7 adds a
**Customization** page to the Settings tab with four kinds of settings, all chosen by Niko in the design talk
(2026-12-11): the **background colours**, the **look of the bars** (frosted or solid), the **order of the tabs**, and two
**sound rules** (pause at zero volume, pause when headphones or earbuds disconnect).

Success: Niko opens Settings → Customization, changes something, and sees it at once; it is still that way after the
app restarts; turning the volume to zero pauses the song and turning it up resumes it; pulling out his earbuds never
leaves the song playing out of the speaker.

## Goals

1. **Customization page.** Settings tab → a **Customization** row → its own page (Back returns to Settings), with
   four sections in this order: **Look**, **Background**, **Tabs**, **Sound**.
2. **Look:** the mini-player and the tab bar are **Frosted** (as in M6) or **Solid**. Solid = the same dark plum, not
   see-through, with the same thin light edge. Default: Frosted.
3. **Background:**
   - A switch **Colours from the song**, on by default: the wash follows the playing song's cover (M6's behaviour).
   - When it is off, Niko picks his own gradient, which stays put: a list of about ten **ready-made gradients** to tap,
     and a **Custom** entry at the end that opens a colour picker for the **top colour** and the **colour under it**,
     with a live preview (Niko chose this: "C", ready-made list plus Custom).
   - Whatever colours are picked, they are darkened just enough for the grey text to stay readable, by the same rule
     as the song colours (contrast ≥ 4.5:1 with `#A9A3B0`, `SongWash.readable`). A gradient can't make the app
     unreadable. (Claude's call, told to Niko.)
   - The choice of gradient is kept when the switch is turned on and off again.
4. **Tabs:** a **Tab order** list of the four tabs (Home, Search, Library, Settings), each with up and down arrows to
   move it. The bar shows the tabs in that order. **The first tab is the app's starting point:** the app opens on it,
   and Back from another tab's root goes to it (today both are Home). Default: today's order. (Arrows and "first tab
   is the starting point" are Claude's proposals, told to Niko, not objected to.)
5. **Sound** (both switches on by default):
   - **Pause at zero volume:** when the media volume reaches zero while a song plays, the song pauses. When the
     volume goes above zero again, the song **resumes** (Niko) — but only if this rule paused it and nothing else
     happened since: if Niko pressed play or pause (in the app, the notification, the watch, the earbuds) in between,
     turning the volume up leaves things as they are. (The "only if" is Claude's call, told to Niko.)
     The promise to resume is also cancelled by (Claude's calls, from the builder check): the sound output changing
     (Android keeps a separate media volume for the speaker and for each pair of earbuds, so pulling out earbuds that
     were at zero must not start the song on the speaker, and plugging them in must not either); any play, pause, next
     or previous press from anywhere; the song being seen playing for any other reason; another app starting to play
     sound (turning the volume up for a video must not start the music over it); Log out; the switch being turned off;
     the service restarting; and **5 minutes** passing since the pause (Niko chose 5 minutes, so a volume key pressed
     in a pocket later, or turning the phone up while Spotify plays on the PC, doesn't start the song).
   - **Pause when headphones disconnect:** when the sound would move from headphones or earbuds (wired or Bluetooth)
     to the phone's speaker, the song pauses. It **stays paused** when they reconnect (like Spotify). (Told to Niko.)
   - Both work with the screen off and the app in the background.
6. Every setting applies at once and is kept across restarts. **Log out keeps them** (they are the app's settings,
   not the account's). (Claude's call.)

## Non-goals

- An Autoplay switch (Niko: "happy with Autoplay always on"; Spotify's own autoplay already runs).
- Melo's "Liquid glass" look (not wanted: only Frosted and Solid).
- Accent colour, fonts, text size, layouts, hiding tabs, a fifth tab (Niko: the tab **order** is "the only thing").
- Changing Now Playing's look (it keeps its own moving video and cover look from M3).
- Resuming when headphones reconnect.
- Local music (M5 stays skipped).

## Anti-goals

- Text that's hard to read, under any combination of settings.
- A setting that silently goes back to its default after a restart or an app update.
- Music suddenly playing that Niko didn't ask for (the volume rule resuming after he paused it himself; earbuds
  reconnecting).
- Stutter or a flash of the wrong colours when the app opens.
- Breaking the watch, earbuds, notification or Now Bar controls.

## Constraints

- Everything in CLAUDE.md's ground rules (only this app's package; `adb install -r`; push to main; no account data in
  logs; Claude asks before anything that needs Niko on the phone).
- On Niko's phone Android's window blur is off system-wide (M6 finding), so sheets and the Log out dialog are a deep
  tint either way: Frosted vs Solid shows on the tab bar and the mini-player only. The design accepts this.
- Panel text must keep ≥ 4.5:1 over a white cover in Frosted (M6's `PanelColors` test) and over the solid plum in
  Solid.
- The sound rules live in the background service (`PlaybackService`), and press pause and play through its normal
  command path (`send`), so the skip throttle, the rebuild gate (M6) and the logs see them like any other press.
- No new libraries (the colour picker is drawn by the app).
- No song names, ids or search words in the logs; the sound rules log only what happened ("paused: volume at zero").

## Approaches

1. **Chosen: the app's own settings file and its own colour picker.** The settings are saved like the saved Home
   (`SharedPreferences` behind the existing `KeyValue` interface, a new file `dsf-settings`), read into one settings
   value the screens get from the app frame, and changed from the Customization page. The colour picker is drawn by
   the app: a hue bar and a shade square, with the preview of the gradient above them. No new code from outside; it
   matches the app's look; a few hundred lines.
2. **A ready-made colour picker library.** Faster to build and a nicer colour wheel, but one more outside library in
   Niko's app for one screen. Dropped: the picker is small enough to draw.
3. **Jetpack DataStore for the settings.** The newer way to store settings, but a new library and a different style
   from the rest of the app (which already uses `SharedPreferences` through `KeyValue`). Dropped.

Niko handed the how to Claude ("talks about outcomes"); approach 1 is Claude's pick.

## What the user sees (sketch)

```
Settings                         Customization
  Account …                        LOOK
  Customization          >           Bars          (•) Frosted  ( ) Solid
  Log out                          BACKGROUND
  Debug                              Colours from the song         [on ]
  DeSpotiFUCK  Version …             (when off:)  [plum][ocean][forest][sunset] … [Custom]
                                   TABS
                                     1 Home      ▲ ▼
                                     2 Search    ▲ ▼
                                     3 Library   ▲ ▼
                                     4 Settings  ▲ ▼
                                   SOUND
                                     Pause at zero volume          [on ]
                                       Turning the volume up plays again
                                     Pause when headphones disconnect [on ]
```

## Decided how (for the builder)

- Settings value: one immutable data class (look, song-colours switch, chosen gradient, custom colours, tab order,
  the two sound switches), read and written through a small store over `KeyValue`; unknown or broken saved values
  fall back to the defaults, per setting (an app update that adds a setting keeps the others).
- The wash: with the switch on, M6's `WashState`; with it off, the chosen gradient through `SongWash.readable`.
- The look: `Modifier.frosted` draws either the M6 frost or, for Solid, the plum at full strength with the same edge.
- Tabs: `Nav` takes the tab order; `start()` and `back()` use its first tab; the bar draws the tabs in order.
- Volume: the service watches the media volume (Android's volume settings change notice) and reads
  `AudioManager.getStreamVolume(STREAM_MUSIC)`; a pure rule decides pause / resume / nothing from the volume, whether
  the song plays, when the volume pause happened, and the cancelling events above, so it can be unit-tested. Another
  app's sound is seen through `AudioManager`'s playback callback; the output changing through its device callback.
- Headphones: the service listens for Android's "audio becoming noisy" broadcast while a song plays and sends pause.

## Left to the builder

- The exact ready-made gradients (about ten, each readable by the rule above) and their names.
- The colour picker's exact drawing, sizes and touch handling.
- Row styling, section headings and the wording of the small explanations under the switches.
- How the service learns the current settings (shared store read on change, or passed from the activity).
- Whether the live preview on the picker page is the real background behind it or a swatch.
