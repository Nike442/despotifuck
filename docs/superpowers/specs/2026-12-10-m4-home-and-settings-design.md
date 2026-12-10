# DeSpotiFUCK M4: Home and Settings (design)

*Written 2026-12-10 with Niko. Builds on M1–M3b as they shipped (`CLAUDE.md`, `docs/spotify-adapter-notes.md`).
Replaces the M4 outline at the end of the M1 plan and the original design's Home/History/Settings sections
(`2026-12-02-despotifuck-design.md` §6.4): History is dropped, Home takes Spotify's own "recently played" tiles.*

## Why

When Niko opens DeSpotiFUCK, the first thing Niko wants to see is **the playlists**, and also **what was playing
lately**, the way Spotify's own Home shows it (Niko, 2026-12-10: "C is perfect, it will have the spotify feeling").
Today Home shows only the playlist grid, waits for the hidden player before showing anything, and its ··· menu
holds only Debug. There is no way to log out, see the account, or change autoplay without opening the web player.

## Goals (M4)

1. **Home, layout C** (the sketch Niko picked, `.superpowers/brainstorm/m4-home-layouts.html`, not committed):
   ```
   DeSpotiFUCK                         ···
   [▣ Liked Songs   ] [▣ More Life     ]
   [▣ Night walk    ] [▣ Giggs         ]     ← six small tiles, two columns,
   [▣ Zero Tolerance] [▣ DSF test      ]       no heading (as Spotify's Home)
   Your playlists
   ┌────────┐ ┌────────┐
   │ cover  │ │ cover  │                     ← today's two-column grid, unchanged
   └────────┘ └────────┘
   name       name
   ┌ mini-player ┐
   [ Home ] [ Search ] [ Library ]
   ```
   - The six tiles are **the tiles Spotify's own Home shows at its top**: mostly what was played lately, plus
     whatever Spotify mixes in (Niko picked this over a strict "recently played" list).
   - Each tile: a small square cover on the left, the name on the right, on a slightly lighter rounded background.
2. **Home opens at once**: the last Home (tiles and playlists) is kept on the phone and shown immediately when the
   app opens, then quietly replaced by Spotify's fresh answer.
3. **Settings**, a new screen opened from Home's ···:
   - **Account**: Niko's Spotify name and picture, and **Log out** (asks "are you sure?" first).
   - **Autoplay** on/off: Spotify's own account setting (when a playlist or album ends, keep playing similar songs),
     **only if** the recording shows Spotify keeps it as one value for the whole account. If the web player keeps it
     itself (its own storage, per player device, or inside each play command), M4 has no Autoplay row and autoplay
     stays as Spotify has it (Niko, 2026-12-10: "Drop the switch for now, keep it simple").
   - **Debug**: the screen that's in the ··· menu today.
   - **About**: the app's version.

## Non-goals

- **History** (every song played, by day): Niko doesn't need it (2026-12-10). The app records no plays.
- **Ad blocker on/off** and **Clear cache** from the original Settings list: debug-only / nothing worth clearing.
- **More customization in Settings** (Niko wants it, later): not in M4.
- Spotify's other Home sections (Made for you, Daily Mixes, Discover Weekly…): only the top tiles.
- "See all songs" for a search, local music (M5), the polish pass (M6).

## Anti-goals (would make M4 a failure even if it "works")

- **Playlists slower than today.** The playlist grid never waits for the tiles: either can show without the other.
- **Tiles that don't match Spotify.** If the app can't read Spotify's tiles reliably, it shows no tiles rather than
  a made-up list (and Claude tells Niko; the fallback is in Approaches).
- **Logging out by accident, or losing more than the login.** Log out needs the tap plus a confirmation. It clears
  only the Spotify login inside the app's engine: uBlock and its filters, the built-in extension, the app's install
  and the music engine stay as they are.
- **An autoplay switch that lies.** The switch shows the value read from Spotify; a flip that Spotify doesn't take
  flips back with a short message.
- **Breaking what works.** M1–M3b (Library, Search, Now Playing, playlists, Undo), the watch, Now Bar,
  notification, earbuds, ad muting and the "can't play" recovery all keep working.

## Constraints (carried from M1–M3b)

- All Spotify knowledge (operations, hashes, variables, hosts, answer shapes) lives in the extension
  (`assets/dsf-ext/`). Kotlin reads only our own `"v":1` format.
- Tests first (red CI, then green); JS tests locally. Builds only in GitHub Actions.
- **No personal data in the `DSF` log**: no names, titles, ids, tokens. Fixtures are synthetic; raw recordings stay
  in `logs/` and are never committed.
- The saved Home copy is kept only in the app's own storage on the phone and never sent anywhere.
- **Phone driving** (Niko's standing OK, 2026-12-10): before any tap or screenshot, check DeSpotiFUCK is the app in
  front (Niko may be using the phone). Account changes only as this spec allows (autoplay: see Decided).

## Approaches (where the six tiles come from)

| | Approach | Trade-off |
|---|---|---|
| **1** | **The tiles Spotify's own Home shows at its top** (the same request the web player's Home makes) | Exactly what Spotify shows, "the Spotify feeling"; Spotify mixes in things played often, not only the latest. |
| 2 | Spotify's strict "recently played" list | Only the latest things, newest first; plainer, and can differ a little from Spotify's own Home. |
| 3 | The app keeps its own list of what it played | Only knows plays inside DeSpotiFUCK; it's the History Niko dropped. Ruled out. |

**Chosen: 1** (Niko, 2026-12-10). If the recording shows it can't be read reliably (e.g. Spotify builds the tiles in
the page instead of getting them from a request), fall back to **2** and tell Niko.

## Decided

- **A recording session comes first** (as in M2, M3 and M3b). Claude drives Debug → Show web player
  (only with DeSpotiFUCK in front) and settles, with the extension asking Spotify itself:
  - the request behind Spotify's Home top tiles, and what kinds of items it returns;
  - the request for the account's name and picture;
  - how the web player reads its **Autoplay** setting and how it changes it, and whether it is one value for the
    whole account (else: no Autoplay row, see Goals). The recording flips it once and back
    right away, so Niko's account ends as it was, and Claude tells Niko when that happened.
  - **Not recorded: logging out** (it would wipe the login). Log out is built from GeckoView's own storage
    controls, and its phone check is done last, with Niko there to log back in.
- **The tiles** (*Claude's call*):
  - Up to six, in Spotify's order. Fewer if Spotify gives fewer; none hides the tile area.
  - Kinds the app can open (playlists, albums, artists, Liked Songs) are shown. Anything else Spotify puts there
    (podcasts, episodes, the DJ…) is skipped and the next item fills its place.
  - **Tapping a tile opens its page** (playlist, album, artist, Liked Songs), like a tile on Spotify's Home. It
    doesn't start playing by itself.
  - The tiles are asked for when the app opens and again whenever Home is shown after being away (e.g. coming back
    from Now Playing), at most once a minute; never on a timer.
- **Home opens at once** (*Claude's call*):
  - The saved copy holds what Home needs to draw: each tile's and each playlist's name, cover address, kind and
    Spotify address. It is replaced every time Spotify's fresh answer arrives.
  - If the fresh answer fails, the saved copy stays on screen, with a quiet one-line note and Retry (not an error
    box over the playlists). With no saved copy (first start, after Log out), Home behaves as today: a spinner,
    then the playlists.
  - Covers are drawn from the image cache the app already has when it can.
- **Settings** (*Claude's call*):
  - ··· on Home opens Settings directly (no menu). Debug moves into Settings as its last-but-one row, above About.
  - Rows, top to bottom: Account (picture, name), Autoplay (switch, with "Keep playing similar songs when a
    playlist or album ends" under it), Log out, Debug, About ("DeSpotiFUCK" and the version).
  - If Spotify's autoplay setting can't be read, the Autoplay row is hidden (not shown as "off").
  - If Spotify takes a change but the hidden player keeps the old behaviour until it reloads, the music is never
    stopped for it: the switch shows the new value at once, and the app reloads the hidden player the next time
    nothing is playing (or at the next start). The phone check judges the switch after that reload.
- **Log out** (*Claude's call*):
  - "Log out of Spotify? You'll need your password to log back in." with **Log out** / **Cancel**.
  - It stops the music, clears Spotify's cookies and site storage in the app's engine, and forgets the account's
    data the app kept on the phone: the saved Home copy and the "recently used" playlist order from M3b.
  - Then the login screen shows, as it does today when the login is missing.
- **Errors** look like the rest of the app: plain words, no codes; Debug → Copy log for details.

## Left to the builder

- Sizes, colours and spacing within the Melo look and `ui/theme/` (the sketch is a guide, not a spec). The tiles'
  look follows sketch C.
- Where the saved Home copy lives (a small file or the app's preferences), and its format, within "the app's own
  storage" and "replaced on every fresh answer".
- How Settings reads the account and autoplay (one call or two), within the extension-only rule.
- The exact wording of messages, within plain words.
- Whether the version text shows the build number too.

## After M4

M5 (On this device) and M6 (Polish) stay as outlined at the end of the M1 plan. Still wished for: "see all songs" for
a search; more customization in Settings (Niko, 2026-12-10), including the Autoplay switch if M4 had to leave it out.
