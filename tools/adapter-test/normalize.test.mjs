import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const normalize = require("../../app/src/main/assets/dsf-ext/normalize.js");
const fixture = (name) => structuredClone(require("./fixtures/" + name + ".json"));
const LIKED = "spotify:playlist:37i9dQZF1F5p3rmiWPIYgZ";

test("playlists_mapsFixture", () => {
  const page = normalize.playlists(fixture("libraryV3"));
  assert.deepEqual(page, {
    v: 1, offset: 0, total: 4, next: 4,
    items: [
      { uri: "spotify:playlist:fixtureA", name: "Fixture Playlist A", owner: "Fixture Owner", imageUrl: "https://i.scdn.co/image/fixtureA" },
      { uri: "spotify:playlist:fixtureB", name: "Fixture Playlist B", owner: "Fixture Owner", imageUrl: null },
    ],
  });
});

test("playlist_mapsTracksAndHeader", () => {
  const page = normalize.playlist(fixture("fetchPlaylist"));
  assert.equal(page.v, 1);
  assert.equal(page.contextUri, "spotify:playlist:fixtureA");
  assert.deepEqual(page.header, { name: "Fixture Playlist A", owner: "Fixture Owner", imageUrl: "https://i.scdn.co/image/fixtureA" });
  assert.deepEqual(page.items[0], {
    uri: "spotify:track:fixtureT1", uid: "fixtureU1", title: "Fixture Song 1", artists: ["Fixture Artist", "Fixture Feat"],
    album: "Fixture Album", imageUrl: "https://i.scdn.co/image/fixtureC1", durationMs: 185000, playable: true,
  });
});

test("playlist_skipsEpisodesKeepsLocalFilesUnplayable", () => {
  const page = normalize.playlist(fixture("fetchPlaylist"));
  assert.equal(page.items.length, 2);
  assert.equal(page.items[1].title, "Fixture Local Song");
  assert.equal(page.items[1].playable, false);
  assert.equal(page.items[1].imageUrl, null);
  assert.equal(page.total, 3);
  assert.equal(page.offset, 0);
});

test("playlist_unplayableTrack_isMarked", () => {
  const raw = fixture("fetchPlaylist");
  raw.data.playlistV2.content.items[0].itemV2.data.playability = { playable: false, reason: "NOT_AVAILABLE" };
  assert.equal(normalize.playlist(raw).items[0].playable, false);
});

test("normalize_missingImages_giveNullImageUrl", () => {
  const raw = fixture("fetchPlaylist");
  raw.data.playlistV2.images = { items: [] };
  raw.data.playlistV2.content.items[0].itemV2.data.albumOfTrack.coverArt = { sources: [] };
  const page = normalize.playlist(raw);
  assert.equal(page.header.imageUrl, null);
  assert.equal(page.items[0].imageUrl, null);
});

test("liked_usesLikedSongsContext", () => {
  const page = normalize.liked(fixture("fetchLibraryTracks"), LIKED);
  assert.equal(page.contextUri, LIKED);
  assert.equal(page.header, null);
  assert.equal(page.total, 2);
  assert.deepEqual(page.items[0], {
    uri: "spotify:track:fixtureL1", uid: null, title: "Fixture Liked 1", artists: ["Fixture Artist"],
    album: "Fixture Album", imageUrl: "https://i.scdn.co/image/fixtureL1", durationMs: 200001, playable: true,
  });
});

test("normalize_wrongShape_throws", () => {
  assert.throws(() => normalize.playlists({ data: {} }));
  assert.throws(() => normalize.playlist({ data: { playlistV2: { __typename: "NotFound" } } }));
  assert.throws(() => normalize.liked({ data: { me: {} } }, LIKED));
});

test("pages_nextCountsEveryItemSpotifyReturned", () => {
  // 3 items came back (one an episode, dropped): the next page starts after all 3
  assert.equal(normalize.playlist(fixture("fetchPlaylist")).next, 3);
  assert.equal(normalize.playlists(fixture("libraryV3")).next, 4);
  assert.equal(normalize.liked(fixture("fetchLibraryTracks"), LIKED).next, 2);
  const later = fixture("fetchLibraryTracks");
  later.data.me.library.tracks.pagingInfo.offset = 100;
  later.data.me.library.tracks.totalCount = 102;
  assert.equal(normalize.liked(later, LIKED).next, 102);
});

test("unknownItemTypesOnly_throws", () => {
  const lib = fixture("libraryV3");
  lib.data.me.libraryV3.items.forEach((x) => { x.item.__typename = "NewWrapper"; });
  assert.throws(() => normalize.playlists(lib));

  const pl = fixture("fetchPlaylist");
  pl.data.playlistV2.content.items.forEach((x) => { x.itemV2.__typename = "NewWrapper"; });
  assert.throws(() => normalize.playlist(pl));

  const liked = fixture("fetchLibraryTracks");
  liked.data.me.library.tracks.items.forEach((x) => { x.track.data.__typename = "Song"; });
  assert.throws(() => normalize.liked(liked, LIKED));
});

test("knownSkipsOnly_isAnEmptyPageNotAnError", () => {
  const lib = fixture("libraryV3");
  lib.data.me.libraryV3.items = lib.data.me.libraryV3.items.filter((x) => x.item.__typename !== "PlaylistResponseWrapper");
  assert.deepEqual(normalize.playlists(lib).items, []);

  const pl = fixture("fetchPlaylist");
  pl.data.playlistV2.content.items = [pl.data.playlistV2.content.items[1]]; // only the episode
  assert.deepEqual(normalize.playlist(pl).items, []);
});

test("unknownItemTypes_areReported", () => {
  const pl = fixture("fetchPlaylist");
  pl.data.playlistV2.content.items[1].itemV2.__typename = "PodcastClipResponseWrapper";
  pl.data.playlistV2.content.items[1].itemV2.data.__typename = "Clip";
  const seen = [];
  const page = normalize.playlist(pl, (kind) => seen.push(kind));
  assert.equal(page.items.length, 2);
  assert.deepEqual(seen, ["PodcastClipResponseWrapper/Clip"]);
});

// ---- Search, artist and album (M2) ----

const ART = "https://i.scdn.co/image/";
const POPULAR = "spotify:list:popular-release-segments-main-roles:artist_";
const ALBUM_AL1 = { uri: "spotify:album:fixtureAl1", name: "Fixture Album", artists: ["Fixture Artist"], year: 2020, imageUrl: ART + "fixtureAl1" };
const searchSong = (n, durationMs, playable) => ({
  uri: "spotify:track:fixtureS" + n, uid: null, title: "Fixture Search Song " + n, artists: ["Fixture Artist"],
  album: "Fixture Album", imageUrl: ART + "fixtureAl1", durationMs: durationMs, playable: playable,
});

test("search_mapsFixture", () => {
  assert.deepEqual(normalize.search(fixture("searchDesktop"), "fixture"), {
    v: 1,
    query: "fixture",
    top: { kind: "artist", item: { uri: "spotify:artist:fixtureAr1", name: "Fixture Artist", imageUrl: ART + "fixtureAr1" } },
    tracks: [searchSong(1, 185000, true), searchSong(2, 200000, false)],
    artists: [
      { uri: "spotify:artist:fixtureAr1", name: "Fixture Artist", imageUrl: ART + "fixtureAr1" },
      { uri: "spotify:artist:fixtureAr2", name: "Fixture Artist Two", imageUrl: null },
    ],
    albums: [ALBUM_AL1],
    playlists: [{ uri: "spotify:playlist:fixtureP1", name: "Fixture Public Playlist", owner: "Fixture Owner", imageUrl: null }],
    tracksTotal: 2,
  });
});

test("search_songTotal_saysWhetherThereAreMoreSongs", () => {
  // 2026-12-13: "See all songs" showed even when the search had found no more songs than it showed
  assert.equal(normalize.search(fixture("searchDesktop-empty"), "none").tracksTotal, 0);
  const raw = fixture("searchDesktop");
  delete raw.data.searchV2.tracksV2.totalCount;
  assert.equal(normalize.search(raw, "fixture").tracksTotal, null);
});

test("search_noResults_givesEmptyLists", () => {
  assert.deepEqual(normalize.search(fixture("searchDesktop-empty"), "fixture"), {
    v: 1, query: "fixture", top: null, tracks: [], artists: [], albums: [], playlists: [], tracksTotal: 0,
  });
});

test("search_skipsKindsWeDontShow", () => {
  const seen = [];
  const out = JSON.stringify(normalize.search(fixture("searchDesktop"), "fixture", (k) => seen.push(k)));
  for (const gone of ["fixturePod", "fixtureEp", "fixtureBook", "fixtureuser2", "spotify:genre", "fixtureF1"]) {
    assert.equal(out.includes(gone), false, gone);
  }
  assert.deepEqual(seen, []);
});

test("search_unknownTopKind_isNullAndReported", () => {
  const raw = fixture("searchDesktop");
  raw.data.searchV2.topResultsV2.itemsV2[0].item.__typename = "FixtureThing";
  const seen = [];
  assert.equal(normalize.search(raw, "fixture", (k) => seen.push(k)).top, null);
  assert.deepEqual(seen, ["FixtureThing/Artist"]);
});

test("search_topSong_isATrack", () => {
  const raw = fixture("searchDesktop");
  raw.data.searchV2.topResultsV2.itemsV2.unshift(raw.data.searchV2.tracksV2.items[0]);
  assert.deepEqual(normalize.search(raw, "fixture").top, { kind: "track", item: searchSong(1, 185000, true) });
});

test("artist_mapsFixture", () => {
  const hit = (n, durationMs) => ({
    uri: "spotify:track:fixtureT" + n, uid: null, title: "Fixture Hit " + n, artists: ["Fixture Artist"],
    album: "", imageUrl: ART + "fixtureAl1", durationMs: durationMs, playable: true,
  });
  assert.deepEqual(normalize.artist(fixture("queryArtistOverview"), POPULAR), {
    v: 1,
    uri: "spotify:artist:fixtureAr1",
    name: "Fixture Artist",
    imageUrl: ART + "fixtureAr1",
    contextUri: "spotify:artist:fixtureAr1",
    tracksContextUri: POPULAR + "fixtureAr1",
    tracks: [hit(1, 190000), hit(2, 210000)],
    albums: [ALBUM_AL1, { uri: "spotify:album:fixtureAl2", name: "Fixture Single", artists: ["Fixture Artist"], year: 2021, imageUrl: null }],
  });
});

test("artist_withoutTopTracks_isEmptyListsNotAnError", () => {
  const a = normalize.artist(fixture("queryArtistOverview-bare"), POPULAR);
  assert.equal(a.name, "Fixture Bare Artist");
  assert.equal(a.imageUrl, null);
  assert.deepEqual(a.tracks, []);
  assert.deepEqual(a.albums, []);
});

test("album_mapsFixture", () => {
  const song = (n, durationMs, playable) => ({
    uri: "spotify:track:fixtureA" + n, uid: "fixtureAU" + n, title: "Fixture Album Song " + n, artists: ["Fixture Artist"],
    album: "Fixture Album", imageUrl: ART + "fixtureAl1", durationMs: durationMs, playable: playable,
  });
  assert.deepEqual(normalize.album(fixture("getAlbum"), 0), {
    v: 1, offset: 0, total: 3, next: 2,
    contextUri: "spotify:album:fixtureAl1",
    header: { name: "Fixture Album", owner: "Fixture Artist", imageUrl: ART + "fixtureAl1" },
    items: [song(1, 180000, true), song(2, 181000, false)],
  });
});

test("album_nextCountsEverySongSpotifySent", () => {
  const raw = fixture("getAlbum");
  raw.data.albumUnion.tracksV2.items.push({ uid: "fixtureAU9", fixtureThing: {} });
  const seen = [];
  const page = normalize.album(raw, 0, (k) => seen.push(k));
  assert.equal(page.next, 3);
  assert.equal(page.items.length, 2);
  assert.deepEqual(seen, ["?/?"]);
});

test("search_sectionOfOnlyUnknownKinds_isLeftOutNotFatal", () => {
  // e.g. an albums section holding only a pre-release (we ask for them: includePreReleases)
  const raw = fixture("searchDesktop");
  for (const a of raw.data.searchV2.albumsV2.items) {
    a.__typename = "PreReleaseResponseWrapper";
    a.data.__typename = "PreRelease";
  }
  const seen = [];
  const s = normalize.search(raw, "fixture", (k) => seen.push(k));
  assert.deepEqual(s.albums, []);
  assert.equal(s.tracks.length, 2);
  assert.deepEqual(seen, ["PreReleaseResponseWrapper/PreRelease"]);
});

test("search_everythingUnknown_throws", () => {
  const raw = fixture("searchDesktop");
  const s = raw.data.searchV2;
  for (const e of s.topResultsV2.itemsV2) e.item.__typename = "FixtureThing";
  for (const e of s.tracksV2.items) e.item.__typename = "FixtureThing";
  for (const list of [s.artists, s.albumsV2, s.playlists]) for (const e of list.items) e.__typename = "FixtureThing";
  assert.throws(() => normalize.search(raw, "fixture", () => {}));
});

// ---- Now Playing (M3 Task 3) ----

const ARTIST_PREFIX = "spotify:list:popular-release-segments-main-roles:artist_";

test("playerState_readsTheFixtures", () => {
  assert.deepEqual(normalize.playerState(fixture("cluster"), LIKED, ARTIST_PREFIX, 50), {
    v: 1,
    trackUri: "spotify:track:fixtureNow1",
    trackTitle: "Fixture Now Song",
    shuffle: true,
    repeat: "context",
    context: { uri: "spotify:playlist:fixtureP1", kind: "playlist", name: "Fixture Playlist" },
    next: ["spotify:track:fixtureQ1", "spotify:track:fixtureQ2"],
  });
});

test("playerState_skipsEpisodesAndReportsThem", () => {
  const reported = [];
  normalize.playerState(fixture("cluster"), LIKED, ARTIST_PREFIX, 50, (kind) => reported.push(kind));
  assert.deepEqual(reported, ["episode"]);
});

test("playerState_likedSongsContext_isNamed", () => {
  const raw = fixture("cluster");
  raw.player_state.context_uri = LIKED;
  delete raw.player_state.context_metadata.context_description;
  assert.deepEqual(normalize.playerState(raw, LIKED, ARTIST_PREFIX, 50).context, { uri: LIKED, kind: "liked", name: "Liked Songs" });
});

test("playerState_contextKinds", () => {
  const kinds = {
    "spotify:album:x": "album", "spotify:artist:x": "artist", [ARTIST_PREFIX + "x"]: "artist",
    "spotify:track:x": "track", "spotify:user:x:collection": "liked", "spotify:station:x": "other",
  };
  for (const [uri, kind] of Object.entries(kinds)) {
    const raw = fixture("cluster");
    raw.player_state.context_uri = uri;
    assert.equal(normalize.playerState(raw, LIKED, ARTIST_PREFIX, 50).context.kind, kind, uri);
  }
});

test("playerState_repeatOne_isTrack", () => {
  const raw = fixture("cluster");
  raw.player_state.options.repeating_track = true;
  assert.equal(normalize.playerState(raw, LIKED, ARTIST_PREFIX, 50).repeat, "track");
  raw.player_state.options.repeating_track = false;
  raw.player_state.options.repeating_context = false;
  assert.equal(normalize.playerState(raw, LIKED, ARTIST_PREFIX, 50).repeat, "off");
});

test("playerState_nextIsCapped", () => {
  assert.deepEqual(normalize.playerState(fixture("cluster"), LIKED, ARTIST_PREFIX, 1).next, ["spotify:track:fixtureQ1"]);
});

test("playerState_nothingPlaying_isEmpty", () => {
  assert.deepEqual(normalize.playerState(fixture("cluster-empty"), LIKED, ARTIST_PREFIX, 50), {
    v: 1, trackUri: null, trackTitle: null, shuffle: false, repeat: "off", context: null, next: [],
  });
});

test("playerState_withoutPlayerState_isRejected", () => {
  assert.throws(() => normalize.playerState({ timestamp: "1" }, LIKED, ARTIST_PREFIX, 50));
});

// ---- Song details (M3 Task 4) ----

test("tracksInfo_readsArtistsAndAlbum", () => {
  assert.deepEqual(normalize.tracksInfo(fixture("decorateContextTracks")), {
    v: 1,
    tracks: [
      {
        uri: "spotify:track:fixtureNow1", title: "Fixture Now Song",
        artists: [{ uri: "spotify:artist:fixtureAr1", name: "Fixture Artist" }, { uri: "spotify:artist:fixtureAr2", name: "Fixture Artist Two" }],
        album: { uri: "spotify:album:fixtureAl1", name: "Fixture Album" },
        imageUrl: "https://i.scdn.co/image/fixtureAl1", durationMs: 215000,
      },
      {
        uri: "spotify:track:fixtureQ2", title: "Fixture Next 2",
        artists: [{ uri: "spotify:artist:fixtureAr1", name: "Fixture Artist" }],
        album: { uri: "spotify:album:fixtureAl2", name: "Fixture Album Two" },
        imageUrl: null, durationMs: 201000,
      },
    ],
  });
});

test("tracksInfo_reportsWhatItSkips", () => {
  const reported = [];
  normalize.tracksInfo(fixture("decorateContextTracks"), (k) => reported.push(k));
  assert.deepEqual(reported, ["NotFound"]);
});

test("saved_readsSaved", () => {
  assert.deepEqual(normalize.saved(fixture("areEntitiesInLibrary")), { v: 1, liked: true });
  const raw = fixture("areEntitiesInLibrary");
  raw.data.lookup[0].data.saved = false;
  assert.deepEqual(normalize.saved(raw), { v: 1, liked: false });
  assert.throws(() => normalize.saved({ data: { lookup: [] } }));
});

test("canvas_readsTheVideo", () => {
  assert.deepEqual(normalize.canvas(fixture("canvas")), { v: 1, videoUrl: "https://canvaz.scdn.co/upload/artist/fixtureAr1/video/fixture.cnvs.mp4" });
});

test("canvas_none_isNull", () => {
  assert.deepEqual(normalize.canvas(fixture("canvas-none")), { v: 1, videoUrl: null });
});

test("canvas_notHttps_isNull", () => {
  const raw = fixture("canvas");
  raw.data.trackUnion.canvas.url = "http://canvaz.scdn.co/x.mp4";
  assert.deepEqual(normalize.canvas(raw), { v: 1, videoUrl: null });
});

test("lyrics_synced_readsTimes", () => {
  assert.deepEqual(normalize.lyrics(fixture("lyrics-synced")), {
    v: 1, synced: true,
    lines: [{ ms: 1000, text: "Fixture line one" }, { ms: 4500, text: "Fixture line two" }, { ms: 9000, text: "" }],
  });
});

test("lyrics_unsynced_hasNoTimes", () => {
  assert.deepEqual(normalize.lyrics(fixture("lyrics-unsynced")), {
    v: 1, synced: false, lines: [{ ms: null, text: "Fixture plain one" }, { ms: null, text: "Fixture plain two" }],
  });
});

test("lyrics_capped_isEmptyAndSaysSo", () => {
  const raw = fixture("lyrics-synced");
  raw.lyrics.capStatus = "CAPPED";
  const said = [];
  assert.deepEqual(normalize.lyrics(raw, (s) => said.push(s)), { v: 1, synced: false, lines: [] });
  assert.deepEqual(said, ["CAPPED"]);
});

test("lyrics_badTime_isRejected", () => {
  const raw = fixture("lyrics-synced");
  raw.lyrics.lines[1].startTimeMs = "soon";
  assert.throws(() => normalize.lyrics(raw));
});

// ---- M3b: playlists ----

test("editable_readsPlaylistsTicksAndFolders", () => {
  assert.deepEqual(normalize.editable(fixture("editablePlaylists")), {
    v: 1, offset: 0, total: 4, next: 4,
    items: [
      { kind: "playlist", uri: "spotify:playlist:fixtureEd1", name: "Fixture Gym", imageUrl: "https://i.scdn.co/image/fixtureEd1", holds: true },
      { kind: "playlist", uri: "spotify:playlist:fixtureEd2", name: "Fixture Chill", imageUrl: null, holds: false },
      { kind: "folder", uri: "spotify:user:fixtureowner:folder:fixtureF1", name: "Fixture Folder" },
    ],
  });
});

test("editable_refusedAnswer_throws", () => {
  assert.throws(() => normalize.editable(fixture("editablePlaylists-refused")));
});

test("canEdit_readsTheCapability", () => {
  assert.deepEqual(normalize.canEdit(fixture("playlistPermissions")), { v: 1, canEdit: true });
  assert.deepEqual(normalize.canEdit(fixture("playlistPermissions-other")), { v: 1, canEdit: false });
});

test("suggestions_readsTracks", () => {
  assert.deepEqual(normalize.suggestions(fixture("extendp")), {
    v: 1,
    tracks: [
      { uri: "spotify:track:fixtureS1", uid: null, title: "Fixture Suggestion 1", artists: ["Fixture Artist"], album: "Fixture Album",
        imageUrl: "https://i.scdn.co/image/fixtureS1", durationMs: 180000, playable: true },
      { uri: "spotify:track:fixtureS2", uid: null, title: "Fixture Suggestion 2", artists: ["Fixture Artist", "Fixture Artist Two"],
        album: "Fixture Album", imageUrl: null, durationMs: 181000, playable: true },
    ],
  });
  assert.deepEqual(normalize.suggestions(fixture("extendp-empty")), { v: 1, tracks: [] });
});

// ---- M4: Spotify's Home tiles and the profile picture ----

test("homeTiles_readsTheTiles", () => {
  assert.deepEqual(normalize.homeTiles(fixture("home-tiles")), {
    v: 1,
    tiles: [
      { kind: "playlist", uri: "spotify:playlist:pl1", name: "Gym", imageUrl: "https://i.scdn.co/image/pl1" },
      { kind: "liked", uri: "spotify:user:someone:collection", name: "Liked Songs", imageUrl: null },
      { kind: "album", uri: "spotify:album:al1", name: "An Album", imageUrl: "https://i.scdn.co/image/al1" },
      { kind: "artist", uri: "spotify:artist:ar1", name: "An Artist", imageUrl: "https://i.scdn.co/image/ar1" },
      { kind: "playlist", uri: "spotify:playlist:pl2", name: "Chill", imageUrl: null },
      { kind: "playlist", uri: "spotify:playlist:pl3", name: "Run", imageUrl: null },
    ],
  });
});

test("homeTiles_skipsKindsTheAppCantOpen", () => {
  const uris = normalize.homeTiles(fixture("home-tiles")).tiles.map((t) => t.uri);
  assert.ok(!uris.includes("spotify:show:sh1"));
  assert.ok(!uris.includes("spotify:episode:ep1"));
  assert.equal(uris[2], "spotify:album:al1"); // the album follows Liked Songs: the podcast's place is filled
});

test("homeTiles_keepsAtMostSix", () => {
  const raw = fixture("home-tiles");
  const items = raw.data.home.sectionContainer.sections.items[0].sectionItems.items;
  for (let i = 4; i <= 6; i++) {
    items.push({ uri: "spotify:playlist:pl" + i, data: null, content: { __typename: "PlaylistResponseWrapper",
      data: { __typename: "Playlist", uri: "spotify:playlist:pl" + i, name: "P" + i, images: { items: [] } } } });
  }
  const tiles = normalize.homeTiles(raw).tiles;
  assert.equal(tiles.length, 6);
  assert.equal(tiles[5].uri, "spotify:playlist:pl3");
});

test("homeTiles_withoutTheTilesSection_isEmpty", () => {
  const raw = fixture("home-tiles");
  raw.data.home.sectionContainer.sections.items.shift();
  assert.deepEqual(normalize.homeTiles(raw), { v: 1, tiles: [] });
});

test("homeTiles_refusedAnswer_throws", () => {
  assert.throws(() => normalize.homeTiles({ errors: [{ message: "nope" }] }));
  assert.throws(() => normalize.homeTiles({ data: {} }));
});

test("me_readsThePicture", () => {
  const raw = fixture("profileAttributes");
  assert.equal(normalize.me(raw).imageUrl, null);
  raw.data.me.profile.avatar = { sources: [{ url: "https://i.scdn.co/image/av", width: 300, height: 300 }] };
  assert.equal(normalize.me(raw).imageUrl, "https://i.scdn.co/image/av");
});

// ---- M6: all songs for a search ----

test("searchTracks_readsTheSongs", () => {
  const page = normalize.searchTracks(fixture("search-tracks"), 0);
  assert.equal(page.v, 1);
  assert.equal(page.offset, 0);
  assert.equal(page.total, 250);
  assert.equal(page.next, 3);
  assert.equal(page.contextUri, "");
  assert.equal(page.header, null);
  assert.deepEqual(page.items.map((t) => t.uri), ["spotify:track:fixtureT1", "spotify:track:fixtureT2", "spotify:track:fixtureT3"]);
  assert.equal(page.items[0].title, "Fixture Found Song 1");
  assert.equal(page.items[2].playable, false);
});

test("searchTracks_lastPage_endsTheList", () => {
  const raw = fixture("search-tracks");
  raw.data.searchV2.tracksV2.totalCount = 103;
  raw.data.searchV2.tracksV2.pagingInfo = { nextOffset: null };
  const page = normalize.searchTracks(raw, 100);
  assert.equal(page.offset, 100);
  assert.equal(page.next, 103);
  assert.ok(page.next >= page.total);
});

test("searchTracks_none_isEmpty", () => {
  const raw = fixture("search-tracks");
  raw.data.searchV2.tracksV2 = { totalCount: 0, pagingInfo: { nextOffset: null }, items: [] };
  const page = normalize.searchTracks(raw, 0);
  assert.deepEqual(page.items, []);
  assert.equal(page.total, 0);
  assert.equal(page.next, 0);
});

test("searchTracks_refusedAnswer_throws", () => {
  assert.equal(typeof normalize.searchTracks, "function");
  assert.throws(() => normalize.searchTracks({ errors: [{ message: "nope" }] }, 0));
  assert.throws(() => normalize.searchTracks({ data: { searchV2: {} } }, 0));
});

test("homeTiles_unknownKind_isReported", () => {
  const raw = fixture("home-tiles");
  const items = raw.data.home.sectionContainer.sections.items[0].sectionItems.items;
  items.unshift({ uri: "spotify:fancy:fx1", data: null, content: { __typename: "FancyNewResponseWrapper",
    data: { __typename: "FancyNew", uri: "spotify:fancy:fx1", name: "Secret name" } } });
  const reported = [];
  normalize.homeTiles(raw, (kind) => reported.push(kind));
  assert.equal(reported.length, 1, reported.join(","));
  assert.ok(reported[0].includes("FancyNew"));
  assert.ok(!reported[0].includes("fx1") && !reported[0].includes("Secret"));
});

test("homeTiles_kindsTheAppCantOpen_areNotReported", () => {
  const reported = [];
  normalize.homeTiles(fixture("home-tiles"), (kind) => reported.push(kind));
  assert.deepEqual(reported, []);
});
