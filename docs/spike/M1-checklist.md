# DeSpotiFUCK M1: checklist for Niko

This build is the first piece of the real app: your playlists and Liked Songs in DeSpotiFUCK's own screens,
with the hidden Spotify player doing the playing. Search, the big Now Playing screen and the rest come in later
updates.

## Install it

Claude installs it over the current app with the USB cable (your login stays). Open **DeSpotiFUCK** afterwards.

## The checks

Tick ✅ or ❌ for each one, and add a note if something looked weird. Niko ran it on 2026-12-09: all passed.

| # | Do this | What you should see | Result |
|---|---|---|---|
| L1 | Open the app and wait on **Home**. | "Your playlists" shows your playlists, with their covers | ✅ |
| L2 | Tap **Library**. Count the playlists, then compare with Spotify (the official app or open.spotify.com). | The same playlists (Liked Songs has its own button, so it isn't in the list) | ✅ (wish: Spotify's "add songs" at the bottom) |
| L3 | Open your **biggest playlist** and scroll all the way down. | It keeps loading while you scroll and reaches the last song; the number at the top matches | ✅ |
| L4 | In a playlist, tap a song **in the middle**. Let it finish. | That exact song plays, then the next song of the playlist | ✅ |
| L5 | In a playlist, tap **Play**, later tap **Shuffle**. | Play starts from the first song in order; Shuffle plays it shuffled | ✅ |
| L6 | Library → **Liked Songs**, tap a song. | That song plays, then your next liked song | ✅ |
| L7 | Use the **mini-player** (⏮ ⏯ ⏭ above the tabs). Then try the **watch**, the **Now Bar** and the **notification**. | All of them pause, play and skip | ✅ (mini-player is basic; that comes later) |
| L8 | Pause the music and leave the phone for **more than 1 hour**. Then open a playlist in the app. | The playlist opens (maybe after a short wait), no error | ✅ (a few seconds' wait) |
| L9 | Home → **···** → **Debug**. | The old test screen: the log, and "Show web player" still shows Spotify's page | ✅ |

## When you're done

Send Claude your ✅/❌ list. If anything shows an error message, Home → ··· → Debug → **Copy log** and paste
the log too.
