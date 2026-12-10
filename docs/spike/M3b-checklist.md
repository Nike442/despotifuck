# DeSpotiFUCK M3b: checklist for Niko

This build adds **playlists**: the **+** button on Now Playing (add the song to your playlists, or take it out),
**Undo** for every change, a **long-press menu** on any song, and **Recommended songs** under your own playlists.

**Every change happens on your "DSF test" playlist** unless the row says otherwise. Nothing changes unless you tap it.

## Already done by Claude (2026-12-10)

Claude ran P1–P10 on the phone (with your OK to tap), on DSF test, and checked the media keys and the
notification for P12. All passed; the results are in the table. DSF test ended as keygen 2000, NOBLE, i love u.
("ice - slowed" was removed in P6), and Liked Songs as it was (43 songs). What's left for you: **P11** (needs an ad)
and the **watch** and **lock screen** parts of **P12**.

## Install it

Claude already installed it over the current app with the USB cable (your login stays). Open **DeSpotiFUCK**.

## The checks

Tick ✅ or ❌ for each one, and add a note if something looked weird.

| # | Do this | What you should see | Result |
|---|---|---|---|
| P1 | Play a song that is in **DSF test**. Open Now Playing and tap **+** (next to the lyrics button). | "Add to playlist" with the song on top, then your playlists; **DSF test has a tick**, the playlists without the song have none | ✅ Claude: DSF test and random ticked for NOBLE |
| P2 | Play a song that is **not** in DSF test, tap **+**, then tap **DSF test**. Tap **Done**, then open DSF test. | The tick appears at once; a message at the bottom says "Added to DSF test" with **Undo**; the song is in DSF test (note whether it's at the top or the end) | ✅ Claude: added at the **end** of DSF test |
| P3 | Same song: tap **+**, tap the ticked **DSF test**, then tap **Undo** in the message. | The tick goes and "Removed from DSF test" shows; after Undo the tick comes back and the song is in DSF test again | ✅ Claude |
| P4 | Tap **+**, and keep the sheet open until the song **changes on its own** (or press ⏭ on the watch or earbuds). Then tap DSF test. | The change goes to the song shown at the top of the sheet (the first song), not the new one | ✅ Claude: skipped to the next song with the sheet open; the change went to the first one |
| P5 | Close the sheet and open **+** again on any song. | **DSF test** is now at the top of the list (the playlists you changed last come first) | ✅ Claude |
| P6 | Open **DSF test**, **long-press** a song in the middle, tap **Remove from this playlist**, then **Undo**. Then Home → ··· → Debug → **Show web player** and look at DSF test there. | The row goes at once with "Removed from DSF test" · Undo; after Undo it's back in the same spot, in the app and on Spotify's own page | ✅ Claude: back in the same spot (checked by reopening DSF test from Spotify's answer) |
| P7 | **Only on a song you pick:** Library → **Liked Songs**, long-press it → **Remove from Liked Songs**, then **Undo**. | The row goes; after Undo it's back at the **top** of Liked Songs (Spotify sorts them by when you liked them) | ✅ Claude: on a song liked just for the test, then unliked again |
| P8 | Long-press a song and tap **Go to artist**, then **Go to album**. Try it in a playlist, in search and on an artist page. A song with **two artists** asks which one. | The artist's page and the album's page open; with two artists you pick one first | ✅ Claude: Liked Songs, album, search, artist page; two artists ask which |
| P9 | Scroll to the end of **DSF test**. Under the last song: tap a recommended song, then tap **⊕** on another, then **Refresh**. | "Recommended songs · Based on what's in this playlist": the tap plays the song; ⊕ moves it into the list above (with Undo); Refresh brings different songs | ✅ Claude |
| P10 | Scroll to the end of **Liked Songs**, an **album**, and a playlist that **isn't yours** (one from search). Long-press a song in each. | No Recommended songs there; the menus have no "Remove from this playlist" (Liked Songs has "Remove from Liked Songs") | ✅ Claude: Liked Songs, an album, Spotify's "Your Top Songs 2026" |
| P11 | If an **ad** comes while Now Playing is open: | No **+** (and no lyrics button) during the ad; both come back after it | (no ad came: for Niko) |
| P12 | Lock the phone for a song or two, then try the **watch** buttons, the **earbuds**, the **notification** and the **Now Bar**. | The music never stopped; all of them still play, pause and skip | media keys + notification ✅ Claude; watch, lock screen, Now Bar: for Niko |

## When you're done

Send Claude your ✅/❌ list. If anything shows an error message, Home → ··· → Debug → **Copy log** and paste
the log too. Claude saves the app's log right after you finish, so say when you're done.
