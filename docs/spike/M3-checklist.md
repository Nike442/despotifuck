# DeSpotiFUCK M3: checklist for Niko

This build adds the big **Now Playing** screen: the picture (or Spotify's moving video), lyrics, a seek bar,
shuffle, repeat, ♡, the queue and the song's details. The "+" button, the long-press song menu and moving songs
around in the queue come in the next update (M3b).

## Install it

Claude installs it over the current app with the USB cable (your login stays). Open **DeSpotiFUCK** afterwards.

## The checks

Tick ✅ or ❌ for each one, and add a note if something looked weird.

| # | Do this | What you should see | Result |
|---|---|---|---|
| N1 | Play a song, then tap the **mini-player** (not its buttons). Close it with **⌄**, open it again and close it with a **swipe down** on the picture, then with **Back**. | Now Playing opens at once with the right cover, title and artist; each of the three ways closes it | ✅ |
| N2 | Tap the **media notification**, then the **Now Bar** on the lock screen, then the **status-bar chip**. | Each one opens the app straight on Now Playing | ✅ |
| N3 | **Drag** the seek bar to somewhere else in the song, then **tap** a spot on it. | The song jumps there, the times under the bar follow, and the bar doesn't jump back | ✅ |
| N4 | Tap **shuffle** on and off. Tap **repeat** three times (all → one → off). Then Home → ··· → Debug → **Show web player**. | The pill follows each tap (repeat-one shows a small "1"), and Spotify's own page shows the same shuffle and repeat | ✅ |
| N5 | **Only if you're OK with it, on a song you pick:** tap **♡**. Check Library → Liked Songs. Then tap ♡ again. | The heart fills and the song is in Liked Songs; the second tap empties it and the song is gone again | ✅ |
| N6 | Play a song you know **has lyrics**. Then tap the line under the artist (or the lyrics button next to the title). Then try a song **without** lyrics (an instrumental). | The line follows the singing; the full lyrics show the sung line in white and scroll along (stopping for a few seconds if you scroll by hand); the instrumental says "No lyrics for this song" | ✅ |
| N7 | Play a song that has a **moving video** on Spotify, then one that doesn't. | The video plays behind the title, silent, and the music never stutters; the other song shows its cover | ✅ |
| N8 | Tap the **queue** button (top right). Note the next two songs, close it and press **⏭** twice. | "Next up", how many songs are lined up, what you're playing from, and the songs that really play next | ✅ |
| N9 | Tap **···** (top right), then **Album**. Go back, open Now Playing again, ··· → **Artist**. | The song's length, album and artist(s); Album and Artist open their pages | ✅ |
| N10 | Leave Now Playing open until the song **ends on its own**. | A wave uncovers the new song's picture and title; lyrics, ♡ and video switch to the new song (never the old song's) | ✅ |
| N11 | If an **ad** comes while Now Playing is open: | "Ad (muted)", no ♡, no lyrics; it goes back to normal after the ad | ✅ |
| N12 | With Now Playing open, **lock the phone** for a song or two, then unlock. Try the **watch** buttons and the **earbuds**. | The music never stopped; the watch and earbuds still play, pause and skip | ✅ |

**Result (2026-12-10): all twelve passed** (Niko: "all good, nothing to report individually").

## When you're done

Send Claude your ✅/❌ list. If anything shows an error message, Home → ··· → Debug → **Copy log** and paste
the log too.
