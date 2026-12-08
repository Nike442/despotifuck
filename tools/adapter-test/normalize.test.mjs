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
