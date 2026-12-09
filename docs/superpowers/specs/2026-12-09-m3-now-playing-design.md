# M3: Now Playing — design

*Written 2026-12-09 with Niko. Builds on the original design (`2026-12-02-despotifuck-design.md`, §6.4 "Now
Playing") and on M1/M2 as they shipped (`CLAUDE.md`, `docs/spotify-adapter-notes.md`).*

## Why

Niko uses Melo every day and wants to stop. In the M1 check he called DeSpotiFUCK's mini-player "pretty basic":
there is nowhere to see the song properly, follow lyrics, seek, or set shuffle and repeat. M3 adds the full **Now
Playing** screen, modelled on Melo's, which Niko showed in photos (2026-12-09). Success: Niko opens Now Playing
instead of reaching for Melo or Spotify, and it feels like Melo.

## What Niko described (Melo's screen, his words and photos)

- When a new song starts, a **wave rolls in like the tide** and reveals the song.
- The picture fills the top of the screen edge to edge (Melo plays a moving video there when it has one).
- The **title** sits middle-left, the **artist** under it, and **one line of lyrics** under that; the line opens
  the full lyrics.
- Next to the title: **+** (adds the song to a playlist he picks) and a **lyrics** button.
- A **seek bar** with elapsed time on the left and the song's length on the right.
- **⏮ (big ▶/⏸) ⏭**, then one pill holding **shuffle | repeat | ♡** (a filled white segment means on; repeat shows
  a small "1" for repeat-one; ♡ is Liked Songs).
- Top bar: **⌄** (close), "Now Playing", and on the right **Connect device**, **Queue**, **···** (details).
- Queue: "Next up · N tracks lined up", the playing source (a playlist name) as a chip, the current song
  highlighted, then the upcoming songs.
- ··· details: cover, title, artist, then Play / ♡ / Share, Add to queue / Next, Download, Add to a playlist,
  Radio, Pin, Duration, Album (open album), Artist.

## Goals (M3)

1. **Open and close.** Tapping the mini-player opens Now Playing; ⌄, a swipe down or Back closes it. Tapping the
   media notification, the lock-screen Now Bar or the status-bar chip also opens it (*Claude's call*: that's where
   Melo and Spotify go).
2. **The screen** laid out as above: picture, title, artist, lyric line, seek bar with times, ⏮ ▶/⏸ ⏭, and the
   shuffle | repeat | ♡ pill.
3. **Seek** by dragging the bar; the times follow.
4. **Shuffle** on/off and **repeat** off → all → one, showing Spotify's real state (read from Spotify, not
   remembered by the app).
5. **♡ Liked Songs:** shows whether the song is liked; tapping saves or removes it. This is the **one change to
   Niko's account** in M3, and it is undone by tapping again.
6. **Lyrics:** the current line under the artist; tapping it (or the lyrics button) opens full lyrics with the
   current line highlighted and the list following the song. Source order (original design): Spotify's own
   lyrics if the free account gets them, otherwise **LRCLIB** (`lrclib.net`, free, no key) matched by title,
   artist, album and length, otherwise "No lyrics for this song".
7. **Moving video:** Spotify's own looping video ("Canvas") behind the title when the song has one; otherwise the
   cover art. The web player already asks for it on every song change (`canvas {trackUri}`).
8. **Queue (look only):** the queue button opens "Next up": the playing source, the current song, the upcoming
   songs. Tapping a row is not required in M3.
9. **Details (···):** the song's cover, title, artist, length, and links to its **album** and **artist** pages
   (built in M2).
10. **The wave** when the song changes, in the spirit of Melo's (our own animation, not a copy of Melo's code).

## Non-goals (later)

- **M3b (next):** "+" add to playlist, the long-press song menu (Add to queue, Play next, Add to playlist),
  reordering and removing queue songs, and the "add songs" suggestions under Niko's playlists. M3 shows no "+" yet.
- Connect device: Niko doesn't need it (2026-12-09). Not planned.
- Download, Radio, Pin, Share, the audio-format line ("OPUS · 48 kHz"): not planned.
- A sleep timer (seen in Melo's queue bar): not planned.

## The look (written down from Niko's photos, which are not saved in the project)

- **Top bar:** ⌄ on the left, "Now Playing" in the middle, round glassy (frosted, see-through) buttons on the right.
  M3 has two of them: queue and ···.
- **Picture:** the moving video or cover fills the width from the top of the screen and fades downward into a
  frosted grey gradient that sits behind the text and controls.
- **Title** large and bold, left-aligned, one line (ellipsis when long); the lyrics button sits to its right
  (in M3b the "+" joins it). **Artist** under it in grey. **Lyric line** under that, in a dim pill with "›" at
  its end.
- **Seek bar:** thin, a red-to-pink gradient for the played part, a small round thumb; times in small grey text
  under its two ends.
- **Buttons:** ⏮ and ⏭ plain white icons; play/pause a big solid white circle with a dark icon.
- **Pill:** one wide rounded pill split into three equal parts, shuffle | repeat | ♡. A part that is on gets a
  white rounded background with a dark icon; repeat-one shows a small "1". A liked song's ♡ is filled.
- **Queue sheet:** slides up from the bottom; "Next up" with "N tracks lined up" under it, a chip naming what is
  playing (playlist, album, artist), the current song highlighted at the top, then the upcoming songs with cover,
  title and artist. (Melo's drag handles and per-row ··· are M3b.)
- **Details sheet (···):** slides up; cover, title, artist at the top, then rows: Duration, Album (opens it),
  Artist (opens it). (Melo's other rows are non-goals or M3b.)
- **Wave:** when the song changes, the new song's picture and title are uncovered by a soft wave front sweeping
  across, like the tide coming in, in about a second.

## Anti-goals (would make M3 a failure even if it "works")

- **Music stops or stutters** because of the screen: the moving video must be silent, must never take audio focus
  from the player, and must stop when the screen is closed or the phone is locked.
- **Battery drain:** nothing on this screen runs while it isn't visible (no video, no lyric timer, no polling).
- **The wrong song's details:** lyrics, video, ♡ and links must belong to the song that is actually playing (exact
  Spotify id), never a guess by name; when a song changes, the old song's lyrics/video must not linger.
- **A slow screen:** it opens at once with what the app already knows (title, artist, cover, position from the
  phone's media info) and fills in lyrics/video/♡ as they arrive.
- **Breaking what works:** the watch, Now Bar, notification, earbuds, ads muting and M1/M2 screens keep working.

## Constraints (carried from M1/M2)

- Free account; Spotify's desktop web player runs hidden in GeckoView; ads blocked (never block
  `adstudio-assets.scdn.co`).
- All Spotify knowledge (operations, hashes, variables, endpoints, answer shapes) lives in the extension
  (`assets/dsf-ext/`); Kotlin reads only our own `"v":1` format.
- No Media3 MediaSession (the watch needs the platform `MediaSession`).
- Builds only in GitHub Actions; tests first (red CI, then green), JS tests locally.
- No personal data from new code in the `DSF` log: no tokens, names, titles, lyrics text, search text.
- Fixtures are synthetic; raw recordings stay in `logs/` and are never committed.
- **The ♡ is the first change to Niko's account:** it is tried on the phone only with Niko's OK, on a song he
  picks, and undone afterwards if he wants.
- LRCLIB is a third-party site: only the song's title, artist, album and length are sent to it, only when
  Spotify has no timed lyrics for that song, and never logged.
- **The notification, Now Bar, watch and earbuds keep exactly the buttons they have** (play, pause, previous,
  next). M3 does not change `SystemMediaSession`'s actions or its hand-built card, which were rebuilt on
  2026-12-08 for the watch; only the tap target of the notification and chip changes (goal 1).

## Approaches (how the screen knows what is playing)

Everything on the screen hangs off knowing **exactly** which song is playing.

| | Approach | Trade-off |
|---|---|---|
| **A** | **Through the extension** (the same route as M1/M2): the exact song id from the requests the hidden page already sends on every song change (`canvas {trackUri}`, `areEntitiesInLibrary`), and the extension **asks Spotify itself** for the player state (shuffle, repeat, queue), likes, lyrics and the video at set moments | Exact Spotify ids, real shuffle/repeat and the queue. Needs a short recording session with Niko first, and can shift when Spotify changes. |
| B | Read the hidden web page itself (its now-playing bar, queue panel) | Quick, but breaks on every Spotify redesign; the queue panel has to be opened inside the hidden page. |
| C | Only Android's media info (title, artist, cover, position) and look songs up by name | No Spotify work, but it guesses (Melo's wrong-version problem) and can't see the queue or shuffle state. |

**Chosen: A** (Claude's call; Niko left the how to Claude, 2026-12-09). It is the only exact one and matches how
the app already talks to Spotify. The phone's media info (what the mini-player uses today) stays the instant,
always-there layer for title, artist, cover, position and play/pause; the extension adds the exact id,
shuffle/repeat, the queue, ♡, lyrics and the video.

What the extension can and can't see (`docs/spotify-adapter-notes.md`): it sees every request the page **sends**
(with its body), and its own calls get answers (that's how M1/M2 work). It can **not** read the answers to the
page's own requests (the page's service worker serves them) or Spotify's live push messages to the page (a
WebSocket). So:

- **The current song's id** comes from the page's own outgoing requests on each song change: free, exact, no extra
  traffic.
- **Shuffle, repeat and the queue** are asked for by the extension **only at set moments**: when Now Playing (or
  the queue) opens, after each of our own shuffle/repeat taps, and on each song change while Now Playing is on
  screen. No timed polling, and no script inside the page. Nothing else in Niko's setup changes shuffle or repeat
  (the notification, watch and earbuds can't), so this always shows the truth. (*Claude's call*, 2026-12-09.)
- If the discovery shows the extension can't ask Spotify for the player state at all, the fallback is a small
  listener inside the hidden page that only reads Spotify's player messages (no clicking, no page layout). That
  would be a ruling in the plan, recorded with its cost.

## Decided

- **A discovery step comes first**, with Niko tapping in the web player for ~10 minutes (as in M2 Task 1): song
  change, seek, shuffle, repeat (all/one), like/unlike, opening lyrics and the queue. It settles: where the current
  song's id, shuffle/repeat and the queue appear; the seek, shuffle and repeat commands; the like/unlike mutation;
  whether the free account gets Spotify lyrics and in what shape; the `canvas` answer's shape.
- Shuffle and repeat use Spotify player commands (the same family as M1's `set_options`). Seek uses whichever the
  discovery shows works (Spotify's command, or GeckoView's media session `seekTo`).
- The moving video is a short looping MP4 from Spotify; it is played **muted, without audio focus**, only while
  Now Playing is on screen.
- Lyrics (*Claude's call* on the details): timed lines win, because the screen is built around following the song.
  Order: Spotify's timed lyrics → LRCLIB's timed lyrics → Spotify's untimed words → LRCLIB's untimed words → "No
  lyrics for this song". Untimed words show in full lyrics without a highlight, and the line under the artist
  shows their first line. An LRC parser (timed lines) is pure and unit-tested. If the discovery shows free accounts
  get only a limited number of Spotify lyrics a month, the order starts with LRCLIB instead, so the one-line
  preview doesn't use them up.
- The ♡ state is read for the playing song when it changes; a tap updates the heart at once and rolls back with a
  short message if Spotify refuses.
- The mini-player stays as it is apart from opening Now Playing on tap.

## Left to the builder

- The exact layout sizes, colours and the wave animation, within the Melo look and the app's theme
  (`ui/theme/`): "The look" above is the reference.
- How Now Playing is shown (a full-screen layer over the tabs or a route), as long as Back, ⌄ and swipe-down close
  it and the tabs' places are kept.
- How often the seek bar moves (smooth between position updates).
- Caching (lyrics, video per song) within reason.
- Which video player is used for the moving video, as long as the anti-goals hold.
