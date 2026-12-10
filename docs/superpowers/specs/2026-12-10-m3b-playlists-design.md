# M3b: playlists from the player — design

*Written 2026-12-10 with Niko. Builds on M3 as it shipped (`2026-12-09-m3-now-playing-design.md`, whose Non-goals
listed M3b), on M1/M2 (`CLAUDE.md`) and on `docs/spotify-adapter-notes.md`.*

## Why

Niko's playlists are where his favourite songs live. In his words (2026-12-10): when a song is really good it goes
into one of his playlists and "sits there forever" until he gets bored of it or just wants it gone. He usually gets
bored **while the song is playing**, and sometimes clears songs out while looking through a playlist. Today the app
can play his playlists but can't change them, so he still needs Spotify or Melo for this. Also, Spotify's
"Recommended songs" under his own playlists are how he finds new songs: when one catches his eye he **adds it to the
playlist right there**. Success: Niko adds, removes and discovers songs for his playlists without leaving the app.

## Goals (M3b)

1. **"+" on Now Playing**, next to the title (left of the lyrics button, Melo's place), opens **Add to playlist**: a
   sheet with the song's cover and title on top, then the playlists Niko can change. A **tick** marks each one that
   already holds the song.
   - Tap an unticked playlist: the song is added to it.
   - Tap a ticked playlist: the song is removed from it.
   - The ticks come from Spotify, not from the app's memory.
   - Playlists he used most recently come first.
   - "Done", Back or a swipe down closes it.
2. **Undo** for every add or remove: a short message at the bottom ("Removed from Gym" · **Undo**). A slip never
   costs him a song he loves.
3. **Long-press any song row** (playlist, album, Liked Songs, search results, an artist's popular songs, the
   suggestions) opens a menu for that song:
   - **Add to playlist**: the same sheet as "+".
   - **Remove from this playlist**: only inside a playlist he can change. The row disappears at once, with Undo.
   - **Remove from Liked Songs**: only inside Liked Songs (Niko, 2026-12-10). The same as tapping ♡ off on Now
     Playing; the row disappears at once, with Undo. Undo likes the song again, which puts it back at the **top**
     of Liked Songs (Spotify orders it by when a song was liked), not at its old spot.
   - **Go to artist** (a choice when the song has several artists) and **Go to album**: the M2 pages. This was on
     the wish list after M2 ("open a song's artist or album from its row").
4. **Recommended songs** under each playlist he can change (not under Liked Songs), after the last song:
   - "Recommended songs · Based on what's in this playlist", about 10 of Spotify's own suggestions for that playlist.
   - **⊕** adds the song to that playlist: it joins the list above and leaves the suggestions, with Undo.
   - **Tapping the song** plays it (as a song from search does) so he can try it first.
   - **Refresh** brings a new batch, without the ones already shown.

## Non-goals

- **Editing the queue, "Add to queue", "Play next"**: Niko never used the queue (2026-12-10). He skips, or starts
  another playlist. The queue stays look-only as in M3.
- Making, renaming or deleting playlists; reordering songs inside a playlist; adding to playlists he can't change.
- **Liked Songs in the Add to playlist sheet**: the ♡ next to it already does that (*Claude's call*).
- **A search box in the sheet** (*Claude's call*): the list scrolls. Add one later if his list turns out long.
- The "+" doesn't change its look when the song is already in a playlist (*Claude's call*). The ticks in the sheet
  tell him, and the screen makes no extra call per song.

## Anti-goals (would make M3b a failure even if it "works")

- **The wrong song or playlist changed.** Every change uses the exact Spotify id of the song and the playlist.
  - A sheet opened from Now Playing stays tied to the song that was playing when it opened, and its title is shown
    at the top. If the song changes while the sheet is open, a tap still acts on the song Niko meant.
  - A sheet or menu opened from a row acts on that row's song.
- **Ticks that lie.** Until Spotify answers, the sheet shows a loading state, never a guessed tick. If Spotify
  refuses a change, the tick or row goes back as it was and a short message says it didn't work, as M3's ♡ does.
- **Doubled songs.** A fast double tap must not add the song twice: a row is busy while its change is being sent.
- **Losing a song by accident.** A removal needs one deliberate tap: on a ticked row, or on the menu's "Remove…".
  Every removal shows Undo.
- **The music stops or jumps.** None of this touches playback, except tapping a suggestion to play it.
- **Breaking what works.** M1–M3 screens, the watch, Now Bar, notification, earbuds, ad muting and the
  "can't play" recovery all keep working.

## Constraints (carried from M1–M3)

- All Spotify knowledge (operations, hashes, variables, hosts, answer shapes) lives in the extension
  (`assets/dsf-ext/`). Kotlin reads only our own `"v":1` format.
- Tests first (red CI, then green); JS tests locally. Builds only in GitHub Actions.
- **No personal data in the `DSF` log:** no playlist names, song titles, ids, tokens. Fixtures are synthetic; raw
  recordings stay in `logs/` and are never committed.
- **M3b changes Niko's playlists**, the second kind of change to his account after the ♡.
  - Try it on the phone only with his OK.
  - The recording and the first phone checks use a **throwaway playlist he makes** for the purpose.
  - Nothing ever changes a playlist without his tap.
- The recently-used order is kept on the phone (playlist ids only, the app's own storage) and never sent anywhere.

## Approaches (how "+" knows which playlists hold the song)

| | Approach | Trade-off |
|---|---|---|
| **A** | **Ask Spotify when the sheet opens**, as its own "Add to playlist" list does | Always right, even after a change made in another app; one call per opening. Depends on Spotify's answer carrying the ticks. |
| B | The app reads every song of every playlist once and remembers them | Works without Spotify's ticks; slow the first time, many requests for big playlists, out of date after changes elsewhere. |
| C | No ticks: "+" only adds ("Already in Gym" if it's there); removing only by long-press inside the playlist | Simplest; but works against Niko's main habit (getting bored while the song plays). |

**Chosen: A** (Niko, 2026-12-10), with B as the fallback if the recording shows Spotify's answer has no ticks.

Spotify's page code (saved during M2, `logs/m2-bundles/`) supports A:
- `editablePlaylists` is asked with `uris: [the song]`, and each item in its answer carries a `curates` flag (the
  tick), plus `pinned`. Items can be playlists, folders and Liked Songs.
- The same code has `addToPlaylist`, `removeFromPlaylist`, `applyCurations(V2)`/`curateItems` (batch saves, likely
  what the ticks use) and the suggestions service: `POST /extendp/` with
  `{playlistURI, trackSkipIDs, numResults: 10}` → `recommendedTracks` (id, name, album, artists…).
- Only a recording settles which requests the page really sends.

## Decided

- **A recording session comes first** (as in M2 and M3), with Niko using Show web player on his throwaway
  playlist for about 10 minutes. It settles the request and answer for each of these:
  - opening a song's "Add to playlist" / "Save in" list: the playlists, their ticks, folders and order;
  - ticking and unticking a playlist there;
  - removing a song from inside the playlist (its ··· menu);
  - adding a recommended song;
  - Refresh on the recommendations.

  Free-account limits, if any, show up here too. Answers come from the extension asking Spotify itself, because it
  can't read the answers to the page's own requests (see the notes). Probing an add or remove on the throwaway
  playlist (e.g. putting a song back at a given spot) is also done there, with Niko's OK.
- **The playlists he can change** are the real playlists in Spotify's editable list: his own and collaborative
  ones (not its Liked Songs or folder items). The same list decides where "Remove from this playlist" and the
  recommendations appear.
- **Where songs go** (*Claude's call*):
  - A new song goes to the end of the playlist, as in Spotify.
  - Undo after a removal puts it back at its old spot if Spotify's add request takes a position (the recording or a
    probe settles it), otherwise at the end.
  - If a song is in a playlist twice, untick in the sheet removes every copy (as Spotify's own list does; the
    recording confirms); "Remove from this playlist" on a row removes only that row.
- **Recently used first** (*Claude's call*): the playlists Niko last added to or removed from (from the sheet, the
  menu or ⊕) come first, newest first, then the rest in Spotify's order. A small pure, unit-tested list keeps this.
- **Undo** (*Claude's call*): the message stays about 4 seconds. Undo sends the opposite change. A second change
  replaces the message; the first change stays done.
- **Recommendations** (*Claude's call*):
  - Asked for when the playlist screen opens and on Refresh, never on a timer.
  - Refresh skips every song shown so far for that playlist.
  - If Spotify returns none, the section is hidden. If the call fails, one quiet line "Couldn't load suggestions"
    with Retry.
  - After ⊕, the playlist's list and its song count include the new song.
- **Errors** are shown like M3's ♡: the change rolls back, and a short message names what failed (no codes). If a
  change gets no answer in time, the app asks Spotify again (the ticks or the list) instead of guessing whether it
  went through (*Claude's call*).
- **"+" is hidden during ads**, and for songs that aren't Spotify songs (*Claude's call*).
- **An open playlist screen shows changes made elsewhere in the app** (from "+" or the menu) when it is next shown
  (*Claude's call*).

## Left to the builder

- Sizes, colours and the sheet's look, within the Melo look and `ui/theme/`. The sheet looks like:
  ```
   Add to playlist                [Done]
   [cover] Song title · Artist
   ───────────────────────────────────
   [cover]  Playlist A           ✓
   [cover]  Playlist B
   [cover]  Playlist C           ✓
  ```
- **Folders**, if Spotify's list has them: every playlist Niko can change must be reachable. Either flatten them
  (as Library does) or show folders as rows that open, whichever the recording makes simpler.
- How a playlist screen shows a song added by ⊕ (append to the loaded list, or reload the end), as long as it
  appears without leaving the screen.
- Caching the editable list for a short time within reason. The ticks are always asked fresh for the song.
- The exact wording of messages, within plain words.
