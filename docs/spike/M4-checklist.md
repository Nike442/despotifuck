# DeSpotiFUCK M4: checklist for Niko

This build changes **Home** and adds **Settings**:
- **Home** now starts with six small tiles: the same ones Spotify's own Home shows at its top (what you played
  lately). Your playlists come under them.
- Home **opens at once**: the app keeps the last Home on the phone and shows it straight away, then quietly updates it.
- **···** on Home opens **Settings**: your account, **Log out**, **Debug** (moved here) and the version.

Spotify's web player has **no Autoplay setting**, so there is no Autoplay switch (as you said: "Drop the switch for
now"). It's on the list for later, with more customization in Settings.

## Already done by Claude (2026-12-10)

Claude ran H1, H2, H3 and H6 on the phone (with your OK to tap); Niko ran H4, H5, H8 and H9. All passed; the
results are in the table. H8 found the login trap described there, fixed the same day.

## Install it

Claude already installed it over the current app with the USB cable (your login stays). Open **DeSpotiFUCK**.

## The checks

Tick ✅ or ❌ for each one, and add a note if something looked weird.

| # | Do this | What you should see | Result |
|---|---|---|---|
| H1 | Close DeSpotiFUCK completely (swipe it away), then open it. | Home shows at once with the tiles and your playlists, no spinner | ✅ Claude: Home was there 2 s after start |
| H2 | Home → ··· → Debug → **Full screen**, and compare with the app's Home. | The six tiles are the first six of Spotify's own Home, in the same order (Spotify shows eight) | ✅ Claude: DSF test, Liked Songs, Your Top Songs 2026, Tuff Songs, drums, House, same order |
| H3 | Tap a tile of each kind you have: a playlist, Liked Songs, and an album or artist if one shows up. Press Back each time. | The tile opens its page (it doesn't start playing); Back comes back to Home | ✅ Claude: DSF test and Liked Songs (no album or artist tile showed up yet) |
| H4 | Play something from a playlist that isn't in the tiles, wait a minute or two, then go back to Home. | The tiles update (what you just played moves to the top, as on Spotify's Home) | ✅ Niko |
| H5 | Turn Wi-Fi and mobile data off, close the app and open it. Then turn them back on and tap **Retry**. | Your last Home shows, with a quiet line "Couldn't refresh. Showing your last Home." and Retry; Retry brings it up to date | ✅ Niko |
| H6 | Home → **···**. | Settings: your name with a letter in a circle (you have no Spotify picture), Log out, Debug, and the version | ✅ Claude: name, letter, "Version 0.0.0-ce0121b"; Debug opens from here; Back goes Settings → Home |
| H7 | (Autoplay) | No Autoplay row: the web player has no such setting | n/a |
| H8 | **Only when you have your Spotify password at hand:** Settings → **Log out** → **Log out**. Then log back in. | A question first ("Log out of Spotify?"; Cancel does nothing). Then the music stops and the login screen shows. After logging in: Home fills again (no saved Home for a moment, so a spinner first), and everything works | ✅ Niko: Log out worked. Logging back in, Spotify showed its "I'm not a robot" check; the box only got a blue outline, and there was **no way back** from that page, so Niko cleared the app's data. Logging in with **email code** worked. Fixed after: Back now steps back inside Spotify's pages, and a **Start over** button loads the login page again (to be seen at the next login) |
| H9 | Play music, then try the **watch** buttons, the **earbuds**, the **notification** and the **Now Bar**. | All still play, pause and skip (M4 didn't touch them) | ✅ Niko |

## When you're done

Send Claude your ✅/❌ list. If anything shows an error message, Home → ··· → Debug → **Copy log** and paste
it to Claude.
