# DeSpotiFUCK test build: checklist for Niko

This is a bare-bones **test version**. It looks plain on purpose. It only exists to prove the hidden Spotify player works on your phone before the real Melo-style app gets built.

## Install it

1. On your phone, open the **Releases** page of your `despotifuck` repo on GitHub (Claude will send you the link).
2. Download **DeSpotiFUCK-v0.0.1-spike.apk**.
3. Tap the downloaded file. If Android asks, allow installs from your browser/GitHub app, then tap **Install**.
4. Open **DeSpotiFUCK**. Allow notifications when it asks.

## The checks

Tick ✅ or ❌ for each one, and add a note if something looked weird.

| # | Do this | What you should see | Result |
|---|---|---|---|
| C1 | Tap **Log in** and log into Spotify. If "Continue with Google" doesn't work, use **Log in with email code**. Then tap **Hide web player**. | Status says **Logged in** | |
| C2 | Tap **Show web player**, play one of your playlists, then tap **Hide web player**. | The music keeps playing, and "Now:" shows the song | |
| C3 | Lock your phone and leave it for **30+ minutes** while listening. Then unlock and open the app. | The music never stopped, and "Track changes (screen off)" is **5 or more** | |
| C4 | While music plays, check the **notification**, the **lock screen**, the **Now Bar**, and your **watch**. Try pause and skip on each. | Each one shows the song, and pause/skip work | |
| C5 | After the 30 minutes, look at **Ads seen**. | Write down the number, and whether you **heard** any ad | |
| C6 | Play a YouTube video, then close it and press play in DeSpotiFUCK. | The music paused for the video and plays again after | |
| C7 | Mid-song, turn on **Airplane mode** for 1 minute, then turn it off and press play. | The app doesn't crash, and play works again | |
| C8 | Press **⏭** 10 times quickly. | Write down whether Spotify ever stopped letting you skip | |
| C9 | Tap **Battery: set Unrestricted** and allow it. | Android confirms it | |

## When you're done

Take a **screenshot of the app's main screen** (it shows all the counters) and send it to Claude along with your ✅/❌ list.
