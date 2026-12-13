/*
 * Spotify's GraphQL answers → the app's own small format ("v":1). The only place that knows their JSON shapes.
 * Every function throws on an unexpected shape; calls.js reports that as "bad-response".
 */
(function (root) {
  "use strict";

  function need(value, what) {
    if (value === undefined || value === null) throw new Error("missing " + what);
    return value;
  }

  function me(raw) {
    const profile = need(need(need(raw, "answer").data, "data").me, "me").profile;
    need(profile, "profile");
    return {
      v: 1, userId: need(profile.username, "username"), name: profile.name || "",
      imageUrl: https(pickImage(profile.avatar && profile.avatar.sources)),
    };
  }

  /** The image closest to 300 px wide (good for rows and grids); sources without a width count as fine. */
  function pickImage(sources) {
    if (!Array.isArray(sources) || sources.length === 0) return null;
    let best = null;
    let bestGap = Infinity;
    sources.forEach(function (s) {
      if (!s || !s.url) return;
      const gap = typeof s.width === "number" ? Math.abs(s.width - 300) : 0;
      if (gap < bestGap) {
        best = s.url;
        bestGap = gap;
      }
    });
    return best;
  }

  function firstImage(images) {
    const items = images && images.items;
    return Array.isArray(items) && items.length > 0 ? pickImage(items[0].sources) : null;
  }

  function ownerName(owner) {
    return (owner && owner.data && owner.data.name) || "";
  }

  /** [next]: where the following page starts = offset + every item Spotify sent, kept or not. */
  function page(offset, total, sent, extra) {
    need(offset, "offset");
    return Object.assign({ v: 1, offset: offset, total: need(total, "total"), next: offset + sent }, extra);
  }

  /** Item kinds Spotify sends that we leave out on purpose. */
  const SKIPPED_WRAPPERS = [
    "LibraryPseudoPlaylistResponseWrapper", // Liked Songs, Your Episodes: they have their own screens
    "LibraryFolderResponseWrapper",
    "EpisodeOrChapterResponseWrapper", // podcasts aren't part of M1
    "EpisodeResponseWrapper",
    "ChapterResponseWrapper",
  ];
  const SKIPPED_DATA = ["NotFound", "RestrictedContent", "GenericError"]; // removed or unavailable items

  function kindOf(wrapper, data) {
    return (wrapper || "?") + "/" + ((data && data.__typename) || "?");
  }

  /**
   * Counts items of kinds nobody here knows, and reports them by kind. A page made only of unknown kinds means
   * Spotify renamed something: that is an error ("Spotify changed something"), not an empty list.
   */
  function sorter(report, alsoSkipped) {
    let unknown = 0;
    return {
      skip: function (wrapper, data) {
        if (SKIPPED_WRAPPERS.indexOf(wrapper) !== -1) return;
        if (alsoSkipped && alsoSkipped.indexOf(wrapper) !== -1) return;
        if (data && SKIPPED_DATA.indexOf(data.__typename) !== -1) return;
        unknown++;
        if (report) report(kindOf(wrapper, data));
      },
      check: function (sent, kept) {
        if (sent > 0 && kept === 0 && unknown > 0) throw new Error("only unknown item kinds");
      },
    };
  }

  function playlists(raw, report) {
    const lib = need(need(need(need(raw, "answer").data, "data").me, "me").libraryV3, "libraryV3");
    const entries = need(lib.items, "items");
    const kinds = sorter(report);
    const items = [];
    entries.forEach(function (entry) {
      const it = (entry && entry.item) || {};
      const d = it.data;
      if (it.__typename === "PlaylistResponseWrapper" && d && d.__typename === "Playlist") {
        items.push({ uri: need(d.uri, "uri"), name: d.name || "", owner: ownerName(d.ownerV2), imageUrl: firstImage(d.images) });
      } else {
        kinds.skip(it.__typename, d);
      }
    });
    kinds.check(entries.length, items.length);
    return page(need(lib.pagingInfo, "pagingInfo").offset, lib.totalCount, entries.length, { items: items });
  }

  function track(d, uri, uid) {
    const album = d.albumOfTrack || {};
    const duration = d.trackDuration || d.duration || {};
    return {
      uri: need(uri, "uri"),
      uid: uid || null,
      title: d.name || "",
      artists: ((d.artists && d.artists.items) || []).map(function (a) { return (a.profile && a.profile.name) || ""; }),
      album: album.name || "",
      imageUrl: pickImage(album.coverArt && album.coverArt.sources),
      durationMs: duration.totalMilliseconds || 0,
      playable: !(d.playability && d.playability.playable === false),
    };
  }

  function localTrack(d, uid) {
    return {
      uri: need(d.uri, "uri"),
      uid: uid || null,
      title: d.name || "",
      artists: d.artistName ? [d.artistName] : [],
      album: d.albumName || "",
      imageUrl: null,
      durationMs: (d.localTrackDuration && d.localTrackDuration.totalMilliseconds) || 0,
      playable: false,
    };
  }

  /** Songs and local files of a playlist; episodes and removed songs are left out. */
  function playlist(raw, report) {
    const pl = need(need(need(raw, "answer").data, "data").playlistV2, "playlistV2");
    if (pl.__typename !== "Playlist") throw new Error("not a playlist: " + pl.__typename);
    const content = need(pl.content, "content");
    const entries = need(content.items, "items");
    const kinds = sorter(report);
    const items = [];
    entries.forEach(function (entry) {
      const w = (entry && entry.itemV2) || {};
      const d = w.data;
      if (w.__typename === "TrackResponseWrapper" && d && d.__typename === "Track") items.push(track(d, d.uri, entry.uid));
      else if (w.__typename === "LocalTrackResponseWrapper" && d && d.__typename === "LocalTrack") items.push(localTrack(d, entry.uid));
      else kinds.skip(w.__typename, d);
    });
    kinds.check(entries.length, items.length);
    return page(need(content.pagingInfo, "pagingInfo").offset, content.totalCount, entries.length, {
      contextUri: need(pl.uri, "uri"),
      header: { name: pl.name || "", owner: ownerName(pl.ownerV2), imageUrl: firstImage(pl.images) },
      items: items,
    });
  }

  /** Liked Songs; [contextUri] is what the player plays them as (config.likedSongsUri). */
  function liked(raw, contextUri, report) {
    const tracks = need(need(need(need(need(raw, "answer").data, "data").me, "me").library, "library").tracks, "tracks");
    const entries = need(tracks.items, "items");
    const kinds = sorter(report);
    const items = [];
    entries.forEach(function (entry) {
      const t = (entry && entry.track) || {};
      if (t.data && t.data.__typename === "Track") items.push(track(t.data, t._uri || t.data.uri, null));
      else kinds.skip(entry && entry.__typename, t.data);
    });
    kinds.check(entries.length, items.length);
    return page(need(tracks.pagingInfo, "pagingInfo").offset, tracks.totalCount, entries.length, {
      contextUri: need(contextUri, "contextUri"),
      header: null,
      items: items,
    });
  }

  // ---- Search, artist and album (M2, recorded 2026-12-09) ----

  /** Top-result kinds we leave out on purpose (we show songs, artists, albums and playlists only). */
  const TOP_SKIPPED = [
    "SearchSectionEntity", "PodcastResponseWrapper", "AudiobookResponseWrapper", "UserResponseWrapper",
    "GenreResponseWrapper", "AuthorResponseWrapper",
  ];

  function artistNames(artists) {
    return ((artists && artists.items) || []).map(function (a) { return (a.profile && a.profile.name) || ""; });
  }

  function artistSummary(d) {
    const avatar = d.visuals && d.visuals.avatarImage;
    return { uri: need(d.uri, "uri"), name: (d.profile && d.profile.name) || "", imageUrl: pickImage(avatar && avatar.sources) };
  }

  /** [artists]: used when the album itself names none (an artist's own releases). */
  function albumSummary(d, artists) {
    return {
      uri: need(d.uri, "uri"),
      name: d.name || "",
      artists: d.artists ? artistNames(d.artists) : artists || [],
      year: d.date && typeof d.date.year === "number" ? d.date.year : null,
      imageUrl: pickImage(d.coverArt && d.coverArt.sources),
    };
  }

  function playlistSummary(d) {
    return { uri: need(d.uri, "uri"), name: d.name || "", owner: ownerName(d.ownerV2), imageUrl: firstImage(d.images) };
  }

  /**
   * One search section: the items of [wrapper]/[type], others left out and reported to the search's shared [kinds].
   * [count] adds up what all sections were sent and kept: one section of only unknown kinds (a pre-release album)
   * is just left out; only a search where nothing at all was known fails.
   */
  function section(sec, unwrap, wrapper, type, map, kinds, count) {
    const entries = need(need(sec, "section").items, "items");
    const out = [];
    entries.forEach(function (entry) {
      const w = unwrap(entry) || {};
      if (w.__typename === wrapper && w.data && w.data.__typename === type) out.push(map(w.data));
      else kinds.skip(w.__typename, w.data);
    });
    count.sent += entries.length;
    count.kept += out.length;
    return out;
  }

  const TOP_KINDS = {
    TrackResponseWrapper: { type: "Track", kind: "track", map: function (d) { return track(d, d.uri, null); } },
    ArtistResponseWrapper: { type: "Artist", kind: "artist", map: artistSummary },
    AlbumResponseWrapper: { type: "Album", kind: "album", map: function (d) { return albumSummary(d); } },
    PlaylistResponseWrapper: { type: "Playlist", kind: "playlist", map: playlistSummary },
  };

  /** searchDesktop → top result and four sections. The answer doesn't repeat the query, so [query] is ours. */
  function search(raw, query, report) {
    const s = need(need(need(raw, "answer").data, "data").searchV2, "searchV2");
    const topKinds = sorter(report, TOP_SKIPPED);
    let top = null;
    const hits = (s.topResultsV2 && s.topResultsV2.itemsV2) || [];
    for (let i = 0; i < hits.length && top === null; i++) {
      const w = (hits[i] && hits[i].item) || {};
      const k = TOP_KINDS[w.__typename];
      if (k && w.data && w.data.__typename === k.type) top = { kind: k.kind, item: k.map(w.data) };
      else topKinds.skip(w.__typename, w.data);
    }
    const self = function (e) { return e; };
    const kinds = sorter(report);
    const count = { sent: 0, kept: 0 };
    const out = {
      v: 1,
      query: query,
      top: top,
      tracks: section(s.tracksV2, function (e) { return e && e.item; }, "TrackResponseWrapper", "Track", TOP_KINDS.TrackResponseWrapper.map, kinds, count),
      artists: section(s.artists, self, "ArtistResponseWrapper", "Artist", artistSummary, kinds, count),
      albums: section(s.albumsV2, self, "AlbumResponseWrapper", "Album", TOP_KINDS.AlbumResponseWrapper.map, kinds, count),
      playlists: section(s.playlists, self, "PlaylistResponseWrapper", "Playlist", playlistSummary, kinds, count),
      // how many songs Spotify found: "See all songs" shows only when there are more than these
      tracksTotal: s.tracksV2 && typeof s.tracksV2.totalCount === "number" ? s.tracksV2.totalCount : null,
    };
    kinds.check(count.sent, count.kept + (top ? 1 : 0));
    return out;
  }

  /**
   * queryArtistOverview → picture, popular songs and popular releases. Popular songs play in the page's list context
   * ([tracksContextPrefix] + artist id); their uids change on every answer, so they are left out (taps send uri + index).
   */
  function artist(raw, tracksContextPrefix, report) {
    const a = need(need(need(raw, "answer").data, "data").artistUnion, "artistUnion");
    if (a.__typename !== "Artist") throw new Error("not an artist: " + a.__typename);
    const uri = need(a.uri, "uri");
    const name = (a.profile && a.profile.name) || "";
    const disc = a.discography || {};
    const popular = (disc.topTracks && disc.topTracks.items) || [];
    const kinds = sorter(report);
    const tracks = [];
    popular.forEach(function (e) {
      const t = e && e.track;
      if (t && t.uri) tracks.push(track(t, t.uri, null));
      else kinds.skip(e && e.__typename, t);
    });
    kinds.check(popular.length, tracks.length);
    const releases = (disc.popularReleasesAlbums && disc.popularReleasesAlbums.items) || [];
    const avatar = a.visuals && a.visuals.avatarImage;
    return {
      v: 1,
      uri: uri,
      name: name,
      imageUrl: pickImage(avatar && avatar.sources),
      contextUri: uri,
      tracksContextUri: need(tracksContextPrefix, "tracksContextPrefix") + uri.split(":").pop(),
      tracks: tracks,
      albums: releases.filter(function (d) { return d && d.uri; }).map(function (d) { return albumSummary(d, [name]); }),
    };
  }

  /** getAlbum → one page of songs. Songs carry no cover or album name, and there is no pagingInfo: [offset] is ours. */
  function album(raw, offset, report) {
    const al = need(need(need(raw, "answer").data, "data").albumUnion, "albumUnion");
    if (al.__typename !== "Album") throw new Error("not an album: " + al.__typename);
    const list = need(al.tracksV2, "tracksV2");
    const entries = need(list.items, "items");
    const cover = pickImage(al.coverArt && al.coverArt.sources);
    const albumName = al.name || "";
    const kinds = sorter(report);
    const items = [];
    entries.forEach(function (e) {
      const t = e && e.track;
      if (t && t.uri) items.push(Object.assign(track(t, t.uri, e.uid), { album: albumName, imageUrl: cover }));
      else kinds.skip(e && e.__typename, t);
    });
    kinds.check(entries.length, items.length);
    return page(offset, list.totalCount, entries.length, {
      contextUri: need(al.uri, "uri"),
      header: { name: albumName, owner: artistNames(al.artists).join(", "), imageUrl: cover },
      items: items,
    });
  }

  /** What a context uri is, for the queue's "playing from" chip. */
  function contextKind(uri, likedSongsUri, artistTracksPrefix) {
    if (uri === likedSongsUri || /^spotify:user:[^:]+:collection$/.test(uri) || uri === "spotify:collection:tracks") return "liked";
    if (uri.indexOf(artistTracksPrefix) === 0) return "artist";
    const kind = uri.split(":")[1];
    return ["playlist", "album", "artist", "track"].indexOf(kind) !== -1 ? kind : "other";
  }

  /**
   * connect-state's cluster → {trackUri, shuffle, repeat, context, next}. [next]: the songs coming up before the end
   * of the context (a spotify:delimiter item), at most [maxNext]; anything that isn't a song is left out and reported.
   */
  function playerState(raw, likedSongsUri, artistTracksPrefix, maxNext, report) {
    const p = need(need(raw, "answer").player_state, "player_state");
    const options = p.options || {};
    const track = p.track && typeof p.track.uri === "string" && p.track.uri.indexOf("spotify:track:") === 0 ? p.track.uri : null;
    const contextUri = typeof p.context_uri === "string" && p.context_uri ? p.context_uri : null;
    let context = null;
    if (contextUri) {
      const kind = contextKind(contextUri, likedSongsUri, artistTracksPrefix);
      const description = p.context_metadata && p.context_metadata.context_description;
      context = { uri: contextUri, kind: kind, name: kind === "liked" ? "Liked Songs" : description || null };
    }
    const next = [];
    const upcoming = Array.isArray(p.next_tracks) ? p.next_tracks : [];
    for (let i = 0; i < upcoming.length && next.length < maxNext; i++) {
      const uri = upcoming[i] && upcoming[i].uri;
      if (typeof uri !== "string" || uri === "spotify:delimiter") break;
      if (uri.indexOf("spotify:track:") === 0) next.push(uri);
      else if (report) report(uri.split(":")[1] || "?");
    }
    const meta = (track && p.track.metadata) || {};
    return {
      v: 1,
      trackUri: track,
      // the song's own title, so the app can check the answer is about the song it hears
      trackTitle: track && typeof meta.title === "string" ? meta.title : null,
      shuffle: options.shuffling_context === true,
      repeat: options.repeating_track === true ? "track" : options.repeating_context === true ? "context" : "off",
      context: context,
      next: next,
    };
  }

  /** decorateContextTracks → the songs' names, artists, album and cover; anything that isn't a song is reported. */
  function tracksInfo(raw, report) {
    const list = need(need(need(raw, "answer").data, "data").tracks, "tracks");
    const tracks = [];
    list.forEach(function (d) {
      if (!d || d.__typename !== "Track" || typeof d.uri !== "string") {
        if (report) report((d && d.__typename) || "?");
        return;
      }
      const album = d.albumOfTrack || {};
      tracks.push({
        uri: d.uri,
        title: d.name || "",
        artists: ((d.artists && d.artists.items) || [])
          .filter(function (a) { return a && typeof a.uri === "string"; })
          .map(function (a) { return { uri: a.uri, name: (a.profile && a.profile.name) || "" }; }),
        album: { uri: album.uri || "", name: album.name || "" },
        imageUrl: pickImage(album.coverArt && album.coverArt.sources),
        durationMs: (d.duration && d.duration.totalMilliseconds) || 0,
      });
    });
    return { v: 1, tracks: tracks };
  }

  /** areEntitiesInLibrary for one song → is it in Liked Songs. */
  function saved(raw) {
    const lookup = need(need(need(raw, "answer").data, "data").lookup, "lookup");
    const first = need(lookup[0], "lookup[0]");
    const value = need(first.data, "lookup data").saved;
    if (typeof value !== "boolean") throw new Error("saved is not a boolean");
    return { v: 1, liked: value };
  }

  /** canvas → the moving video's URL (https only), or null when the song has none. */
  function canvas(raw) {
    const t = need(need(need(raw, "answer").data, "data").trackUnion, "trackUnion");
    const url = t.canvas && t.canvas.url;
    return { v: 1, videoUrl: typeof url === "string" && url.indexOf("https://") === 0 ? url : null };
  }

  /**
   * color-lyrics → {synced, lines[{ms, text}]}; empty words are gaps. An answer Spotify marks as capped (a free
   * account's limit) counts as none, and [onCapped] hears its capStatus.
   */
  function lyrics(raw, onCapped) {
    const l = need(need(raw, "answer").lyrics, "lyrics");
    if (typeof l.capStatus === "string" && l.capStatus !== "UNCAPPED") {
      if (onCapped) onCapped(l.capStatus);
      return { v: 1, synced: false, lines: [] };
    }
    const synced = l.syncType === "LINE_SYNCED";
    const lines = need(l.lines, "lines").map(function (line) {
      let ms = null;
      if (synced) {
        if (!/^[0-9]+$/.test(String(line.startTimeMs))) throw new Error("bad line time");
        ms = parseInt(line.startTimeMs, 10);
      }
      return { ms: ms, text: typeof line.words === "string" ? line.words : "" };
    });
    return { v: 1, synced: synced && lines.length > 0, lines: lines };
  }

  /** M3b. editablePlaylists → {offset,total,next, items:[{kind:"playlist",uri,name,imageUrl,holds} | {kind:"folder",uri,name}]}. */
  function editable(raw, report) {
    const list = need(need(need(need(raw, "answer").data, "data").me, "me").editablePlaylists, "editablePlaylists");
    if (list.__typename === "GenericError") throw new Error("editablePlaylists refused");
    const entries = need(list.items, "items");
    const kinds = sorter(report);
    const items = [];
    let folders = 0;
    entries.forEach(function (entry) {
      const it = (entry && entry.item) || {};
      const d = it.data;
      if (it.__typename === "PlaylistResponseWrapper" && d && d.__typename === "Playlist") {
        if (typeof entry.curates !== "boolean") throw new Error("curates is not a boolean");
        items.push({ kind: "playlist", uri: need(d.uri, "uri"), name: d.name || "", imageUrl: firstImage(d.images), holds: entry.curates });
      } else if (it.__typename === "LibraryFolderResponseWrapper" && d && d.__typename === "Folder") {
        folders++;
        items.push({ kind: "folder", uri: need(d.uri, "uri"), name: d.name || "" });
      } else {
        kinds.skip(it.__typename, d);
      }
    });
    kinds.check(entries.length, items.length + folders);
    return page(need(list.pagingInfo, "pagingInfo").offset, list.totalCount, entries.length, { items: items });
  }

  function https(url) {
    return typeof url === "string" && url.indexOf("https://") === 0 ? url : null;
  }

  /** M4: at most this many of Spotify's Home tiles are shown. */
  const HOME_TILES = 6;
  const LIKED_SONGS = /^spotify:user:[^:]+:collection$/;

  /** One of Spotify's Home tiles, or null for a kind the app can't open (podcast, episode, DJ, …). */
  function homeTile(item) {
    const uri = (item && item.uri) || "";
    if (LIKED_SONGS.test(uri)) return { kind: "liked", uri: uri, name: "Liked Songs", imageUrl: null };
    const c = (item && item.content) || {};
    const d = c.data || {};
    if (typeof d.uri !== "string") return null;
    switch (c.__typename) {
      case "PlaylistResponseWrapper":
        return { kind: "playlist", uri: d.uri, name: d.name || "", imageUrl: https(firstImage(d.images)) };
      case "AlbumResponseWrapper":
        return { kind: "album", uri: d.uri, name: d.name || "", imageUrl: https(pickImage(d.coverArt && d.coverArt.sources)) };
      case "ArtistResponseWrapper": {
        const avatar = d.visuals && d.visuals.avatarImage;
        return { kind: "artist", uri: d.uri, name: (d.profile && d.profile.name) || "", imageUrl: https(pickImage(avatar && avatar.sources)) };
      }
      default:
        return null;
    }
  }

  /** Home tile kinds we leave out on purpose (the app can't open them); others it doesn't know are reported. */
  const HOME_SKIPPED = ["PodcastOrAudiobookResponseWrapper", "PodcastResponseWrapper", "AudiobookResponseWrapper"];

  /**
   * M6. searchTracks → one page of every song for a search (the same page format as a playlist's). A search has no
   * list to play, so [contextUri] is "" and each song plays on its own.
   */
  function searchTracks(raw, offset, report) {
    const t = need(need(need(need(raw, "answer").data, "data").searchV2, "searchV2").tracksV2, "tracksV2");
    const entries = need(t.items, "items");
    const kinds = sorter(report);
    const items = [];
    entries.forEach(function (entry) {
      const w = (entry && entry.item) || {};
      if (w.__typename === "TrackResponseWrapper" && w.data && w.data.__typename === "Track") items.push(track(w.data, w.data.uri, null));
      else kinds.skip(w.__typename, w.data);
    });
    kinds.check(entries.length, items.length);
    return page(offset, t.totalCount, entries.length, { contextUri: "", header: null, items: items });
  }

  /** M4. home → {tiles}: the top of Spotify's Home, in its order, only kinds the app can open, at most six. */
  function homeTiles(raw, report) {
    const home = need(need(need(raw, "answer").data, "data").home, "home");
    const sections = need(need(need(home.sectionContainer, "sectionContainer").sections, "sections").items, "items");
    const shorts = sections.find(function (s) { return s && s.data && s.data.__typename === "HomeShortsSectionData"; });
    const tiles = [];
    const kinds = sorter(report, HOME_SKIPPED);
    if (shorts) {
      need(need(shorts.sectionItems, "sectionItems").items, "items").forEach(function (item) {
        if (tiles.length >= HOME_TILES) return;
        const t = homeTile(item);
        if (t) tiles.push(t);
        else if (item && item.content) kinds.skip(item.content.__typename, item.content.data);
      });
    }
    return { v: 1, tiles: tiles };
  }

  /** M3b. playlistPermissions → {canEdit}: whether Niko may add and remove songs. */
  function canEdit(raw) {
    const p = need(need(need(raw, "answer").data, "data").playlistV2, "playlistV2");
    const can = need(p.currentUserCapabilities, "currentUserCapabilities").canEditItems;
    if (typeof can !== "boolean") throw new Error("canEditItems is not a boolean");
    return { v: 1, canEdit: can };
  }

  /** M3b. extendp → {tracks}: Spotify's suggestions for a playlist, as songs like a playlist's (no uid). */
  function suggestions(raw) {
    const list = need(need(raw, "answer").recommendedTracks, "recommendedTracks");
    return {
      v: 1,
      tracks: list.map(function (t) {
        const album = t.album || {};
        return {
          uri: "spotify:track:" + need(t.id, "id"),
          uid: null,
          title: t.name || "",
          artists: (t.artists || []).map(function (a) { return (a && a.name) || ""; }),
          album: album.name || "",
          imageUrl: typeof album.imageUrl === "string" && album.imageUrl.indexOf("https://") === 0 ? album.imageUrl : null,
          durationMs: typeof t.duration === "number" ? t.duration : 0,
          playable: true,
        };
      }),
    };
  }

  const api = {
    me: me, playlists: playlists, playlist: playlist, liked: liked, search: search, artist: artist, album: album,
    playerState: playerState, tracksInfo: tracksInfo, saved: saved, canvas: canvas, lyrics: lyrics,
    editable: editable, canEdit: canEdit, suggestions: suggestions, homeTiles: homeTiles, searchTracks: searchTracks,
  };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfNormalize = api;
  }
})(this);
