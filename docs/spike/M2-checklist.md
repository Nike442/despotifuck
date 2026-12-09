# DeSpotiFUCK M2: checklist for Niko

This build adds **Search**, plus **artist** and **album** pages. The big Now Playing screen, Home's history and the
rest come in later updates.

## Install it

Claude installs it over the current app with the USB cable (your login stays). Open **DeSpotiFUCK** afterwards.

## The checks

Tick ✅ or ❌ for each one, and add a note if something looked weird. Niko ran it on 2026-12-09: all passed.

| # | Do this | What you should see | Result |
|---|---|---|---|
| S1 | Tap **Search** and type a band you like. | After a moment: a **Top result**, then Songs, Artists, Albums and Playlists, with pictures | ✅ |
| S2 | Tap a **song** in the results. Let it finish. | That song plays, and when it ends Spotify keeps playing similar music | ✅ |
| S3 | Type fast, delete it, type something else. | The results always match what's in the box, never an older search | ✅ |
| S4 | Open an **artist** (from the results). Tap a **popular song further down** (the 7th or so), later try **Play** and **Shuffle**. | Photo, popular songs and albums; exactly the tapped song plays; Play and Shuffle play the artist | ✅ |
| S5 | Open an **album**. Tap a song **in the middle**, later try **Play** and **Shuffle**. | Its songs in order; the tapped song plays, then the album's next song | ✅ |
| S5b | Search `100 greatest classical`, open an album with **100 songs** and scroll to the bottom. | It keeps loading while you scroll; the top says 100 songs and the last one shows | ✅ |
| S6 | Open a **playlist from the results** (not one of yours). Tap a song. | Its songs load and play | ✅ |
| S7 | From an artist or album, press **Back**. | Search still shows your words, the results and where you had scrolled to | ✅ |
| S8 | Search nonsense like `qwxzqwxz`, then search with an **emoji**. | "No results for …" for the nonsense; no crash for the emoji | ✅ |
| S9 | Swipe the app away, open it again and search **straight away**. | Results come (maybe after a few seconds) | ✅ |

## When you're done

Send Claude your ✅/❌ list. If anything shows an error message, Home → ··· → Debug → **Copy log** and paste
the log too.
