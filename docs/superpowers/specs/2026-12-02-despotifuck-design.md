# DeSpotiFUCK: Design

*A personal Android music app with Melo's look that plays real Spotify audio on a free account, with no ads.*

Status: **draft, waiting for Niko's approval** · Date: 2026-12-02 · Owner: Niko (GitHub: Nike442)

---

## 1. For Niko: what this is, in plain English

DeSpotiFUCK is your own music app. It looks and feels like Melo, but the songs come from **Spotify itself**, not YouTube. It does this by running Spotify's normal website player hidden inside the app, logged into your free account, with ads blocked. You never see that website. You see Melo-style screens with big buttons that are easy to tap.

**What you'll do:**
1. **Install:** open the GitHub release link on your phone, download `DeSpotiFUCK.apk`, and tap it. Android will ask you to allow installs from that source once.
2. **Log in:** the first time it opens, Spotify's own login page appears. Log in once and it stays logged in.
3. **Update:** when there's a new version, download the new APK the same way and install it over the old one. Your login and history carry over.
4. **When something breaks** (Spotify changes its site now and then): tell Claude what stopped working. The fix goes into the code, GitHub rebuilds the app, and you install the update.

You never need to install Android Studio or touch the code.

---

## 2. Why it exists

- Niko uses **Melo** on Android. It shows his Spotify playlists but plays the audio from YouTube Music, so tracks are sometimes the wrong version and it isn't really Spotify.
- He has a **free** Spotify account. Every third-party client that plays native Spotify audio (librespot-based: Psst, ncspot, Square, Outify, …) needs Premium.
- His current workaround is **Firefox for Android + uBlock Origin + the SpotifyMobileEnhancer extension**, with open.spotify.com in desktop mode. It plays real Spotify audio, blocks ads, and keeps playing with the screen off. **But the desktop-mode buttons are too small to tap reliably.** That's the problem this app solves.
- The spirit of the app: the old **Spotifuck** app (a web-player wrapper with ads blocked), rebuilt with a proper mobile interface. The name honors that.

**What success looks like:** Niko deletes the Firefox setup and Melo, opens DeSpotiFUCK, and uses it daily. He plays his playlists, searches songs and lets Spotify's autoplay continue, skips, checks lyrics, reorders the queue, and adds songs to playlists. He controls all of it from the app, the lock screen, the Now Bar, and his watch, with the screen off.

---

## 3. Goals, non-goals, anti-goals

### Goals
1. **Real Spotify audio** through Spotify's official web player (`open.spotify.com`), logged into Niko's free account.
2. **No ads:** audio, video and banner ads are blocked.
3. **Melo-style mobile interface** (native screens, not the restyled website): Home, Search, Library, floating mini-player, Now Playing, History.
4. **Keeps playing with the screen off**, through track changes and Spotify autoplay, for hours.
5. **Control from outside the app:** media notification, lock screen, **Samsung Now Bar**, Bluetooth buttons, Galaxy Watch. All of these come from one standard Android media session.
6. **Library:** Niko's playlists (main use) and Liked Songs.
7. **Search:** songs, artists, albums and playlists. Tapping a song plays it and Spotify's autoplay continues afterwards.
8. **Now Playing:** lyrics (synced when available), a queue with reordering, and an "Add to playlist" picker.
9. **Local music panel ("On this device"):** plays MP3/FLAC/M4A/etc. files on the phone offline, through the app's own player.
10. **History:** every play is recorded locally. It powers "Recently played" on Home and a full History screen.
11. **Hands-off build:** a private GitHub repo with automatic builds. Niko only downloads APKs.

### Non-goals (deliberately out)
- Recommendation rows, mood chips (Relax/Sleep/…), "Top picks". Niko rarely uses them, and they're the most fragile thing to pull out of Spotify's site.
- Android Auto. Bluetooth audio is enough.
- Offline downloads of Spotify tracks. This is technically impossible: the web player streams encrypted audio and free accounts have no offline mode.
- Podcasts and audiobooks *(builder's call: v1 is music only)*.
- Spotify Premium features, Spotify Connect, Jams, multiple accounts, iOS, tablets.
- Distribution. The app is for Niko only and never goes on any store.

### Anti-goals (a failure even if it technically works)
- **No ripping or downloading copyrighted music** from Spotify, YouTube, or anywhere else. The local panel plays files Niko already owns. It doesn't fetch them.
- **No Spotify branding:** no Spotify logo, green circle or wordmark. The name is a parody, and the icon is original.
- **No fragile sprawl:** every dependency on Spotify's site (page selectors, internal endpoints, ad hosts) lives in **one adapter layer**, so a Spotify change means one small fix, not a rewrite.
- **No battery killer** and nothing that Samsung kills in the background.
- **Nothing that requires Niko to code**, run commands, or install developer tools.

---

## 4. Constraints

- **Free account only.** This rules out librespot, the Spotify Web Playback SDK (Premium), and the official Web API. Since February 2026, Development Mode apps need the app owner to have Premium (Spotify's "February 2026 Web API Dev Mode Changes" guide). **All data and control has to go through the logged-in web player session.**
- **DRM (Widevine).** Spotify's web player needs protected-media playback. The WebView must grant `PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID`, and the device must support Widevine in WebView.
- **Desktop site.** The web player must be served its desktop version (desktop Chrome user-agent). The mobile site pushes users to the official app.
- **Device:** Niko's main phone is a Samsung Galaxy running One UI with the Now Bar (One UI 7+). His Galaxy Watch shows media controls. Target **minSdk 26** and the latest compileSdk/targetSdk *(builder's call)*.
- **Spotify Terms of Service:** ad blocking and wrapping the web player break Spotify's ToS. Niko knows and accepts this risk. No mitigation is needed beyond not drawing attention (no distribution).
- **License:** if any Melo code is borrowed, Melo is **GPL-3.0**, so this repo is GPL-3.0 too. The repo stays private, which is fine for personal use.
- **Build environment:** GitHub Actions only. Niko has no Android toolchain and no Android experience.

---

## 5. Approaches considered

| | Approach | Trade-off |
|---|---|---|
| A | **Fork Melo's source** (Kotlin + Jetpack Compose, GPL-3.0) and replace its playback engine with the hidden web player | Gets Melo's real screens pixel for pixel, but Melo's code is built around its own engines (a bundled official-Spotify runtime and a YouTube engine via Resona) that run through the whole app. The project is also very young (few commits). Messy surgery, and we'd inherit its bugs. |
| **B** | **Fresh native app that copies Melo's look**, borrowing Melo UI code where useful, built from scratch around the hidden-web-player engine | **Chosen.** The cleanest architecture for this engine, with fixes isolated in one place. It looks like Melo, but not every detail will be identical. |
| C | **Restyle Spotify's web page** (inject CSS/JS into a WebView, like the Firefox extension) | Fastest to get running, but it can never really look like Melo, it breaks on every Spotify redesign, and the local panel would be awkward to bolt on. |

**Niko picked B** (2026-12-02).

---

## 6. The design

### 6.1 Architecture overview

```
┌──────────────── Activity (Jetpack Compose UI) ────────────────┐
│ Home · Search · Library · Now Playing · History · Settings    │
│            ▲ state (Flows)            │ commands              │
└────────────┼──────────────────────────┼───────────────────────┘
             │                          ▼
┌──────────── PlaybackService (Media3 MediaSessionService, foreground) ───────────┐
│  MediaSession ──► notification · lock screen · Now Bar · BT · watch             │
│  Active player = one of:                                                        │
│    • SpotifyWebPlayer  (custom Media3 SimpleBasePlayer)                         │
│         │  owns the hidden WebView (open.spotify.com, desktop UA, Widevine)     │
│         ▼                                                                       │
│      SpotifyAdapter (Kotlin)  ◄──►  adapter.js (injected at document start)     │
│         - data: library, playlists, search, queue, lyrics                       │
│         - control: play/pause/skip/seek/play-context/queue/add-to-playlist      │
│         - state: track metadata, position, playing/paused, ad-playing flag      │
│      AdBlocker (shouldInterceptRequest + in-page fallback)                      │
│    • LocalPlayer (Media3 ExoPlayer)  for "On this device" files                 │
└─────────────────────────────────────────────────────────────────────────────────┘
   Room DB: play history · cached library snapshot · settings
```

**Stack:** Kotlin, Jetpack Compose (Material 3, heavily themed), AndroidX Media3 (session + ExoPlayer), androidx.webkit, Room, Coil (artwork), OkHttp (LRCLIB lyrics). *(Builder's call; it matches Melo's stack, which makes borrowing its UI code easier.)*

### 6.2 The Spotify engine (the hard part)

**Hidden WebView**
- It's owned by `PlaybackService`, not the Activity, so playback survives the UI closing and the screen turning off.
- Settings: JavaScript and DOM storage on, persistent cookies (`CookieManager`), desktop Chrome user-agent (kept in config so it's easy to bump), autoplay allowed (`mediaPlaybackRequiresUserGesture = false`), protected media granted in `onPermissionRequest`.
- Keeping it alive in the background: foreground service with `mediaPlayback` type, partial wakelock while playing, don't call `WebView.onPause()` / `pauseTimers()` while playing, renderer priority `RENDERER_PRIORITY_IMPORTANT`. Exactly what's needed has to be **proven in the M0 spike** (see §8).
- Shown on screen only for **login** and an optional hidden **debug view** in Settings ("Show web player"), which helps a lot when fixing breakages.

**Login**
- First run shows Spotify's real login page in the visible WebView. Afterwards the session cookies persist.
- Google sign-in is usually blocked inside embedded WebViews. The login screen should say: *"If 'Continue with Google' doesn't work, use 'Log in with email code' or set a Spotify password."* *(Builder's call.)*
- Settings has **Log out**, which clears cookies and storage.

**SpotifyAdapter + `adapter.js`: the single place that knows about Spotify's site**
- `adapter.js` is injected at document start (`WebViewCompat.addDocumentStartJavaScript`) and talks to Kotlin through `WebViewCompat.addWebMessageListener` (JSON messages both ways, versioned message schema).
- **Data** (library, playlist contents, search, queue, lyrics): the preferred method is to reuse the logged-in page's own authenticated requests to Spotify's internal endpoints. The script observes or reuses the page's auth headers and issues requests from inside the page, or hooks `fetch` to capture responses the page already makes. **Scraping the page structure is the fallback only.** Exact endpoints and operation names are the builder's discovery work, recorded in `docs/spotify-adapter-notes.md`.
- **Control** (play/pause/next/prev/seek, play a specific playlist/album/track with autoplay continuing, add to queue, reorder queue, add to playlist): use the most stable mechanism that works. Candidates are the page's internal player commands, `navigator.mediaSession` action handlers, or clicking stable `data-testid` controls after in-app navigation. Each command is one function in `adapter.js` behind one Kotlin method.
- **State:** current track (id, title, artists, album, artwork URL, duration), position, playing/paused, shuffle/repeat, and an **is-ad** flag. Sources are `navigator.mediaSession` metadata/playbackState and the page's media element events. Pushed to Kotlin on change, plus a 1-second position tick while playing.
- **All selectors, endpoint names, operation hashes, and ad hosts live in one config block** at the top of `adapter.js` or in a bundled JSON, so most breakages are fixed by editing data, not logic.
- *(Nice-to-have, v2: let the app fetch an updated adapter config from the repo without reinstalling.)*

**SpotifyWebPlayer (Media3 `SimpleBasePlayer`)**
- Converts adapter state into Media3 player state and Media3 commands into adapter calls. This gives the notification, lock screen, **Now Bar**, Bluetooth, and **Galaxy Watch** control for free through the `MediaSession`. Niko's screenshot shows Melo, another sideloaded app, appearing in the status-bar chip, so a standard media session is enough on his phone.
- Handles audio focus: pause on calls or other apps, and duck on navigation prompts.

**Ad blocking (two layers)**
1. **Network:** `WebViewClient.shouldInterceptRequest` blocks known ad and tracking hosts and paths from a bundled filter list (seed it from public Spotify ad-block lists such as SpotX/uBlock filters).
2. **In-page fallback:** if `is-ad` is still true (an ad got through), mute it and skip or seek past it. Nothing ad-related ever reaches the UI.

**Autoplay:** rely on Spotify's own autoplay. The app makes sure the account's autoplay setting is on (Settings toggle, mirrored into the web player).

### 6.3 Local music ("On this device")
- Reads audio from `MediaStore` (permission `READ_MEDIA_AUDIO`, or `READ_EXTERNAL_STORAGE` on older Android), browsable by Songs / Albums / Artists / Folders.
- Played by `LocalPlayer` (ExoPlayer), with the same mini-player, Now Playing screen, media session and history.
- Starting local playback pauses the web player, and the reverse. Only one source plays at a time.
- Lyrics for local tracks come from embedded tags or LRCLIB. There is no queue reordering across sources: the queue holds either all Spotify tracks or all local tracks.

### 6.4 Screens (Melo look)

**Visual language, copied from Melo:** dark background with a soft maroon-to-purple gradient at the top, big bold headings, rounded-corner cards with artwork and a dark gradient overlay for text, pill-shaped floating controls, accent blue for the selected tab. White text, grey secondary text.

**Home**
```
[DeSpotiFUCK logo]          ( ⟲  ···  👤 )
Recently played                        >
┌────────────┐ ┌────────────┐
│ big card   │ │ big card   │ →   (artwork, gradient, title, subtitle)
└────────────┘ └────────────┘
Your playlists
▢ Playlist A        ▢ Playlist B
▢ Playlist C        ▢ Playlist D
┌ mini-player: art · title/artist · ⏮ ⏸ ⏭ ┐
[  Home  ]   [ Search ]   [ Library ]
```
- ⟲ opens History. ··· opens a menu (Settings, Show web player, About). 👤 opens Account (logged-in name, Log out).
- Recently played comes from local history (Room), with Spotify and local items mixed. Tapping a card resumes that playlist, album or track.
- Your playlists is a two-column grid of compact tiles (artwork and name).

**Search:** a field at the top. Results are grouped as Top result / Songs / Artists / Albums / Playlists. Tapping a song plays it and autoplay continues. Artist and album pages are simple: a header with artwork, then a track list with play and shuffle buttons.

**Library:** tabs for **Playlists** · **Liked Songs** · **On this device**. A playlist page has a header (art, name, track count), Play and Shuffle buttons, and the track list. Long-pressing a track opens Add to queue / Add to playlist.

**Mini-player:** floats above the bottom bar on every screen. Tap opens Now Playing. Buttons for previous, play/pause and next.

**Now Playing:** large artwork, title/artist, a seek bar, and ⏮ ⏯ ⏭ plus shuffle and repeat. A bottom row of buttons:
- **Lyrics:** synced lines with the current one highlighted and auto-scroll. Source order: Spotify's lyrics if the account gets them, otherwise **LRCLIB** (`lrclib.net`, free and keyless) matched by title, artist, album and duration, otherwise "No lyrics found".
- **Queue:** "Now playing", then upcoming tracks, with drag to reorder and swipe to remove. *Note: Spotify itself may only allow reordering songs you queued yourself, not the upcoming playlist or autoplay tracks. The builder confirms in M3 and the UI only offers reordering where Spotify supports it.*
- **Add to playlist:** a sheet listing Niko's playlists. Tap one to add the current song, with a confirmation toast.

**History:** a full chronological list grouped by day. Tap to replay.

**Settings:** autoplay on/off, ad blocker on/off (for debugging), Show web player (debug), clear cache, Log out, app version.

### 6.5 Name and icon
- **Name:** DeSpotiFUCK, written exactly like that in the launcher, notification and Now Bar.
- **Icon:** original and funny. It must **not** resemble Spotify's logo (no green circle, no three-arc mark). A starting proposal: a cassette tape with a hand-drawn "NO ADS" sticker, or a crossed-out "AD" speech bubble with sound waves coming out. The final design is the builder's call, and Niko can veto it.

### 6.6 Data kept on the phone
- **Room DB:** `play_history` (source, id/uri, title, artist, artwork URL, context uri, played_at), `library_cache` (last snapshot of playlists, so Home opens instantly before the web player finishes loading), `settings`.
- Nothing leaves the phone except traffic to Spotify (through its own site) and lyric lookups to LRCLIB.

### 6.7 Build and delivery
- **Repo:** private `Nike442/despotifuck`, GPL-3.0.
- **GitHub Actions:** on every push to `main`, build a signed release APK. Pushing a tag (`v*`) also creates a **GitHub Release** with `DeSpotiFUCK-<version>.apk` attached.
- **Signing:** one release keystore generated once and stored as repo secrets. **It must never change**, or updates won't install over the old app. Keep an offline backup of it.
- **Versioning:** `versionCode` comes from the CI run number and `versionName` from the tag.
- Niko installs from the Release page on his phone. *(Optional, later: Obtainium, an open-source update tracker, can watch the private repo with a token and offer updates automatically.)*

---

## 7. Risks (most serious first)

1. **Background playback in a hidden WebView.** Chromium/WebView may throttle or pause a WebView that isn't on screen, and Samsung is aggressive about killing background apps. *Mitigation:* M0 spike proves 30+ minutes of screen-off playback across track changes before anything else gets built. The installed app guides Niko to set battery to **Unrestricted** and add it to **Never sleeping apps**.
2. **Widevine in WebView** on Niko's device. *Mitigation:* proven in M0.
3. **Spotify site and internal endpoint changes** break data or controls. *Mitigation:* the adapter layer, the config block, the debug view, and notes in `docs/spotify-adapter-notes.md`.
4. **Ad-blocking countermeasures** (Spotify detecting blocked ads and refusing playback). *Mitigation:* the in-page mute/skip fallback, with the network filter tunable in config.
5. **Free web-player limits** (skip limits, shuffle-only playback on some contexts). Not verified for the web player in 2026. *Mitigation:* M0 checks them, and the design adapts (for example, the Shuffle button becomes the default).
6. **Queue reordering** may only work on songs the user queued. See §6.4.
7. **Google sign-in** blocked in WebView. See §6.2.
8. **Account action by Spotify** (ToS). Accepted by Niko.

---

## 8. Milestones (for the plan)

- **M0: Spike (throwaway, then stop and report).** A bare app with a hidden WebView: log in, play a playlist with the screen off for 30+ minutes across track changes, confirm ads blocked, confirm Widevine works, note free-tier limits. **Report results to Niko before M1.** If background playback can't be made reliable, revisit the design.
- **M1: Engine and controls.** PlaybackService, SpotifyWebPlayer, adapter state and basic commands, ad blocking, media session (notification, lock screen, Now Bar, Bluetooth, watch), mini-player, and the CI build plus first Release.
- **M2: Library and Search.** Playlists, Liked Songs, playlist pages, search with grouped results, artist and album pages, playing any context with autoplay.
- **M3: Now Playing.** Seek bar, shuffle/repeat, lyrics (Spotify or LRCLIB), queue (with reordering where supported), Add to playlist.
- **M4: Home and History.** Room history, Recently played cards, playlists grid, History screen, Settings, Account.
- **M5: On this device.** MediaStore browsing, LocalPlayer, switching between sources.
- **M6: Polish.** Melo-look pass, icon and logo, battery-optimization prompt, login help text, error states ("Spotify changed something, open Show web player").

---

## 9. Left to the builder

- Exact Spotify internal endpoints, operations and selectors (discovery work, documented).
- Which control mechanism to use for each command.
- Compose component structure, theming details, animations.
- Exact background-keepalive recipe (from M0).
- Ad filter list contents.
- Final icon artwork (within §6.5).

## 10. Calls made by Claude (not explicitly decided by Niko; check these)

- Liked Songs is included in Library.
- Podcasts and audiobooks are out for v1.
- History and Recently played are stored locally rather than read from Spotify.
- Lyrics fall back to LRCLIB.
- One source plays at a time (Spotify *or* local), with no mixed queues.
- Minimum Android 8.0. The repo is GPL-3.0 and private.
- Updates come through GitHub Releases. Obtainium is optional later.
- M0 spike first, with a stop to report before building the rest.
- Icon proposal: cassette with "NO ADS" or a crossed-out "AD" bubble.
