# DeSpotiFUCK M6: checklist

This build is the **polish** milestone:
- **Frosted look:** the mini-player and the tab bar float over the screens, with what's behind them blurred. Sheets,
  the Log out question and the app's short messages are frosted too (your phone has Android's window blur turned
  off, so sheets show a deep tint instead of a blur).
- **The background takes its colours from the song** playing, darkened just enough for the grey text to stay
  readable. It keeps the song's colours during ads.
- **Tap a lyric line** to jump there, like Spotify. From pause, it starts playing there.
- **Settings is its own tab** (Home's ··· is gone). Debug is in Settings.
- **Errors** read in plain words on a frosted card, and Retry shows when it's working. Right after the app starts,
  spinners say "Starting Spotify…".
- **See all songs** under a search's songs: every song for those words, loading as you scroll.
- **The new icon** (sketch C): green and red halves with a black middle finger; the same hand in the status bar.
- If Android closes the player while your music is **paused and the app is in the background**, it's rebuilt only
  when you open the app or press play (it used to rebuild at once, and Android often closed it again).
- Log out now also clears the old song from the notification, the Now Bar and the watch. Google backup is off.

## Install it

Claude installs it over the current app with the USB cable (your login stays). Open **DeSpotiFUCK**.

## The checks

Tick ✅ or ❌ for each one, and add a note if something looked weird.

| # | Who | Do this | What you should see | Result |
|---|---|---|---|---|
| Q1 | Claude | Look at Home, a long playlist, Search and Settings, and scroll each to its end. | The mini-player and tab bar are frosted; every list's last row can be scrolled clear of them; scrolling is smooth | ✅ Claude 2026-12-11: Home and a playlist scrolled to the end; the last rows and Refresh clear the bars |
| Q2 | Claude | Play three songs with different covers, one of them very light. | The background fades to each song's colours; the grey text stays readable over a light cover | ✅ Claude: a light-sky cover gave an olive wash, a near-white cover a dark grey one; grey text readable |
| Q3 | Niko | When an ad plays. | The background keeps the song's colours during the ad | ✅ Niko 2026-12-11 |
| Q4 | Claude | Turn Wi-Fi and mobile data off (Niko does this), open a playlist, Retry; then turn them back on and Retry. Also close the app fully and open a playlist right away. | A frosted card: "No internet connection…"; Retry shows a small spinner when it's working, then the list loads; right after the start the spinner says "Starting Spotify…" | ✅ Niko 2026-12-11 |
| Q5 | Claude | Open the lyrics of a song with timed lyrics and tap a later line; pause, then tap a line; open a song with plain lyrics and tap. | It jumps there and the highlight moves at once; from pause it jumps and plays; plain lyrics don't react | ✅ Claude: a tap jumped 0:08 → 0:36; from pause a tap played from that line (plain lyrics: unit test) |
| Q6 | Claude | Tap the Settings tab, then Debug, then Back, then Back. | Settings, Debug, Settings again, then Home | ✅ Claude |
| Q7 | Niko | Look at the icon on the home screen and in the app drawer (and with themed icons, if you use them). Claude: the status-bar hand while a song plays. | Green left, red right, black middle finger outlined in white; a white hand in the status bar | Claude part ✅ (the hand in the status bar); the icon: Niko; Niko's part ✅ Niko 2026-12-11 |
| Q8 | Claude | Search a common word → See all songs, scroll to the end; then a rare word. Press Back. | The common word loads page after page and ends (Spotify stops at 1000); the rare word ends after a few; Back returns to the search with its words, results and scroll | ✅ Claude (during step 9, 2026-12-11): a common word loaded past the first page; Back kept words, results and scroll |
| Q9 | Claude | Open a song's menu (long-press), the "+" sheet, the Log out question (Cancel!), and make an Undo message appear. | All frosted, all readable; no grey Android pop-up message anywhere | ✅ Claude: song menu and "+" sheet tinted and readable; the Log out question and Undo: Niko; Niko's part ✅ Niko 2026-12-11 |
| Q10 | Claude, with Niko's OK to play music | A song paused, the app in the background; the page process crashed on purpose, then the play button pressed (like the watch or earbuds). | The log says the rebuild was put off; on play the player is rebuilt and the song plays from its spot | ✅ Claude: "rebuild put off", then on play "rebuilt on play" and "resumed the song after the rebuild" |
| Q11 | Niko | The same as Q10, but end by opening the app. | The player is rebuilt; nothing starts playing by itself | ✅ Niko 2026-12-11 |
| Q12 | Niko | Settings → Log out, then look at the notification, the Now Bar and the watch; log back in. | No old song anywhere after Log out; logging back in works as before | ✅ Niko 2026-12-11 |