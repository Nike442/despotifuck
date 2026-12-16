# Spotify adapter notes

> **2026-12-03: the engine is now GeckoView (Firefox's engine), desktop mode.** Android WebView could log in and
> play only the *mobile* web player, which limits free accounts to shuffle. The desktop player silently refused to
> play in WebView (no errors at all; see M0 findings below). Firefox's desktop mode plays it on Niko's phone, so the
> app now embeds the same engine. Now-playing info and controls come from GeckoView's MediaSession bridge.
> Ad blocking and the login check live in the built-in extension `app/src/main/assets/dsf-ext/`.
> `assets/adapter.js` (page hooks) is currently unused and is kept for later page-level work.

Everything the app knows about Spotify's web player lives in `app/src/main/assets/adapter.js` (CONFIG block) and `app/src/main/assets/adblock/rules.txt`. This file records where each value came from and whether it has been verified on a real device.

## Current values

| What | Value | Source | Verified |
|---|---|---|---|
| User-agent | WebView default (mobile web player). Desktop UA kept only as a debug toggle | M0 finding | **yes** |
| Next button | `[data-testid="control-button-skip-forward"]` | seed (known web-player test id) | no |
| Previous button | `[data-testid="control-button-skip-back"]` | seed | no |
| Play/pause button | `[data-testid="control-button-playpause"]` | seed | no |
| Ad marker | `[data-testid="context-item-info-ad-subtitle"]` | seed, guess | no |
| Login button | `[data-testid="login-button"]` | seed | no |
| Login hosts | `accounts.spotify.com` | known | no |
| Primary control path | page's own `navigator.mediaSession` action handlers (captured) | design | no |
| Track metadata | `navigator.mediaSession.metadata` setter hook | design | no |
| Position/duration | last `HTMLMediaElement` that called `play()` | design | no |
| Ad hosts/paths | see `rules.txt` | seed list | no |

## Findings from M0

- **Grey login page (v0.0.1–v0.0.6):** our bug, not Spotify's. Hosting the WebView directly as a Compose `AndroidView` gave the page a 0-height viewport, so `MAIN` (overflow:auto) clipped everything. Fixed by wrapping it in a MATCH_PARENT `FrameLayout`.
- **Desktop disguise breaks things:** with the Windows Chrome UA, `accounts.spotify.com/login/code/send` returns HTTP 400 ("Oops! Something went wrong") and the desktop web player never starts playback. Likely cause: UA says Windows, client hints say Android. **The mobile web player logs in (email + password) and plays.**
- Login state is read from the `sp_dc` session cookie (`SessionCookies`), not from page buttons. The desktop `data-testid` selectors in `adapter.js` probably don't exist on the mobile player. The media-session hooks still report state (`playing=true` seen).
- Android can kill the WebView renderer (`RENDERER GONE crashed=false`). The service now rebuilds the WebView and reloads.
- Harmless console noise: reCAPTCHA `requestStorageAccess: Permission denied`, React #421 on the mobile player, 404 on `social-connect/v2/sessions/current`.

## Findings with GeckoView (v0.1.x, 2026-12-03)

- Login (email + password) works in desktop mode. Picking specific songs works (desktop free tier). Screen-off playback through many track changes works.
- Now-playing info comes from Gecko's MediaSession bridge (title, artist, artwork, position). The notification card, lock-screen Now Bar and system commands (play/pause/next/prev) all work. Samsung's status-bar chip is a per-app Samsung setting.
- Ads: uBlock Origin (installed from AMO on first run, 1.77.4 at the time) plus our rules block trackers and banners. Audio ads that still play report `title="Advertisement"`, empty artist, and get muted + `skipAd()`. Niko: "almost seamless".
- Android killed Gecko's content process once after rapid skipping (`onKill`). Mitigation: `setPriorityHint(PRIORITY_HIGH)`, plus rebuild with auto-resume.

## Galaxy Watch (2026-12-08)

- Samsung's watch plugin (`com.samsung.wearable.watch7plugin`) links to a **Media3** session with its own Media3
  controller (1.9.0 against our 1.5.1): it showed the song, but its presses never reached the session (no callback
  fired at all). Rejecting its Media3 link made it drop the song. Melo (Media3) has the same problem.
- Fix: no Media3. `SystemMediaSession` is a plain `android.media.session.MediaSession` (actions play, pause,
  play/pause, next, previous, stop) plus a hand-built MediaStyle notification. The watch then controls it like the
  official Spotify app: pause, play, next, previous all verified on Niko's Watch7, and the Now Bar still works.
- Keep it this way in the real app: don't bring back a Media3 `MediaSession`.

## Status-bar chip (2026-12-08)

- Our Live Update (`LiveChip`, id 4242, ProgressStyle + `setShortCriticalText`) gets `FLAG_PROMOTED_ONGOING` from
  Android, yet One UI 8 draws only the app icon in the status bar. One UI gates third-party Live Updates (a developer
  option "Live notifications for all apps" existed in the beta), so this is Samsung's side.
- One UI also posts its own media live activity for our session (`com.android.systemui`, channel
  `MediaOngoingActivity`); that's what feeds the Now Bar.

## Web player API (2026-12-08)

Recorded with the API trace (`--es dsf_debug trace-api`) while Niko used the web player, then read-only probes
(`--es dsf_debug "probe <op> <json>"`) for the answers: the page's service worker serves its own API calls, so
`filterResponseData` can't see them ("ServiceWorker fallback redirection"). Raw dumps stay in `logs/` (never
committed); `tools/adapter-test/fixtures/` holds the same shapes with fake values.

**Session.** Every request to `api-partner.spotify.com` carries the headers we copy: `authorization` (Bearer),
`client-token`, `app-platform`, `spotify-app-version`. Our calls send them plus
`content-type: application/json;charset=UTF-8`, from the extension's background page.

**Queries.** `POST https://api-partner.spotify.com/pathfinder/v2/query` with
`{variables, operationName, extensions:{persistedQuery:{version:1, sha256Hash}}}`. Answers are `{data:…}`; a failed
query has `errors` and no `data`.

| What | Operation | Variables (`$` = our input) | Answer |
|---|---|---|---|
| Who am I | `profileAttributes` | `{}` | `data.me.profile {username, name, uri, …}` |
| Library playlists | `libraryV3` | `{filters:["Playlists"], order:null, textFilter:"", features:["LIKED_SONGS","YOUR_EPISODES_V2","PRERELEASES","PRERELEASES_V2","CLIPS","EVENTS"], limit:$limit, offset:$offset, flatten:true, expandedFolders:[], folderUri:null, includeFoldersWhenFlattening:false}` | `data.me.libraryV3 {items[], totalCount, pagingInfo}`; each `items[].item` is `{__typename, _uri, data}`: `PlaylistResponseWrapper`/`Playlist` (`name`, `uri`, `images.items[0].sources[]`, `ownerV2.data.name`), `LibraryPseudoPlaylistResponseWrapper`/`PseudoPlaylist` (Liked Songs `spotify:collection:tracks`, comes first and counts in the total), `LibraryFolderResponseWrapper`/`Folder` |
| Playlist songs | `fetchPlaylist` (`fetchPlaylistContents` for later pages, same hash) | `{uri:$uri, offset:$offset, limit:$limit, enableWatchFeedEntrypoint:true, includeEpisodeContentRatingsV2:true}` | `data.playlistV2 {name, ownerV2.data.name, images.items[0].sources[], content {items[], totalCount}}`; each item has `uid` and `itemV2 {__typename, data}`: `TrackResponseWrapper`/`Track` (`uri`, `name`, `artists.items[].profile.name`, `albumOfTrack {name, coverArt.sources[]}`, `trackDuration.totalMilliseconds`, `playability.playable`), `EpisodeOrChapterResponseWrapper`/`Episode`, `LocalTrackResponseWrapper`/`LocalTrack` (`name`, `artistName`, `albumName`, `localTrackDuration`; never playable here) |
| Liked Songs | `fetchLibraryTracks` | `{offset:$offset, limit:$limit}` | `data.me.library.tracks {items[], totalCount}`; each item is `{addedAt, track {_uri, data}}` where `data` is a `Track` **without** `uri` (use `_uri`), with `duration` instead of `trackDuration`, and no `uid` |

Image `sources[]` come in several sizes (often 640/300/60 or 300/64/640); playlist mosaics from
`pickasso.spotifycdn.com` have `width: null`.

**Hashes.** Defined in the web player's bundles (`https://open.spotifycdn.com/cdn/build/web-player/*.js`) as
`new a3.l("fetchPlaylist","query","<64 hex>",null)`; regex `"([A-Za-z0-9_]+)","(query|mutation)","([0-9a-f]{64})"`.
The extension scans each bundle the page loads (about 110 operations) and falls back to `config.js`. Several
operations share one hash (`fetchPlaylist`, `fetchPlaylistContents`, `fetchPlaylistMetadata`; `getAlbum`,
`queryAlbumTracks`). Seen for M2: `getAlbum`, `queryAlbumTracks`, `getTrack`, `queryArtistOverview`,
`searchSuggestions` in the main bundle; `searchDesktop` lives in a chunk loaded only when searching.

**Device id.** The web player registers itself at `PUT https://<spclient>/track-playback/v1/devices/<id>/state`
(also seen in the command URL). `<spclient>` was `gue1-spclient.spotify.com`; take it from the traffic, don't
hard-code it. **Corrected 2026-12-15:** on a cold start the only place the id shows is the body of the first
registration, `POST <spclient>/track-playback/v1/devices` → `device.device_id`. The page also registers a hidden
observer at `connect-state/v1/devices/hobs_<id>` (`can_be_player: false`). That is a *different* id: commands to it
get 404. Before its own first play, the page sends `POST connect-state/v1/connect/transfer/from/<id>/to/<id>` with
`{"transfer_options":{"restore_paused":"pause"},"command_id":…}`. A command sent ~0.5 s after the registration was
accepted, but the page sat at 0:00. See `docs/2026-12-15-emulator-test-and-fixes.md`.

**Playing.** The page tells its own device what to play:
`POST https://<spclient>/connect-state/v1/player/command/from/$device/to/$device` with the same session headers.
- Play a list at a song:
  `{"command":{"context":{"uri":$context,"url":"context://"+$context,"metadata":{}},"play_origin":{"feature_identifier":"playlist","feature_version":"web-player_<build>","referrer_identifier":"your_library"},"options":{"license":"tft","skip_to":{"track_uid":$uid,"track_index":$index,"track_uri":$track},"player_options_override":{}},"logging_params":{"page_instance_ids":[uuid],"interaction_ids":[uuid],"command_id":<32 hex>},"endpoint":"play"}}`
- Play from the top: the same with `"skip_to":{}`.
- Shuffle-play: the page first sends a separate command
  `{"command":{"shuffling_context":true,"modes":{"context_enhancement":"NONE"},"logging_params":{…},"endpoint":"set_options"}}`,
  then the plain play.
- **Liked Songs** is played as the fixed context `spotify:playlist:37i9dQZF1F5p3rmiWPIYgZ` (the bundle's
  `likedSongsUri`, the same for every account), with `feature_identifier` `your_library`; its songs have no `uid`.

## M1 on the phone (2026-12-09)

Niko ran `docs/spike/M1-checklist.md`; L1–L9 all passed.
- Everything in "Web player API" above works from our own screens: library and playlist paging to the last song,
  a song tapped in the middle plays and then the next one, Play (in order), Shuffle (`set_options` then `play`),
  Liked Songs (fixed context + `track_index`). The trimmed play command (no `feature_version`, no page or
  interaction ids, sent from the extension) is accepted.
- The mini-player, Now Bar and notification still control playback. The watch was not re-checked in this
  session; `dumpsys media_session` still lists our session as the media button session.
- **Memory pressure while paused.** After more than an hour paused with the app in the background, a phone-wide
  memory crunch (lmkd reaped dozens of apps' processes) also reaped our Gecko content (`sandboxed_tab`), `media`
  and `gpu` processes, at oom_score_adj 900–995. The crash rebuild started at once, still in the background, and
  was reaped again: four rebuilds in about a minute. When Niko opened a playlist it worked after a few seconds.
  The login token came back with the reloaded page (`diag: session: token renewed`); the http-401 wait path did
  not trigger that time. Idea, not done: put off the rebuild until the app comes to the front or something asks to
  play.
- Niko's wishes from the check (later milestones): Spotify's "add songs" suggestions at the bottom of his own
  playlists; Search (M2); a fuller mini-player (M3/M6).

## Search, artist and album (2026-12-09)

Recorded with the API trace while Niko searched, opened an artist and an album and tapped songs in the web player
(build `web-player.5dbe8338.js`), then read with read-only probes. Shapes are in `tools/adapter-test/fixtures/`
(`searchDesktop*.json`, `queryArtistOverview*.json`, `getAlbum.json`) with fake values.

| What | Operation | Variables (`$` = our input) | Answer |
|---|---|---|---|
| Search, grouped | `searchDesktop` | `{searchTerm:$query, offset:0, limit:$limit, numberOfTopResults:5, includeAudiobooks:true, includeArtistHasConcertsField:false, includePreReleases:true, includeLocalConcertsField:false, includeAuthors:true}` | `data.searchV2` with sections `tracksV2.items[].item`, `artists.items[]`, `albumsV2.items[]`, `playlists.items[]` (plus podcasts, episodes, audiobooks, users, genres, authors we ignore) and `topResultsV2.itemsV2[].item` (mixed: `ArtistResponseWrapper`, `TrackResponseWrapper`, `SearchSectionEntity`, …). No `query` field: echo our own. About 280 KB for limit 10. |
| Artist page | `queryArtistOverview` | `{uri:$uri, locale:"", preReleaseV2:true, includeMusicVideoPreviews:false}` | `data.artistUnion {uri, profile.name, visuals.avatarImage.sources[], discography {topTracks.items[{uid, track}], popularReleasesAlbums.items[{uri, name, type, date.year, coverArt}], albums, singles, compilations}}`. Popular songs have no album name; their `uid`s differ on every answer. |
| Album songs | `getAlbum` (all pages; `queryAlbumTracks` shares its hash) | `{uri:$uri, locale:"", offset:$offset, limit:$limit}` | `data.albumUnion {uri, name, artists.items[], coverArt.sources[], date.isoString, tracksV2 {totalCount, items[{uid, track}]}}`; songs carry no cover or album name, and there is no `pagingInfo` (use our own offset). The `uid`s are stable and match what the page plays. |

The page itself now searches with `searchTopResultsList` (one mixed list of 10, `query` not `searchTerm`) and
`searchSuggestions` while typing; `searchDesktop` still answers and is the one with grouped sections. When Niko
picked a result the page also sent `saveRecentSearches` (a mutation: we never send it).

**Where the search hashes live.** `searchDesktop` and `searchTopResultsList` are defined only in the later script
`xpui-routes-search.<hash>.js`, which the page loads when someone searches in it. The main bundle names all 166
later scripts in its webpack runtime: `u.u=e=>""+(({<id>:"<name>",…})[e]||e)+"."+({<id>:"<hash>",…})[e]+".js"`
(77 of them have no name and use the id), served from `https://open.spotifycdn.com/cdn/build/web-player/`. All 166
together are about 6 MB. `queryArtistOverview` is defined twice: in the main bundle (`eafb1620…`, what the page
sends) and with a different hash in chunk `8436` — the main bundle's must win. `getAlbum`, `queryAlbumTracks` and
`searchSuggestions` are in the main bundle.

**Playing** (all `play` commands as in "Web player API", `play_origin.referrer_identifier` `search`):
- A song tapped in search results: context is **the song itself** (`spotify:track:<id>`), `skip_to {}`,
  `feature_identifier` `search`. Autoplay carries on after it.
- An artist's play button: context `spotify:artist:<id>`, `skip_to {}`.
- A popular song on an artist page: context `spotify:list:popular-release-segments-main-roles:artist_<id>` with
  `skip_to {track_uid, track_uri}` (the uid comes from the page's own copy of that list, so we send uri + index).
- An album song: context `spotify:album:<id>`, `skip_to {track_uid, track_index, track_uri}`; album shuffle-play
  sent `set_options` with `shuffling_context:true` first, as for playlists.
- After a play the page also sends `update_context` commands (it refreshes the queue); we don't need them.

During this session Android killed the hidden player's process six times between 16:41 and 17:00 while the phone
was busy with other apps; the app rebuilt it each time.

## M2 on the phone (2026-12-09)

Niko ran the M2 checklist (S1–S9 and S5b): all passed. Search shows a top result, songs, artists, albums and
playlists; a song from search plays and autoplay carries on; the results always match the box; a popular song
further down an artist page (the 7th) plays exactly that song in the `popular-release-segments` list context with
uri + index; album and public playlist pages play; Back returns to the same search; nonsense and emoji are fine.

- **Hashes from later scripts work.** At page start: `diag: hashes: 85 from web-player.5dbe8338.js, 166 later
  scripts listed`. The first search reads the hinted scripts (`xpui-routes-recent-searches`, then
  `xpui-routes-search`): `searchDesktop found after 2 chunks 95ms`. What each script defined is kept in the
  extension's storage (`dsfHashes`), so after the app was swiped away and opened again the search found its hash
  without downloading anything (no "found after" line).
- **Album paging, checked with read-only probes** on a 100-song album found by searching "100 greatest classical":
  `getAlbum` at offset 0 and 50 with limit 50 gives 50 + 50 songs with no overlap, and the second page equals songs
  51–100 of a limit-100 answer (limit 100 is accepted too). The app asks 50 at a time, as the web player does.
- **Small gaps left for later** (found by the final review, not seen on the phone): a full scan of all 166 scripts
  (only if Spotify drops `searchDesktop`) holds other calls back while it runs; a script the extension reads for a
  hash is downloaded twice; the stored hash list is never pruned; a search in the first half-second after a Spotify
  release can say "Spotify changed something" until Retry; the artist page reloads on Back from an album (fixed 2026-12-13).

## Now Playing (2026-12-09)

Recorded with the API trace while Niko used the web player (⏭, seek, shuffle, repeat all/one/off, queue, lyrics, ♡
and un-♡ on one song, ⏭ from the app with the page hidden and from the lock screen), then read with read-only
probes (`probe`, and `probe-get` for plain GETs). Shapes are in `tools/adapter-test/fixtures/` (`cluster*.json`,
`decorateContextTracks.json`, `areEntitiesInLibrary.json`, `canvas*.json`, `lyrics-*.json`, `*-command.json`,
`*-request.json`) with fake values.

**Spotify's web API is closed to us.** `https://api.spotify.com/v1/me/player`, `/queue`, `/currently-playing` and
even `/v1/me` all answer **http-429** with the web player's login, from the very first request and again after a
ten-minute pause. Don't build on it.

**The player state: `GET <spclient>/connect-state/v1/cluster`** (read-only, the page's session headers) answers
`{timestamp, active_device_id, player_state}`. `player_state` has `track {uri, uid, metadata {title, artist_name,
artist_uri, artist_name:1, artist_uri:1, album_title, album_uri, image_url, duration}}`, `options {shuffling_context,
repeating_context, repeating_track}` (booleans), `context_uri`, `context_metadata.context_description` (the
playlist's name, for example), `index.track`, `prev_tracks[]` (10) and `next_tracks[]` (up to 80). Numbers like
`duration` and `position_as_of_timestamp` are strings. In `next_tracks` only the first item carries `metadata.title`;
the rest are bare `{uri, uid, metadata {iteration}, provider}`. A `spotify:delimiter` item marks the end of the
context (an artist list of 47 at song 16: the delimiter was item 31); `provider` is `context`, `queue` or
`autoplay`. Other GETs tried: `connect-state/v1/devices` 404, `connect-state/v1/devices/hobs_<id>` 405,
`track-playback/v1/devices/<id>/state` 403.

What the page reports about itself (`PUT track-playback/v1/devices/<id>/state`) holds only `state_ref`,
position, duration and `paused`: no shuffle, repeat or queue.

| What | How | Answer |
|---|---|---|
| Song names, artists, album, cover (one or many) | `decorateContextTracks` `{uris:[…]}` (main bundle, `383de002…`; the page uses it to name queue songs) | `data.tracks[]`: `Track {uri, name, duration.totalMilliseconds, albumOfTrack {uri, name, coverArt.sources[]}, artists.items[{uri, profile.name}], contentRating.label}`, or `NotFound`/`GenericError`/`RestrictedContent` |
| Moving video | `canvas` `{trackUri}` | `data.trackUnion.canvas {url, type, fileId, uri}` or `canvas: null`; `url` is `https://canvaz.scdn.co/upload/artist/<id>/video/<hex>.cnvs.mp4`, type `VIDEO_LOOPING_RANDOM` |
| Is it in Liked Songs | `areEntitiesInLibrary` `{uris:[track]}` | `data.lookup[0].data.saved` |
| ♡ | `addToLibrary` mutation `{libraryItemUris:[track], interactionId:<uuid>}` | |
| un-♡ | `applyCurations` mutation `{input:{curations:[{contextUri:"spotify:collection:tracks", curationType:"UNCURATE"}], itemUris:[track]}}` | (`removeFromLibrary` exists too, sharing `addToLibrary`'s hash; the page doesn't use it) |
| Lyrics | `GET <spclient>/color-lyrics/v2/track/<id>?format=json&vocalRemoval=false&market=from_token` (the page adds `/image/<encoded cover URL>`; not needed) | `{lyrics {syncType "LINE_SYNCED"/"UNSYNCED", lines[{startTimeMs (string), words, endTimeMs "0"}], capStatus, previewLines[]}, hasVocalRemoval}`; empty `words` mark gaps. Niko's free account: `capStatus` **UNCAPPED**, so Spotify goes first |

Hashes (web-player bundle of 2026-12-09): `canvas` `575138ab…`, `areEntitiesInLibrary` `13433799…`, `addToLibrary`
`896ebcb4…`, `applyCurations` `05b739a3…`, all in the main bundle.

**Commands** (connect-state, as in "Web player API"): shuffle is M1's `set_options {shuffling_context}`; repeat is
`set_options {repeating_context, repeating_track}`: all = `true, false`, one = `true, true`, off = `false, false`.
Dragging the seek bar sent **no** command (the page seeks its own player); we use Spotify Connect's standard
`{command:{value:<ms>, endpoint:"seek_to"}}` to our own device, to be checked on the phone (fallback: GeckoView's
media session `seekTo`).

**The song signal.** For every new song the page sends `canvas {trackUri}` with that song's exact uri: with the page
shown, hidden, and for ⏭ from the lock screen. With the page hidden it came 20–150 ms after Gecko's metadata
changed; with the page shown and ⏭ pressed in it, 1.3 s before. It was never sent for a song that wasn't playing
(`track-playback/v1/media/<uri>` is, for the next song, so it's no signal). The page asks for `canvas` because its
Now Playing panel is open; Spotify remembers that panel, but if it were ever closed the signal would stop, so the
app treats a signal older than Gecko's last song change (by more than 3 s) as stale.

## "Spotify can't play this right now" and the engine's processes (2026-12-10)

Niko (build ee4954a): after about ten songs and a few muted ads the music stopped; Show web player said "Spotify
can't play this right now"; only closing and reopening the app helped. Found on the phone the next day:

- **GeckoView runs the engine in several processes:** the page (`:sandboxed_tab_…`, isolated), **`:media`** (Gecko's
  remote codecs *and* the Widevine bridge, `RemoteMediaDrmBridge`), `:utility`, `:gpu`, `:crashhelper`. Android's own
  record of their ends: `adb shell dumpsys activity exit-info io.github.nike442.despotifuck` (keeps only the last ~16).
- **Killing only `:media` while a song plays reproduces it:** `GeckoRemoteManager: remote codec is dead`, a decode
  error, "Media resource blob:… could not be decoded", `MediaKeySession.close` rejected; Spotify skips on, the media
  session says playing, but the audio player is released (`dumpsys audio`: no `state:started` for our uid) and the
  page never recovers. Gecko starts a new `:media`, but the page's DRM session was in the dead one. Killing
  `:utility` while playing changes nothing.
- **Priorities (oom_score_adj):** while playing, main 50, page 200, `:media` 200 (it inherits from the page that
  binds it), `:utility` 900, `:gpu` 920; paused 30 s, main/page/`:media` 700. The phone is often short of memory
  (2026-12-10 15:33 Android closed the whole app twice, and `:media` at 15:35 and 16:06, the page several times).
- **Not every `:media` end matters:** Gecko ends an idle one itself (a plain kill signal, e.g. 15:53:54 right after
  start-up), and Android closed an unused one at 16:06:37 while the music played on. So the app suspects the sound
  part only once the music failed: it stopped without a pause being asked (a `:media` end within 5 s before), or ▶
  (⏭/⏮ while playing) didn't start it within 4 s (a `:media` end since the page started). Then it rebuilds the page.
- **Resuming after any rebuild:** a fresh page makes no media session until it plays, so the old "play when the
  session appears" never fired. Now the app reads Spotify's player state (the cluster; no device needed for reads)
  and plays the same song from the same source, then `seek_to` back to the spot. The new page names its device a
  few seconds after loading, and Spotify's servers answer **http-404** to commands for it for a further ~6 s:
  the resume retries through both (13–17 s from the kill to music). `seek_to` works (first checked here).
- Testing these on the phone (debug build only, our own processes): `adb shell run-as io.github.nike442.despotifuck
  kill -9 <pid>` with `adb shell pidof io.github.nike442.despotifuck:media`. It stops the music: only with Niko's OK.
- The app log now carries the time on each line, Spotify's failed requests (`diag: spotify request failed http-503
  <host>/<service>`), play/pause changes, and `diag: Android closed :media (low memory) at …` at start-up, on a
  rebuild and when the music stops.

## Playlists (2026-12-10)

Recorded with Niko on a throwaway playlist he made ("DSF test"), then probed with the extension's own calls. Raw
files: `logs/trace-m3b*.txt`, `logs/api-dumps-m3b*`, `logs/m3b-*.json` (never committed).

| What | Request | Answer / notes |
|---|---|---|
| A song's playlist list with ticks (the "Save in" list and the ··· menu's "Add to playlist") | pathfinder `editablePlaylists` `{offset:0, limit:50, textFilter:"", uris:[<track>]}` | `data.me.editablePlaylists {items[], totalCount, pagingInfo}`; each item `{curates: bool (the tick), pinned, item:{__typename, _uri, data}}`: `PlaylistResponseWrapper`/`Playlist` (`name`, `uri`, `images.items[0].sources[]`), `LibraryPseudoPlaylistResponseWrapper`/`PseudoPlaylist` (Liked Songs first, pinned; counts in the total), `LibraryFolderResponseWrapper`/`Folder` (from the bundle, with `folderUri`; Niko has no folders). **`uris: []` is refused** (`GenericError` "Could not fetch items"). |
| Can I change this playlist? | pathfinder `playlistPermissions` `{uri}` (the page asks on every playlist open) | `data.playlistV2.currentUserCapabilities.canEditItems` (true for his own, false for Spotify's) |
| Tick / untick in the list | pathfinder `applyCurations` `{input:{curations:[{contextUri:<playlist>, curationType:"CURATE"\|"UNCURATE"}], itemUris:[<track>]}}` | the same op and hash as M3's un-♡ (with Liked Songs' `spotify:collection:tracks`) |
| ··· → **Remove from this playlist** | **the same `applyCurations` UNCURATE**, by song | not `removeFromPlaylist` with row uids (that op is in the bundle but wasn't sent) |
| Recommended songs → Add | pathfinder `addToPlaylist` `{playlistItemUris:[<track>], playlistUri, newPosition:{moveType:"BOTTOM_OF_PLAYLIST", fromUid:null}, interactionId:<uuid>}` | the bundle's other move types: `BEFORE_UID`, `AFTER_UID`, `TOP_OF_PLAYLIST` (`fromUid` = a row's uid) |
| Recommended songs (on opening the playlist; Refresh) | `POST spclient.wg.spotify.com/playlistextender/extendp/` `{playlistURI, trackSkipIDs:[ids], numResults:10}` (the extension's own spclient origin answers it too) | `{recommendedTracks:[{id, originalId (track uri), name, artists:[{id,name}], album:{id, name, imageUrl (~300 px), largeImageUrl}, duration (ms), explicit, popularity, score, contentRating}], request, details}`. Skipping the first ten ids gives ten new ones (no overlap): that is Refresh. |

The trace dumps only the first request of each operation, so the removal was recorded again on its own. No
free-account limit showed up.

**On the phone (2026-12-10, Claude driving the app with Niko's OK):**
- `applyCurations` CURATE (the "+" sheet's tick) adds the song at the **end** of the playlist, like ⊕.
- `addToPlaylist` with `BEFORE_UID` and the next row's uid puts a removed song back in its old spot (Undo of
  "Remove from this playlist"; checked by reopening the playlist). If Spotify ever refuses it, the app adds at the end.
- Undo of "Remove from Liked Songs" (`addLibraryItems`) puts the song at the top of Liked Songs.
- About 20 changes in a row: no free-account limit, every answer `errors=0`.
- The Undo message lasts about 4 s. A tap meant for it once landed on what was under it after it had gone (a playlist
  row in the sheet), so it now sits over things a stray tap can't change: the song row in the sheet, the picture on
  Now Playing, the tab bar elsewhere.
- Not tried: CURATE on a song already in the playlist (the app never sends that on purpose).

**Left for later (M3b review, minor):** a timed-out tick whose re-check also fails stays as guessed, and the re-check
can re-sort the rows under the finger; a failed Undo of a list's own change doesn't reload that list; local-file rows
get Add/Remove menu items that always fail (fixed 2026-12-13: no menu); Recommended songs (with Refresh) vanish once all
ten are added, until the playlist is reopened (fixed 2026-12-13: new ones load); a folder answer of another shape is skipped without a `diag` line; removing the row after one
Undo put back sends its own Undo to the end; a failed removal's put-back can land in a list that just reloaded;
changes are by song, so Undo of ⊕ also takes out an older copy of the same song; the "+" sheet can come back after a
logout and login; the sheet's error box has no spinner while it retries; a sheet row isn't busy while its Undo runs.

## Home and Settings (2026-12-10)

Recorded by Claude driving Debug → Show web player (Niko's standing OK), then probed with the extension's own call.
Raw files: `logs/trace-m4.txt`, `logs/api-dumps-m4*` (never committed).

| What | Request | Answer / notes |
|---|---|---|
| Spotify's Home (its top tiles first) | pathfinder `home` (hash `b1580163…`) `{includeHomeChapterVideoCards:false, homeEndUserIntegration:"INTEGRATION_WEB_PLAYER", timeZone:<IANA zone>, sp_t:<the page's device id>, facet:"", sectionItemsLimit:10, includeEpisodeContentRatingsV2:true}` | `data.home.sectionContainer.sections.items[]`; the **first** section has `data.__typename:"HomeShortsSectionData"` (no title) and holds the tiles: `sectionItems.items[]` = `{uri, data, content:{__typename, data}}`, 10 items, in Spotify's order (the web player shows 8). Kinds seen: `PlaylistResponseWrapper`/`Playlist` (`name`, `images.items[0].sources`), `AlbumResponseWrapper`/`Album` (`name`, `coverArt.sources`), `ArtistResponseWrapper`/`Artist` (`profile.name`, `visuals.avatarImage.sources`), **Liked Songs** = uri `spotify:user:<id>:collection` with `content.__typename:"UnknownType"` and no name or image, and elsewhere on Home `PodcastOrAudiobookResponseWrapper`, `EpisodeOrChapterResponseWrapper`, `ListResponseWrapper`. Other sections: "Made For …", "Your top mixes", `HomeRecentlyPlayedSectionData` ("Recents")… |
| The page also asks | `feedBaselineLookup {uris:[…]}`, `lookupChildEntities` | not needed for the tiles |
| Profile | `profileAttributes` (as M1) | the picture is `me.profile.avatar.sources`; Niko's account has none (`avatar: null`; the web player draws the name's first letter, and so does Settings) |
| **Autoplay** | — | **The web player has no Autoplay setting** (its Settings: account, language, audio quality, library, display, videos, equaliser, privacy). So M4 has no Autoplay row (spec). |

`sp_t` is in the page's own request, but `home` answers the same without it (probed with `sp_t:""` and
`timeZone:"UTC"`: 31 sections, the tiles first), so the extension sends `sp_t:""` and the phone's time zone.

**On the phone (2026-12-10):** the six tiles matched the first six of the web player's Home, in order. The first
start had no saved Home, the playlists came before the tiles, and the grid kept "Your playlists" on top, so the
tiles were scrolled up out of sight; fixed by giving Home's full-width items no keys (the grid keeps its place by
position). Spotify's tile order moves with what was played lately (DSF test, played in the M3b checks, was first).

**Log out** clears `spotify.com`'s cookies, DOM storage and site data through GeckoView's
`StorageController.clearDataFromBaseDomain`, then loads the player again; the `sp_dc` check then reports logged
out. uBlock and the app's own extension keep their data (other domains). The extension is told `{"cmd":"logout"}`
and forgets its copied login (headers, spclient host, device), so calls wait (`no-session`) for the next login's page.

**On the phone (Niko, 2026-12-10):** Log out worked (`logout: done`, then `accounts.spotify.com/login`). Logging back
in with the password, Spotify sent the page to `challenge.spotify.com` with a reCAPTCHA "I'm not a robot" box; in
the engine the box only took a blue focus outline and never ticked. The login screen then had no way back (Back
left the app, and reopening showed the same page), so Niko cleared the app's data himself. **"Log in with email
code" worked** (the login screen's tip already says so). Since then the login screen has **Start over** (reloads
the login page) and Back steps back inside Spotify's pages (GeckoView's `onCanGoBack`). After the data clear the
app set itself up again on its own (uBlock reinstalled from AMO, status-bar chip allowed).

**Left for later (M4 review, minor):** after Log out the old search, Now Playing and media card stay until something
new plays (and Log out pauses through the engine, not the service's command); if Log out works but the logged-out
check never comes, Home asks nothing until a restart; Settings shows "Couldn't load your account" over a name it
already had when a refresh fails; tile kinds the extension doesn't know aren't logged; `allowBackup="true"` lets the
saved Home go to Android's Google backup (a manifest change: Niko's call); `forgetAccount` repeats PlaylistEdits'
"recent" key; small tidying (a misplaced doc comment in `calls.js`, unused test imports).
**Done in M6 (2026-12-11):** Log out pauses through the service and forgets the song, search, Now Playing and the
media card; Home asks again 15 s after Log out even without the logged-out check; Settings keeps the name when a
refresh fails; Google backup is off; `forgetAccount` uses `PlaylistEdits.KEY`; the unused test imports are gone. Still
open: unknown tile kinds aren't logged; the doc comment in `calls.js`.

## Search: all songs (2026-12-10)

The web player's **Songs** filter on a search asks Pathfinder op **`searchTracks`** (query, hash
`b02683192a98dde7966b5e6655a79eeb62713eab703eda9902c932818dd52751`), defined in the search chunk
`xpui-routes-search.*.js` next to `searchDesktop`, so `chunkHints` finds it there too. Read from that chunk in a
logged-out browser (the phone was busy; nothing of Niko's account was involved).
- Variables (the chunk's defaults plus the caller's): `searchTerm`, `offset`, `limit`, `numberOfTopResults: 20`,
  `includePreReleases: false`, `includeAlbumPreReleases: false`; we also send `includeAudiobooks: true` as
  `searchDesktop` does.
- Answer: `data.searchV2.tracksV2` with `totalCount`, `pagingInfo.nextOffset` and `items`, each item
  `{item: TrackResponseWrapper {data: Track}, matchedFields}`: the same song shape as `searchDesktop`'s `tracksV2`.
- On the phone (M6): pages of 100 songs; `totalCount` stops at 1000, so a common word ends after 1000 songs.
- Fixtures: `search-tracks.json`, `search-tracks-request.json` (fake values).

## M6 on the phone (2026-12-11)

- **Niko's phone has Android's window blur off** (`dumpsys window`: `mBlurEnabled=false`). Haze can't blur across
  windows (a sheet showed nothing), so sheets and dialogs are a deep tint (`FrostSheetTint`, 95%) with
  `FLAG_BLUR_BEHIND` where a phone allows it. Panels (tab bar, mini-player) blur the screens with Haze, under an 80%
  tint so their text reads over a white cover (`PanelColors`, tested).
- **Song colours:** Palette's swatches, darkened until the grey text has 4.5:1 (`SongWash`); a near-white cover gives a
  dark grey. The ad's picture is ignored, also right after the ad.
- **Put-off rebuild** (`RebuildGate`): when Android closes the page while paused and in the background, the log says
  `page closed while paused in the background — rebuild put off`; the next play (watch, earbuds, app) logs `rebuilt on
  play` and resumes the song from its spot. Testing it: every engine process runs under the app's own user, so
  `adb shell run-as io.github.nike442.despotifuck kill -9 <pid>` works on the page (`:sandboxed_tab_…`, the one with
  the most memory) as well as `:media`.
- Checklist: `docs/spike/M6-checklist.md`. Decisions and deferred small findings: `docs/spike/M6-M7-decisions.md`.

## M7: Customization (2026-12-11)

- Settings live in prefs `dsf-settings`, one key per setting (`look`, `songColours`, `gradient`, `customTop`,
  `customMid`, `tabs`, `pauseAtZero`, `pauseOnDisconnect`); a broken value falls back alone; Log out keeps them.
- **The sound rules** live in `PlaybackService` and press pause and play through `send(…, byRule = true)`; any other
  press forgets a volume pause. The volume is watched two ways (the `Settings.System` observer and Android's
  `android.media.VOLUME_CHANGED_ACTION`), acting only when (volume, output) really changes; the output is
  `getAudioDevicesForAttributes(USAGE_MEDIA)` (Android 13+), since each output keeps its own volume. The resume is
  forgotten on: another press, the song playing, a different output, a device added or removed, headphones going
  ("becoming noisy"), more media players than the fewest seen since the pause (another app's sound; Android doesn't say
  whose a player is), the switch off, or 5 minutes. For 3 s after a press, what was asked counts over the player's
  report (it lags). Log lines: `diag: volume at zero → paused`, `diag: volume up → playing again`, `diag: headphones
  gone → paused`, `diag: volume pause forgotten (<why>)`.
- Checklist: `docs/spike/M7-checklist.md` (C1–C4 by Claude, C5–C13 by Niko on 2026-12-11: all passed).

## "Starting Spotify…" that never ends (2026-12-13)

- Niko opened the app after it had sat in the background: every screen showed the spinner with "Starting Spotify…"
  until he swiped the app away (about a minute). The app's own log was gone (it lived only in memory). Android's event
  log (`adb logcat -d -b events`, kept far longer than the main log) showed the sequence: Android closed the app's main
  process to free memory, restarted the music service alone in a new process (`START_STICKY`), then **stopped it as
  idle** a minute later (`am_stop_idle_service`: an app in the background may not keep a plain started service). The
  process lived on, and opening the app started a new `PlaybackService` in that same process.
- GeckoView allows one runtime per process (`sharedRuntime`), so Gecko and the built-in extension lived on too. The
  extension connects with `connectNative` once and reconnects only when its port closes; the old engine's `close()`
  closed only the page, so the extension stayed wired to the dead engine. The new engine never got a port: every call
  failed `no-bridge` (retried for 30 s, then an error), and the login state went to the dead engine, so `loggedIn`
  stayed unknown and every spinner said "Starting Spotify…".
- Fix (`ExtensionLink`): `close()` tells the extension its page is gone (`page-new`) and hangs up, and the closed
  engine refuses later tries. The extension tries again every 2 s and reaches the new engine, which gets the login
  state at once (the extension resends it on every new connection). Log line: `diag: engine started again in the same
  process`.
- The app's log is now also kept in `files/dsf-log.txt` (`LogFile`; see CLAUDE.md), so a report like this one can be
  read after the fact.

## Cleanup round (2026-12-13)

Niko asked for the rough edges left by M3b–M7 to be cleaned up. Fixed, test first (and checked on the phone where it
shows):
- **A lyric tap (or the seek bar) on a fresh page** after a rebuild: the page has no media session, so Spotify's seek
  can't land; the spot is kept (`AskedSpot`, log `diag: seek kept for the next play`) and the next play starts there.
  Phone: paused at 0:03, rebuilt on opening, tapped a line at ~0:44 → played from ~0:44.
- **An Undo shows at once:** a plain message on screen gives way (`makeRoomForUndo`). A message still waiting in line
  goes first (rare).
- **"See all songs"** only when Spotify found more songs than shown: the extension's search answer now carries
  `tracksTotal` (`searchV2.tracksV2.totalCount`); without it, a full list of ten counts as "maybe more". Spotify
  fuzzy-matches so much that every word tried on the phone had more than ten.
- **Recommended songs:** adding the last one loads new ones (`Suggestions.emptied`); the section stays meanwhile.
- **Local files** in a playlist (`spotify:local:…`) get no song menu: Spotify can't add, remove or look them up.
- **The Undo message stays frosted** with the Solid look (`panelFill`: the Look setting is for the tab bar and the
  mini-player); over Now Playing it gets the plain tint, not a blur of the screens hidden under it.
- **An artist page is kept while Back can reach it** (`PageMemory`, with its scroll position): Back from its album
  shows it at once, where it was. It is forgotten once it's no longer under the page on screen.
- **The colour picker** keeps out of the side Back-gesture zone. Niko's phone reports none (`dumpsys window`:
  `systemGestures` left/right 0; Back is a swipe from the bottom), so there nothing changed.
Still left (small, mostly invisible): `docs/spike/M6-M7-decisions.md` lists the rest.
