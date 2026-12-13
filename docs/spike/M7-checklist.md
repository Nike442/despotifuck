# DeSpotiFUCK M7: checklist

This build adds **Settings → Customization**:
- **Look:** the mini-player and the tab bar are **Frosted** (as before) or **Solid** (the same dark plum, not
  see-through).
- **Background:** **Colours from the song** (on, as before). Switch it off to pick your own gradient: 11 ready-made
  ones, or **Custom**, where you pick the top colour and the colour under it. Colours are darkened when needed, so the
  text stays readable.
- **Tabs:** move them up and down. The **first tab** is where the app opens and where Back from another tab lands.
- **Sound:** **Pause at zero volume** (turning it up within 5 minutes plays again) and **Pause when headphones
  disconnect** (stays paused when they reconnect). Both on.
- Everything applies at once and stays after closing the app, an update or Log out.

## Install it

Claude installs it over the current app with the USB cable (your login stays). Open **DeSpotiFUCK**.

## The checks

Tick ✅ or ❌ for each one, and add a note if something looked weird.

| # | Who | Do this | What you should see | Result |
|---|---|---|---|---|
| C1 | Claude | Settings → Customization, then Back. | The page with Look, Background, Tabs and Sound; Back returns to Settings | ✅ Claude 2026-12-11 |
| C2 | Claude | Pick Solid; close the app fully and open it again; pick Frosted. | The tab bar and mini-player turn solid at once and are still solid after reopening; Frosted brings the blur back | ✅ Claude: covers stop sharply at the solid bar; still solid after a cold start; Frosted back |
| C3 | Claude | Switch Colours from the song off; tap a few gradients; Custom → drag the colours (try white); switch the song's colours on, then off again. | The background fades to each gradient; Custom's background follows the drag; white comes out greyish, text still readable; on → the song's colours; off → your last gradient | ✅ Claude: Sunset ringed, background followed; the hue drag recoloured live; white came out grey and readable; off again kept the custom colours (the Custom tile scrolls out of view: a deferred minor) |
| C4 | Claude | Move Search to the top; close the app fully and open it; tap Home, press Back, press Back. Move Home back to the top. | The tab bar reorders at once; the app opens on Search; Back from Home goes to Search, then the app closes | ✅ Claude: the bar reordered at once; a cold start opened on Search; Home → Back → Search → Back closed the app; Home moved back first |
| C5 | Niko (or Claude, with Niko's OK to play music) | Play a song, turn the volume all the way down, wait a little, turn it up. | It pauses at zero and plays again when turned up | ✅ Niko 2026-12-11 |
| C6 | Niko | The same, but wait more than 5 minutes before turning it up. | It stays paused | ✅ Niko 2026-12-11 |
| C7 | Niko | Turn the volume to zero (it pauses), press Play on the watch (it plays, silently), then Pause; turn the volume up. | It stays paused | ✅ Niko 2026-12-11 |
| C8 | Niko | Play with earbuds in, take them out (or turn them off); put them back in. | It pauses when they go; nothing plays from the phone's speaker; it stays paused when they're back | ✅ Niko 2026-12-11 |
| C9 | Niko | With earbuds, turn the volume to zero (song pauses), then take the earbuds out. | Nothing starts on the phone's speaker | ✅ Niko 2026-12-11 |
| C10 | Niko | Turn the volume to zero (song pauses), start a video in another app, turn the volume up. | The video plays; our song stays paused | ✅ Niko 2026-12-11 |
| C11 | Niko | Change something in Customization, then Settings → Log out and log back in. | Your customization is still there | ✅ Niko 2026-12-11 |
| C12 | Niko | Turn the volume to zero (it pauses), turn the screen off and wait 2–3 minutes, then turn the volume up. | It plays again within a second or two | ✅ Niko 2026-12-11 |
| C13 | Niko | Quickly turn the volume 1 → 0 → 1. | It pauses and plays again | ✅ Niko 2026-12-11 |