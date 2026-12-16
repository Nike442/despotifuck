/*
 * Everything the bridge knows about Spotify's web player API, as data. Values recorded with the API trace
 * on 2026-12-08 (docs/spotify-adapter-notes.md, "Web player API"). When Spotify changes something, fix it here.
 *   $name  in a template = an input filled by calls.js (missing input → key dropped)
 */
(function (root) {
  "use strict";

  const config = {
    pathfinderUrl: "https://api-partner.spotify.com/pathfinder/v2/query",
    /** Request headers copied from the page's own API calls (names in lower case). */
    copyHeaders: ["authorization", "client-token", "app-platform", "spotify-app-version"],
    /** Hosts whose requests carry the page's session. */
    sessionHosts: ["api-partner.spotify.com"],
    /** Hosts (name contains) whose requests also show a renewed token; the page talks to them far more often. */
    tokenHostParts: ["spclient"],
    /** After an http-401, how long to wait for the page to renew its token before giving up. */
    tokenWaitMs: 8000,
    /** After a transfer, how long the page gets to report its player before a refused command is tried again. */
    transferWaitMs: 1500,
    /** How long a newly registered player gets before a command is sent to it (see calls.js command). */
    deviceSettleMs: 4000,
    bundle: { host: "open.spotifycdn.com", pathPrefix: "/cdn/build/web-player/", mainPattern: "^web-player\\.[0-9a-f]+\\.js$" },
    /**
     * How the main bundle names its later scripts (webpack runtime, recorded 2026-12-09):
     *   u.u=e=>""+(({<id>:"<name>",…})[e]||e)+"."+({<id>:"<hash>",…})[e]+".js"
     * Groups: 2 = the names map, 3 = the hashes map. A chunk without a name uses its id.
     */
    chunkMap: {
      pattern: '=([A-Za-z_$][\\w$]*)=>""\\+\\(\\(\\{([^}]*)\\}\\)\\[\\1\\]\\|\\|\\1\\)\\+"\\."\\+\\(\\{([^}]*)\\}\\)\\[\\1\\]\\+"\\.js"',
      namesGroup: 2,
      hashesGroup: 3,
    },
    /** Which chunks to read first when looking for an operation (part of the chunk file name). */
    chunkHints: { searchDesktop: "search", searchTracks: "search" },
    /** How the web player's scripts define GraphQL operations: new X.l("name","query","<sha256>",null). */
    hashPattern: '"([A-Za-z0-9_]+)","(query|mutation)","([0-9a-f]{64})"',
    /** Used only until the page's own bundle has been read (web-player.5bfda8b0.js, 2026-12-08). */
    fallbackHashes: {
      profileAttributes: "08ffb4730af3746e04a8301396f20875dbbce10c75243803091a9274eacc8ac0",
      libraryV3: "83c39c86ce0bd2f045ba068154ef1bf7a75483951fa1c7f1bf28a77b9540f38c",
      fetchPlaylist: "9d10e82a075b6d371a5a8161fc8b1b802ca55971d52bb79d127a0251a432c57e",
      fetchLibraryTracks: "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240",
      // web-player.5dbe8338.js, 2026-12-09 (searchDesktop from its chunk xpui-routes-search)
      searchDesktop: "dd4baf2c2759133c5422531bda654eadd8363589991778e0496abb8b9d9a40bc",
      // M6: the search's Songs list, from xpui-routes-search.a73ddb3c.js (2026-12-10)
      searchTracks: "b02683192a98dde7966b5e6655a79eeb62713eab703eda9902c932818dd52751",
      queryArtistOverview: "eafb1620d783ece118e72fbfede2b0064483e029d3c1aafafa1c2de0e25a89e7",
      getAlbum: "0b6ce3511e1b02e4a40fa95440f992acbe85080eb308af9194322d708fc1914f",
      // M3, the main bundle of 2026-12-09
      decorateContextTracks: "383de00240775c39a6afe0b1055dc562b2a3930894201f9762f3fc32a74971c7",
      areEntitiesInLibrary: "134337999233cc6fdd6b1e6dbf94841409f04a946c5c7b744b09ba0dfe5a85ed",
      canvas: "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f",
      addToLibrary: "896ebcb47815681340860d121cb5d494e157e2a78d3950385cd54e0393c67148",
      applyCurations: "05b739a3a73091c213385233b9d3ed8a857c2ca29d2eebadb3d04ed12e288697",
      // M3b, recorded 2026-12-10
      editablePlaylists: "d5c4b8096437dcc2ac9528c91dfcd299e35b747cda2f8f75d28f41f49c5092ba",
      home: "b15801631eddd11480e2ffff75f2e7e68678c3f2fa4e9893829ee6b7dff1ff0b",
      playlistPermissions: "e43d1d35f231cf289c23c9d9c489f4a4f502e4eda09839c530608f107b6556b8",
      addToPlaylist: "b907ad6b088d5bf7680fa81198996d58398c2d55dfcdf59fcc959e0be98a418a",
    },
    ops: {
      me: { op: "profileAttributes", variables: {} },
      playlists: {
        op: "libraryV3",
        variables: {
          filters: ["Playlists"], order: null, textFilter: "",
          features: ["LIKED_SONGS", "YOUR_EPISODES_V2", "PRERELEASES", "PRERELEASES_V2", "CLIPS", "EVENTS"],
          limit: "$limit", offset: "$offset", flatten: true, expandedFolders: [], folderUri: null,
          includeFoldersWhenFlattening: false,
        },
      },
      playlist: {
        op: "fetchPlaylist",
        variables: {
          uri: "$uri", offset: "$offset", limit: "$limit",
          enableWatchFeedEntrypoint: true, includeEpisodeContentRatingsV2: true,
        },
      },
      liked: { op: "fetchLibraryTracks", variables: { offset: "$offset", limit: "$limit" } },
      // M2 (recorded 2026-12-09): grouped search, artist page, album songs (getAlbum for every page)
      search: {
        op: "searchDesktop",
        variables: {
          searchTerm: "$query", offset: 0, limit: "$limit", numberOfTopResults: 5, includeAudiobooks: true,
          includeArtistHasConcertsField: false, includePreReleases: true, includeLocalConcertsField: false, includeAuthors: true,
        },
      },
      // M6 (2026-12-10): every song for a search, page by page (the web player's Songs filter)
      searchTracks: {
        op: "searchTracks",
        variables: {
          searchTerm: "$query", offset: "$offset", limit: "$limit", numberOfTopResults: 20, includeAudiobooks: true,
          includePreReleases: false, includeAlbumPreReleases: false,
        },
      },
      artist: { op: "queryArtistOverview", variables: { uri: "$uri", locale: "", preReleaseV2: true, includeMusicVideoPreviews: false } },
      album: { op: "getAlbum", variables: { uri: "$uri", locale: "", offset: "$offset", limit: "$limit" } },
      // M3 (recorded 2026-12-09): song names (the page names its queue with this), liked state, ♡, moving video
      tracksInfo: { op: "decorateContextTracks", variables: { uris: "$uris" } },
      saved: { op: "areEntitiesInLibrary", variables: { uris: ["$uri"] } },
      like: { op: "addToLibrary", variables: { libraryItemUris: ["$uri"], interactionId: "$interactionId" } },
      unlike: {
        op: "applyCurations",
        variables: { input: { curations: [{ contextUri: "spotify:collection:tracks", curationType: "UNCURATE" }], itemUris: ["$uri"] } },
      },
      canvas: { op: "canvas", variables: { trackUri: "$uri" } },
      // M3b (recorded 2026-12-10): the playlists Niko can change, with the tick for one song (Spotify refuses the list
      // without a song); whether he can change a playlist (the page asks on every playlist open)
      editable: { op: "editablePlaylists", variables: { offset: "$offset", limit: "$limit", textFilter: "", folderUri: "$folder", uris: ["$uri"] } },
      canEdit: { op: "playlistPermissions", variables: { uri: "$playlist" } },
      // M4: Spotify's Home; its first section (HomeShortsSectionData) holds the top tiles. sp_t isn't needed.
      homeTiles: {
        op: "home",
        variables: {
          includeHomeChapterVideoCards: false, homeEndUserIntegration: "INTEGRATION_WEB_PLAYER", timeZone: "$timeZone",
          sp_t: "", facet: "", sectionItemsLimit: 10, includeEpisodeContentRatingsV2: true,
        },
      },
      // M3b changes (recorded 2026-12-10). A tick, an untick and the page's "Remove from this playlist" are all
      // curations by song; adding a suggestion is addToPlaylist with a position.
      curate: {
        op: "applyCurations",
        variables: { input: { curations: [{ contextUri: "$playlist", curationType: "CURATE" }], itemUris: ["$uri"] } },
      },
      uncurate: {
        op: "applyCurations",
        variables: { input: { curations: [{ contextUri: "$playlist", curationType: "UNCURATE" }], itemUris: ["$uri"] } },
      },
      add: {
        op: "addToPlaylist",
        variables: { playlistItemUris: ["$uri"], playlistUri: "$playlist", newPosition: "$newPosition", interactionId: "$interactionId" },
      },
    },
    /** addToPlaylist's newPosition move types (the bundle's): at the end, or before the row with uid fromUid. */
    addAt: { end: "BOTTOM_OF_PLAYLIST", before: "BEFORE_UID" },
    /** At most this many songs are named in one tracks.info call. */
    tracksInfoMax: 50,
    /**
     * M3 (recorded 2026-12-09): for every new song the page asks for its moving video by the song's exact uri. These
     * requests tell the app which song is playing (nowtrack.js). Values: pathfinder op + the variable holding the uri.
     */
    nowTrack: [{ op: "canvas", variable: "trackUri" }],
    /** Plain GETs with the page's session; "spclient:/" = the page's own spclient host (calls.js spotifyUrl). */
    rest: {
      /** The player as Spotify's servers see it: current song, shuffle/repeat, context, the songs coming next. */
      cluster: "spclient:/connect-state/v1/cluster",
      /** A song's lyrics ($id = the song's id); http-404 when it has none. */
      lyrics: "spclient:/color-lyrics/v2/track/$id?format=json&vocalRemoval=false&market=from_token",
      /** M3b: Spotify's suggestions for a playlist (POST; the page asks when the playlist opens and on Refresh). */
      suggestions: {
        address: "spclient:/playlistextender/extendp/",
        body: { playlistURI: "$playlist", trackSkipIDs: "$skip", numResults: "$count" },
      },
    },
    /** How many suggestions one ask brings (what the page asks for), and how many already-shown ids Refresh skips. */
    suggestionsCount: 10,
    suggestionsSkipMax: 200,
    /** Discovery only: the POST addresses probe-post may send to. Reads only (M3b: the playlist suggestions). */
    probePostAddresses: ["spclient:/playlistextender/extendp/"],
    /** At most this many upcoming songs are passed on (Spotify sends up to about 80). */
    queueMax: 50,
    /** An artist's popular songs play in this list context + the artist id (what the page sends). */
    artistTracksContextPrefix: "spotify:list:popular-release-segments-main-roles:artist_",
    /**
     * Playing: the page's player is told what to play by a command sent to its own device (recorded 2026-12-08).
     * POST <spclient origin> + path. A shuffle choice is its own command, sent first.
     */
    play: {
      path: "/connect-state/v1/player/command/from/$device/to/$device",
      /** Answers to a command meaning the page's player isn't the active one (yet, or any more): transfer, retry. */
      notActive: ["http-404", "http-410"],
      /** What the page sends before its own first play, to make itself the active player (traced 2026-12-15). */
      transferPath: "/connect-state/v1/connect/transfer/from/$device/to/$device",
      transferBody: { transfer_options: { restore_paused: "$restorePaused" }, command_id: "$commandId" },
      body: {
        command: {
          context: { uri: "$context", url: "$contextUrl", metadata: {} },
          play_origin: { feature_identifier: "playlist", referrer_identifier: "your_library" },
          options: {
            license: "tft",
            skip_to: { track_uid: "$uid", track_index: "$index", track_uri: "$track" },
            player_options_override: {},
          },
          logging_params: { command_id: "$commandId" },
          endpoint: "play",
        },
      },
      shuffleBody: {
        command: {
          shuffling_context: "$shuffle",
          modes: { context_enhancement: "NONE" },
          logging_params: { command_id: "$commandId" },
          endpoint: "set_options",
        },
      },
      /** Repeat (recorded): all = context true/track false, one = both true, off = both false. */
      repeatBody: {
        command: {
          repeating_context: "$repeatContext",
          repeating_track: "$repeatTrack",
          endpoint: "set_options",
          logging_params: { command_id: "$commandId" },
        },
      },
      /** Seek: the page seeks its own player without a command; this is Spotify Connect's standard one. */
      seekBody: { command: { value: "$ms", endpoint: "seek_to", logging_params: { command_id: "$commandId" } } },
    },
    /** What the web player plays Liked Songs as: one fixed id for every account (bundle's likedSongsUri). */
    likedSongsUri: "spotify:playlist:37i9dQZF1F5p3rmiWPIYgZ",
    /**
     * Where the page's own player device id shows up (first group), on a *spclient* host. Not the hidden observer's
     * address (connect-state/v1/devices/hobs_<id>): that is another id, and Spotify refuses commands for it (2026-12-15).
     */
    deviceIdFrom: [
      "/track-playback/v1/devices/([^/]+)",
      "/connect-state/v1/player/command/from/([^/]+)/",
    ],
    /** The page's first registration of its player (POST, the id in the body's device.device_id): on a cold start the only place it shows. */
    deviceRegistrationPath: "/track-playback/v1/devices",
  };

  if (typeof module !== "undefined" && module.exports) {
    module.exports = config;
  } else {
    root.DsfConfig = config;
  }
})(this);
