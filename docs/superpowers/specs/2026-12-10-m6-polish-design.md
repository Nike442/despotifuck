# DeSpotiFUCK M6: Polish (design)

*Written 2026-12-10 with Niko. Builds on M1–M4 as they shipped (`CLAUDE.md`, `docs/spotify-adapter-notes.md`).
Replaces the M6 outline at the end of the M1 plan. M5 (local music) was skipped by Niko. Customization choices
are a new **M7**.*

## Why

Niko uses DeSpotiFUCK every day and wants it to **look nice and polished**: "this is key". Melo, the app it
replaces, had frosted panels and a background coloured by the song playing; DeSpotiFUCK today has a fixed
plum-to-violet wash and plain panels (only Now Playing is frosted). Niko also wants two things Spotify has: **tap a
lyric line to jump there**, and **Settings as a tab of its own** instead of tucked behind ··· on Home. And the app
gets its own icon: a nod to the old Spotifuck, which was red and black instead of green and white.

What success looks like: Niko opens the app and it looks finished, the colours follow the music, and nothing he
uses day to day got slower or less reliable.

## Goals (M6)

1. **Frosted look** across the app (Niko chose Frosted over Liquid glass and Solid, 2026-12-10, from the sketch
   `.superpowers/brainstorm/m6-looks.html`).
2. **Colour from the song**: the background wash on every screen inside the app's frame takes its colours from the
   cover of the song playing, like Melo.
3. **Friendlier error screens** in the same style.
4. **Tap a lyric line to jump there**, like Spotify.
5. **Settings as a fourth tab** (Home, Search, Library, Settings).
6. **The new icon**: Niko's design, sketch **C** in `.superpowers/brainstorm/m6-icons.html`: a rounded square split
   down the middle, green on the left and red on the right, with a black middle-finger hand outlined in white in
   the middle.
7. **"See all songs"** for a search.
8. **The hidden player is rebuilt only when needed** after Android closes it in the background.
9. **M4's small leftovers** (the end of the notes' "Home and Settings" section).

## Non-goals

- **Choosing a style** (Liquid glass / Frosted / Solid), turning colour-from-the-song off, or any other
  customization: that is **M7**, in a customization section of Settings that M6 does not add yet (no empty
  "coming soon" row).
- Local music ("On this device", M5): skipped until Niko decides it's needed. Spotify playlists' local files stay
  greyed out.
- The Autoplay switch (the web player has no such setting).
- A Now Playing redesign: it already has its own frosted, cover-coloured look and keeps it.
- M3b's small leftovers (end of the notes' "Playlists" section) stay listed for later.
- Using Melo's code. Niko offered it (2026-12-10); not needed, and the look is drawn by this app itself.

## Anti-goals (would make M6 a failure even if it "works")

- **Spotify branding** in the icon or anywhere: no Spotify logo, green circle, sound waves or wordmark. The icon's
  green is a colour only.
- **Text that's hard to read**: white text on a light or busy song colour. The wash must stay dark enough under
  text, whatever the cover.
- **Stutter**: scrolling Home, a long playlist or search results must stay as smooth as today with the blur on.
- **Playback getting less reliable**: the rebuild change must never leave a play press from the watch, earbuds,
  notification or Now Bar doing nothing, and must never stop music that is playing.
- **Lyrics that jump wrongly**: a tap on a line without timing must do nothing, not jump to the start.

## Constraints (carried from M1–M4)

- All Spotify knowledge (operations, hashes, variables, answer shapes) lives in the extension (`assets/dsf-ext/`).
  Kotlin reads only our own `"v":1` format.
- Tests first (red CI, then green); JS tests locally. Builds only in GitHub Actions.
- **No personal data in the `DSF` log**: no names, titles, ids, tokens. Fixtures are synthetic; raw recordings stay
  in `logs/` and are never committed.
- The phone is a Galaxy S23+ on Android 17 / One UI 8 (blur needs Android 12+; nothing older matters).
- **Phone driving** (Niko's standing OK, 2026-12-10): before any tap or screenshot, check DeSpotiFUCK is the app in
  front (Niko may be using the phone). Never tap Log out (Niko's check). Account changes only on the "DSF test"
  playlist.

## Approaches

Niko talked about the result and left the how to Claude ("Nothing to change, go ahead"):

| | How the frosted blur is drawn | Trade-off |
|---|---|---|
| **1** | **Haze** (`dev.chrisbanes.haze`), a small, widely used Compose add-on that blurs whatever is drawn behind a panel | Real frosted look over scrolling content with little code; one new dependency |
| 2 | Hand-made: copy the content behind each panel into a layer and blur it with Android's `RenderEffect` | No dependency, but fiddly (scrolling, sheets, dialogs) for the same result |
| 3 | Fake frost: see-through tinted panels, no blur | Cheapest, but doesn't look frosted, which is the point |

**Chosen: 1** (Claude's call, stated to Niko 2026-12-10).

| | Where the song's colours come from | Trade-off |
|---|---|---|
| **1** | **AndroidX Palette** on the cover bitmap the app already has (the one the mini-player shows) | Standard, small, picks pleasant colours; one new dependency |
| 2 | Own code averaging the cover's pixels | No dependency, but averages turn muddy (brown/grey) on colourful covers |

**Chosen: 1** (Claude's call, stated to Niko 2026-12-10).

## Decided

- **Frosted panels** (*Claude's call*, within Niko's choice):
  - Frosted: the mini-player, the tab bar, the bottom sheets (Add to playlist, the song menu, "which artist"),
    dialogs (Log out), dropdown menus and the Undo message. Look as in the sketch's "Frosted": a dark, slightly
    see-through tint over a strong blur of what's behind, with a faint light edge.
  - The screens' content runs **under** the mini-player and the tab bar (they float over it, so there is something
    to blur), and every list gets enough space at its end to scroll its last row above them.
  - Home's tiles keep their light see-through fill (no blur of their own).
  - Now Playing keeps its own look.
- **Colour from the song** (*Claude's call*):
  - Applies to the wash at the top of every screen inside the app's frame (Home, Search, Library, Settings, the
    playlist / album / artist / Liked Songs pages). Not to Now Playing (it has its own).
  - The colours come from the cover of the song playing, through Palette. They are darkened as needed so white
    text over the wash always stays readable.
  - When the song changes, the wash fades to the new colours (about half a second), never flashes.
  - With nothing playing yet, or no cover, the wash is today's plum-to-violet.
  - During an ad, the wash keeps the last song's colours (the ad's picture is not used).
  - The colours are kept while paused, and come back with the next start only once a cover is known (no saved
    colour across restarts).
- **Error screens** (*Claude's call*):
  - Every screen or sheet that loads something shows failures the same way: a frosted card with one plain-language
    sentence (from `ErrorText`) and **Retry**; while retrying, Retry shows a small spinner and can't be tapped twice.
  - Every error code the extension or Kotlin can produce gets its own plain sentence; an unknown one reads
    "Something went wrong. Try again."
  - While the hidden player is still starting, screens say so ("Starting Spotify…") instead of a bare spinner.
  - Short messages become the app's own frosted message (*Claude's call*, after the builder check): Android's grey
    Toasts (Now Playing's messages, play failures in Search and on artist pages, the Add-to-playlist sheet's
    messages, including one shown after the sheet closes, "Couldn't log out", "Log copied") are replaced by the
    same frosted message the Undo message uses, shown by the app's frame so it outlives a closing sheet. Like the
    Undo message (M3b lesson), it sits where a tap landing just after it vanishes can't change anything, and a
    message without a button lets taps pass through to nothing harmful.
- **Lyrics tap** (*Claude's call*):
  - In timed lyrics (Spotify's or LRCLIB's), tapping a line jumps the song to the start of that line; the
    highlight moves at once. If the song was paused, it also starts playing.
  - Lines without timing (plain lyrics) don't react to taps.
  - It uses the same seek the seek bar uses.
- **Settings tab** (*Claude's call*):
  - The bottom bar becomes Home, Search, Library, Settings (a gear). Settings is today's Settings screen as the
    tab's first page; Debug opens from it as now.
  - ··· leaves Home.
  - Back and tab switching behave as for the other tabs (Back on the Settings tab's first page goes to Home).
- **The icon** (*Niko's design, sketch C; drawing details Claude's call*):
  - Launcher icon (also the round one): the split square, green left, red right, a black middle-finger hand
    outlined in white, drawn cleanly as a vector. Themed icons (One UI's single-colour icons) get the hand alone.
  - The status-bar icon and notification icon (single colour, drawn by Android) become the hand's outline, in
    place of today's "DF".
  - The app's name stays DeSpotiFUCK.
- **See all songs** (*Claude's call*):
  - Under the songs in a search's results, **See all** opens a page with every matching song, loading more as it
    scrolls (like a playlist). Tapping a song plays it as tapping it in search does today; the long-press menu
    works there too.
  - Back returns to the search with its words, results and scroll kept.
  - The request behind the web player's own "Songs" search tab is recorded first (Claude drives the web player, as
    for Home's tiles), and goes in the extension like every Spotify request.
- **Rebuild only when needed** (*Claude's call*; the idea is from the M1 check, notes "Memory pressure while
  paused"):
  - When Android closes **the page** (GeckoView's `onKill`/`onCrash`) **while nothing is playing and the app is in
    the background**, the app doesn't rebuild the player at once (that rebuild was itself closed again, four times in a minute). It
    notes that a rebuild is due.
  - The due rebuild happens when the app comes to the front, or when anything asks to play (the app's own buttons,
    a song tap, the watch, earbuds, notification, Now Bar). A play request then plays the last song at its spot,
    as the existing resume does.
  - While music is playing, Android closing the page is handled exactly as today (rebuild and resume at once).
  - **The sound part (`:media`) keeps today's handling** (*Claude's call*, after the builder check): Android's record
    can't tell a harmful close from Gecko's own harmless one, so the app still suspects it only once music fails (a
    play press that plays nothing within 4 s, or music stopping that nobody paused), then rebuilds and resumes.
    Putting that off would make many ordinary resumes slow.
  - The log says when a rebuild is put off and why it then happens, without names or ids.
- **M4's small leftovers** (*Claude's call*):
  - After Log out: the search is cleared, Now Playing forgets the old song, and the notification, Now Bar and watch
    show nothing until something new plays. Log out pauses through the service's own pause command.
  - If the logged-out check hasn't come 15 seconds after Log out, the app stops waiting and lets Home load again.
  - Settings keeps a name it already showed when a refresh of the account fails.
  - Home tile kinds the extension doesn't know are logged (`diag:` with the kind only).
  - `forgetAccount` uses the same "recent" key name as the playlist edits (one shared constant).
  - Tidying: the doc comment in `calls.js` back above `op()`, unused imports in M4's tests.
  - **Google backup off** (*Niko*, 2026-12-10): `allowBackup="false"` in the manifest, so neither the saved Home
    nor the engine's login goes into Android's automatic Google backup. A new or restored phone needs one fresh
    login; the phone in use keeps its login (an `adb install -r` keeps the app's data).

## Phone check (M6 checklist, written with the plan)

At least: the frosted panels look right and scrolling stays smooth on Home, a long playlist and search; the wash
follows three songs with different covers, stays readable on a very light cover, and holds during an ad; error
screens (Wi-Fi off) read well and Retry works; a lyric tap jumps and plays from pause, plain lyrics don't react;
the Settings tab and Back; the icon on the home screen, in the app drawer and in the status bar; See all songs to
the end of a long search; with the app in the background and paused, a page closed by Android is rebuilt only when
the app is opened or play is pressed on the watch, and the song then plays.

## Left to the builder

- The blur strength, tint and edge of the frosted panels, within the sketch's "Frosted" look.
- Which Palette colours to use and how much to darken them; the fade timing.
- The icon's exact vector drawing (it must read clearly at home-screen size).
- The plain sentence for each error code.
- How the put-off rebuild is wired between the service and the engine.
- The search operation, its variables and paging, from the recording.
- Task order and test names.

## After M6

**M7: customization**, in its own section of the Settings tab: Liquid glass / Frosted / Solid, colour from the song
on or off, and whatever else Niko wants to adjust (to be designed with him). Still listed: M3b's small leftovers.
