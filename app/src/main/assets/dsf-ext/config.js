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
    bundle: { host: "open.spotifycdn.com", pathPrefix: "/cdn/build/web-player/" },
    /** How the web player's scripts define GraphQL operations: new X.l("name","query","<sha256>",null). */
    hashPattern: '"([A-Za-z0-9_]+)","(query|mutation)","([0-9a-f]{64})"',
    /** Used only until the page's own bundle has been read (web-player.5bfda8b0.js, 2026-12-08). */
    fallbackHashes: {
      profileAttributes: "08ffb4730af3746e04a8301396f20875dbbce10c75243803091a9274eacc8ac0",
      libraryV3: "83c39c86ce0bd2f045ba068154ef1bf7a75483951fa1c7f1bf28a77b9540f38c",
      fetchPlaylist: "9d10e82a075b6d371a5a8161fc8b1b802ca55971d52bb79d127a0251a432c57e",
      fetchLibraryTracks: "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240",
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
    },
    /** What the web player plays Liked Songs as: one fixed id for every account (bundle's likedSongsUri). */
    likedSongsUri: "spotify:playlist:37i9dQZF1F5p3rmiWPIYgZ",
    /** Where the page's own player device id shows up (first group), on a *spclient* host. */
    deviceIdFrom: [
      "/track-playback/v1/devices/([^/]+)",
      "/connect-state/v1/devices/hobs_([^/]+)",
      "/connect-state/v1/player/command/from/([^/]+)/",
    ],
  };

  if (typeof module !== "undefined" && module.exports) {
    module.exports = config;
  } else {
    root.DsfConfig = config;
  }
})(this);
