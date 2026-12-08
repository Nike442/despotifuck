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

  function page(offset, total, extra) {
    return Object.assign({ v: 1, offset: need(offset, "offset"), total: need(total, "total") }, extra);
  }

  function playlists(raw) {
    const lib = need(need(need(need(raw, "answer").data, "data").me, "me").libraryV3, "libraryV3");
    const items = need(lib.items, "items")
      .map(function (entry) { return entry && entry.item; })
      .filter(function (it) {
        return it && it.__typename === "PlaylistResponseWrapper" && it.data && it.data.__typename === "Playlist";
      })
      .map(function (it) {
        const d = it.data;
        return { uri: need(d.uri, "uri"), name: d.name || "", owner: ownerName(d.ownerV2), imageUrl: firstImage(d.images) };
      });
    return page(need(lib.pagingInfo, "pagingInfo").offset, lib.totalCount, { items: items });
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
  function playlist(raw) {
    const pl = need(need(need(raw, "answer").data, "data").playlistV2, "playlistV2");
    if (pl.__typename !== "Playlist") throw new Error("not a playlist: " + pl.__typename);
    const content = need(pl.content, "content");
    const items = [];
    need(content.items, "items").forEach(function (entry) {
      const w = entry && entry.itemV2;
      const d = w && w.data;
      if (!d) return;
      if (w.__typename === "TrackResponseWrapper" && d.__typename === "Track") items.push(track(d, d.uri, entry.uid));
      else if (w.__typename === "LocalTrackResponseWrapper" && d.__typename === "LocalTrack") items.push(localTrack(d, entry.uid));
    });
    return page(need(content.pagingInfo, "pagingInfo").offset, content.totalCount, {
      contextUri: need(pl.uri, "uri"),
      header: { name: pl.name || "", owner: ownerName(pl.ownerV2), imageUrl: firstImage(pl.images) },
      items: items,
    });
  }

  /** Liked Songs; [contextUri] is what the player plays them as (config.likedSongsUri). */
  function liked(raw, contextUri) {
    const tracks = need(need(need(need(need(raw, "answer").data, "data").me, "me").library, "library").tracks, "tracks");
    const items = need(tracks.items, "items")
      .map(function (entry) { return entry && entry.track; })
      .filter(function (t) { return t && t.data && t.data.__typename === "Track"; })
      .map(function (t) { return track(t.data, t._uri || t.data.uri, null); });
    return page(need(tracks.pagingInfo, "pagingInfo").offset, tracks.totalCount, {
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
