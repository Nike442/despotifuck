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
    return { v: 1, userId: need(profile.username, "username"), name: profile.name || "" };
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
  function sorter(report) {
    let unknown = 0;
    return {
      skip: function (wrapper, data) {
        if (SKIPPED_WRAPPERS.indexOf(wrapper) !== -1) return;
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

  const api = { me: me, playlists: playlists, playlist: playlist, liked: liked };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfNormalize = api;
  }
})(this);
