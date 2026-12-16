/*
 * Runs the app's "call" messages against Spotify's API with the page's own session, from the extension's
 * background page. Answers: {v:1,type:"result",id,ok:true,data} or {v:1,type:"result",id,ok:false,error}.
 * Errors: unknown-fn, no-session, no-hash:<op>, no-device, http-<status>, api-error, bad-response, network.
 */
(function (root) {
  "use strict";

  function isPlaceholder(v) {
    return typeof v === "string" && v.length > 1 && v.charAt(0) === "$";
  }

  /** Deep copy of [template] with "$name" strings replaced by args.name; keys with no value are dropped. */
  function fill(template, args) {
    const DROP = {};
    function walk(t) {
      if (isPlaceholder(t)) {
        const v = args[t.slice(1)];
        return v === undefined || v === null ? DROP : v;
      }
      if (Array.isArray(t)) return t.map(walk).filter(function (x) { return x !== DROP; });
      if (t && typeof t === "object") {
        const keys = Object.keys(t);
        const out = {};
        keys.forEach(function (k) {
          const v = walk(t[k]);
          if (v !== DROP) out[k] = v;
        });
        return keys.length > 0 && Object.keys(out).length === 0 ? DROP : out;
      }
      return t;
    }
    const result = walk(template);
    return result === DROP ? {} : result;
  }

  /** n random hex digits (command ids). */
  function randomHex(n) {
    const bytes = new Uint8Array(Math.ceil(n / 2));
    if (typeof crypto !== "undefined" && crypto.getRandomValues) crypto.getRandomValues(bytes);
    else for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256);
    return Array.from(bytes, function (b) { return (b < 16 ? "0" : "") + b.toString(16); }).join("").slice(0, n);
  }

  function create(deps) {
    const config = deps.config;
    const session = deps.session;
    const hashes = deps.hashes;
    const normalize = deps.normalize;
    const fetch = deps.fetch;
    /** Diagnostics only: operation names, codes, counts. Never tokens, names or titles. */
    const log = deps.log || function () {};
    /** Where a query's hash comes from: background.js also reads the page's later scripts (hashes.find). */
    const findHash = deps.findHash || function (op) { return Promise.resolve(hashes.get(op)); };

    function Failure(code) {
      this.code = code;
    }

    /**
     * Sends a request with the page's session (POST with a JSON [body], or GET when [body] is undefined). On http-401
     * (the page's token expired while it sat idle) it waits up to config.tokenWaitMs for the page to use a renewed
     * token, then tries once more.
     */
    async function request(method, what, url, body) {
      for (let attempt = 0; ; attempt++) {
        const headers = session.headers();
        if (!headers) throw new Failure("no-session");
        const init = { method: method, headers: headers };
        if (body !== undefined) {
          init.headers = Object.assign({ "content-type": "application/json;charset=UTF-8" }, headers);
          init.body = JSON.stringify(body);
        }
        let res;
        try {
          res = await fetch(url, init);
        } catch (e) {
          throw new Failure("network");
        }
        if (res.status === 401 && attempt === 0) {
          log("diag: " + what + " got http-401 (token " + session.tokenAgeMinutes() + " min old), waiting for a new one");
          if (await session.awaitNewToken(headers.authorization, config.tokenWaitMs)) {
            log("diag: session: token renewed, trying " + what + " again");
            continue;
          }
          log("diag: session: no new token within " + config.tokenWaitMs + "ms");
        }
        if (!res.ok) throw new Failure("http-" + res.status);
        return res;
      }
    }

    function post(what, url, body) {
      return request("POST", what, url, body);
    }

    function get(what, url) {
      return request("GET", what, url, undefined);
    }

    /**
     * A full URL for a Spotify address: "spclient:/path" means the page's own spclient host, and "$device" in it the
     * page's player device id; else null.
     */
    function spotifyUrl(url) {
      if (typeof url !== "string") return null;
      if (url.indexOf("spclient:/") === 0) {
        const origin = session.spclient();
        if (!origin) throw new Failure("no-device");
        const path = url.slice("spclient:".length);
        if (path.indexOf("$device") === -1) return origin + path; // reads need no device (e.g. while a rebuilt page registers)
        const device = session.deviceId();
        if (!device) throw new Failure("no-device");
        return origin + path.split("$device").join(device);
      }
      return url.indexOf("https://api.spotify.com/") === 0 ? url : null;
    }

    /** A GraphQL error's name when it is a bare name (e.g. PersistedQueryNotFound); "?" for anything else. */
    /** A schema name (field or type) that's safe to log. */
    function plainName(s) {
      return typeof s === "string" && /^[A-Za-z_][A-Za-z0-9_]{0,60}$/.test(s);
    }

    function errorName(errors) {
      const message = errors && errors[0] && errors[0].message;
      return typeof message === "string" && /^[A-Za-z][A-Za-z0-9_]{2,60}$/.test(message) ? message : "?";
    }

    async function query(op, variables) {
      if (!session.headers()) throw new Failure("no-session");
      const hash = await findHash(op);
      if (!hash) throw new Failure("no-hash:" + op);
      const res = await post(op, config.pathfinderUrl, {
        variables: variables,
        operationName: op,
        extensions: { persistedQuery: { version: 1, sha256Hash: hash } },
      });
      let body;
      try {
        body = await res.json();
      } catch (e) {
        throw new Failure("bad-response");
      }
      if (body && !body.data && body.errors) {
        log("diag: " + op + " api-error " + errorName(body.errors));
        throw new Failure("api-error");
      }
      if (!body) throw new Failure("api-error");
      return body;
    }

    /**
     * POSTs a player command to the page's own device. Spotify refuses commands for it (404, or 410 "gone") until the
     * page is the active player: after a fresh login, some cold starts and a lost connection (2026-12-15). Then it
     * sends what the page sends before its own first play (a transfer to itself) and tries again, once more after
     * config.transferWaitMs if the page hasn't reported its player yet.
     */
    async function command(body) {
      if (!session.headers()) throw new Failure("no-session");
      const device = session.deviceId();
      const origin = session.spclient();
      if (!device || !origin) throw new Failure("no-device");
      // a player that has only just registered gets the command a little later: sent at once, it was accepted but
      // the page stayed stuck at 0:00 (2026-12-15)
      const age = session.deviceAgeMs();
      if (age !== null && age < config.deviceSettleMs) {
        // never longer than the settle time, even if the clock was set back since
        const wait = Math.min(config.deviceSettleMs, config.deviceSettleMs - age);
        await new Promise(function (done) { setTimeout(done, wait); });
      }
      const onDevice = function (path) { return origin + path.split("$device").join(device); };
      const send = function () { return post("player command", onDevice(config.play.path), body); };
      try {
        await send();
        return;
      } catch (e) {
        if (!(e instanceof Failure) || config.play.notActive.indexOf(e.code) === -1) throw e;
        log("diag: player command " + e.code + ": making the page's player the active one (transfer), then trying again");
      }
      // before a play the page pauses (the play follows); before a seek, shuffle or repeat the music keeps going
      const playing = !!(body && body.command && body.command.endpoint === "play");
      await post("player transfer", onDevice(config.play.transferPath),
        fill(config.play.transferBody, { commandId: randomHex(32), restorePaused: playing ? "pause" : "restore" }));
      try {
        await send();
      } catch (e) {
        if (!(e instanceof Failure) || config.play.notActive.indexOf(e.code) === -1) throw e;
        await new Promise(function (done) { setTimeout(done, config.transferWaitMs); });
        await send();
      }
    }

    /** args {context, track?, uid?, index?, shuffle?}: shuffle true/false sets shuffle first; absent leaves it. */
    async function play(args) {
      const context = args.context;
      if (typeof context !== "string" || context.length === 0) throw new Failure("bad-args");
      if (typeof args.shuffle === "boolean") {
        await command(fill(config.play.shuffleBody, { shuffle: args.shuffle, commandId: randomHex(32) }));
      }
      const body = fill(config.play.body, {
        context: context, contextUrl: "context://" + context,
        track: args.track, uid: args.uid, index: args.index, commandId: randomHex(32),
      });
      if (!body.command.options.skip_to) body.command.options.skip_to = {}; // what the page sends to play from the top
      // phone test 2026-12-16: once the shuffle sent first was lost (Spotify had seen no player of ours for a while)
      // and the play started shuffled; said in the play too, it holds
      if (typeof args.shuffle === "boolean") body.command.options.player_options_override = { shuffling_context: args.shuffle };
      await command(body);
      return { v: 1 };
    }

    function shaped(fn, raw) {
      try {
        return fn(raw);
      } catch (e) {
        throw new Failure("bad-response");
      }
    }

    /** The phone's time zone, as Spotify's Home asks for it. */
    function timeZone() {
      try {
        return Intl.DateTimeFormat().resolvedOptions().timeZone || "UTC";
      } catch (e) {
        return "UTC";
      }
    }

    /** Runs config.ops[name] and reads the answer; item types the reader doesn't know are logged by name. */
    async function op(fn, name, args, read) {
      const spec = config.ops[name];
      const raw = await query(spec.op, fill(spec.variables, args));
      const unknown = {};
      const report = function (kind) { unknown[kind] = (unknown[kind] || 0) + 1; };
      try {
        return shaped(function (r) { return read(r, report); }, raw);
      } finally {
        Object.keys(unknown).forEach(function (kind) {
          log("diag: " + fn + " skipped unknown " + kind + " x" + unknown[kind]);
        });
      }
    }

    /** A GET to a config.rest address, read as JSON; unknown item kinds are logged by name, as in op(). */
    /** A GET (or a POST of [sendBody]) to a Spotify address, its JSON answer read by [read]. */
    async function rest(fn, address, read, sendBody) {
      const url = spotifyUrl(address);
      if (!url) throw new Failure("bad-args");
      const res = sendBody === undefined ? await get(fn, url) : await post(fn, url, sendBody);
      let body;
      try {
        body = await res.json();
      } catch (e) {
        throw new Failure("bad-response");
      }
      const unknown = {};
      const report = function (kind) { unknown[kind] = (unknown[kind] || 0) + 1; };
      try {
        return shaped(function (r) { return read(r, report); }, body);
      } finally {
        Object.keys(unknown).forEach(function (kind) {
          log("diag: " + fn + " skipped unknown " + kind + " x" + unknown[kind]);
        });
      }
    }

    /** A player command to the page's own device, from a config.play template. */
    async function playerCommand(template, args) {
      await command(fill(template, Object.assign({ commandId: randomHex(32) }, args)));
      return { v: 1 };
    }

    const REPEAT = { off: [false, false], context: [true, false], track: [true, true] };

    /** A playlist Niko could change: a plain playlist uri, never Liked Songs' stand-in. */
    function editableUri(uri) {
      return typeof uri === "string" && /^spotify:playlist:[A-Za-z0-9]+$/.test(uri) && uri !== config.likedSongsUri;
    }

    function playlistArg(args) {
      if (!editableUri(args.playlist)) throw new Failure("bad-args");
      return args.playlist;
    }

    const FOLDER = /^spotify:user:[^:]+:folder:[0-9A-Za-z]+$/;
    const UID = /^[0-9A-Za-z]{1,64}$/;

    /**
     * Sends a change (config.ops[name]) and checks its answer: a refusal can come inside an OK answer, as errors next
     * to data or as an …Error type in a result (or in a list of results). Logs the answer's names and types only.
     */
    async function change(fn, name, args) {
      const spec = config.ops[name];
      const raw = await query(spec.op, fill(spec.variables, args));
      const errors = Array.isArray(raw.errors) ? raw.errors : [];
      const data = raw.data && typeof raw.data === "object" ? raw.data : {};
      let refused = errors.length > 0;
      const typeOf = function (v) {
        const type = v && typeof v.__typename === "string" ? v.__typename : null;
        if (type && /Error$/.test(type)) refused = true;
        return type;
      };
      const shape = Object.keys(data).filter(plainName).map(function (k) {
        const types = (Array.isArray(data[k]) ? data[k] : [data[k]]).map(typeOf).filter(plainName);
        return types.length > 0 ? k + ":" + types.join("|") : k;
      });
      log("diag: " + fn + " answer data=" + (shape.join(",") || "-") + " errors=" + errors.length);
      if (refused) throw new Failure("api-error");
      return { v: 1 };
    }
    const SPOTIFY_ID = /^[0-9A-Za-z]{1,40}$/;

    function isTrackUri(uri) {
      return typeof uri === "string" && /^spotify:track:[A-Za-z0-9]+$/.test(uri);
    }

    /** One song's uri from args, or bad-args. */
    function trackArg(args) {
      if (!isTrackUri(args.uri)) throw new Failure("bad-args");
      return args.uri;
    }

    /** A random version-4 UUID (the page sends one as interactionId with a like). */
    function uuid() {
      const h = randomHex(32).split("");
      h[12] = "4";
      h[16] = "89ab".charAt(parseInt(h[16], 16) % 4);
      const s = h.join("");
      return s.slice(0, 8) + "-" + s.slice(8, 12) + "-" + s.slice(12, 16) + "-" + s.slice(16, 20) + "-" + s.slice(20);
    }

    /** A word-only capStatus for the log ("?" for anything else). */
    function plainWord(s) {
      return typeof s === "string" && /^[A-Z_]{1,30}$/.test(s) ? s : "?";
    }

    const fns = {
      me: function () {
        return op("me", "me", {}, normalize.me);
      },
      "library.playlists": function (args) {
        return op("library.playlists", "playlists", { offset: args.offset, limit: args.limit }, normalize.playlists);
      },
      "playlist.tracks": function (args) {
        return op("playlist.tracks", "playlist", { uri: args.uri, offset: args.offset, limit: args.limit }, normalize.playlist);
      },
      "liked.tracks": function (args) {
        return op("liked.tracks", "liked", { offset: args.offset, limit: args.limit }, function (raw, report) {
          return normalize.liked(raw, config.likedSongsUri, report);
        });
      },
      search: function (args) {
        if (typeof args.query !== "string" || args.query.length === 0) throw new Failure("bad-args");
        return op("search", "search", { query: args.query, limit: args.limit }, function (raw, report) {
          return normalize.search(raw, args.query, report); // the query itself is never logged
        });
      },
      /** M6: one page of every song for [args.query]; each song plays on its own, as in search. */
      "search.tracks": function (args) {
        if (typeof args.query !== "string" || args.query.length === 0) throw new Failure("bad-args");
        return op("search.tracks", "searchTracks", { query: args.query, offset: args.offset, limit: args.limit }, function (raw, report) {
          return normalize.searchTracks(raw, args.offset, report); // the query itself is never logged
        });
      },
      "artist.overview": function (args) {
        return op("artist.overview", "artist", { uri: args.uri }, function (raw, report) {
          return normalize.artist(raw, config.artistTracksContextPrefix, report);
        });
      },
      "album.tracks": function (args) {
        return op("album.tracks", "album", { uri: args.uri, offset: args.offset, limit: args.limit }, function (raw, report) {
          return normalize.album(raw, args.offset, report);
        });
      },
      "player.play": play,
      "tracks.info": function (args) {
        const uris = args.uris;
        if (!Array.isArray(uris) || uris.length === 0 || uris.length > config.tracksInfoMax || !uris.every(isTrackUri)) {
          throw new Failure("bad-args");
        }
        return op("tracks.info", "tracksInfo", { uris: uris }, normalize.tracksInfo);
      },
      "track.liked": function (args) {
        return op("track.liked", "saved", { uri: trackArg(args) }, normalize.saved);
      },
      /** Changes Liked Songs: adds the song, or takes it out. Songs only. */
      "track.like": async function (args) {
        const uri = trackArg(args);
        if (typeof args.liked !== "boolean") throw new Failure("bad-args");
        return change("track.like", args.liked ? "like" : "unlike", { uri: uri, interactionId: uuid() });
      },
      /** M3b. Puts the song in one of Niko's playlists, or takes every copy out (a tick, an untick, a removal). */
      "playlist.curate": function (args) {
        const playlist = playlistArg(args);
        const uri = trackArg(args);
        if (typeof args.add !== "boolean") throw new Failure("bad-args");
        return change("playlist.curate", args.add ? "curate" : "uncurate", { playlist: playlist, uri: uri });
      },
      /** M3b. Adds the song to one of Niko's playlists: before the row [beforeUid], or at the end. */
      "playlist.add": function (args) {
        const playlist = playlistArg(args);
        const uri = trackArg(args);
        const before = args.beforeUid;
        if (before !== undefined && before !== null && !(typeof before === "string" && UID.test(before))) throw new Failure("bad-args");
        const newPosition = before ? { moveType: config.addAt.before, fromUid: before } : { moveType: config.addAt.end, fromUid: null };
        return change("playlist.add", "add", { playlist: playlist, uri: uri, newPosition: newPosition, interactionId: uuid() });
      },
      "track.canvas": function (args) {
        return op("track.canvas", "canvas", { uri: trackArg(args) }, normalize.canvas);
      },
      "track.lyrics": async function (args) {
        const id = trackArg(args).split(":")[2];
        try {
          return await rest("track.lyrics", config.rest.lyrics.split("$id").join(encodeURIComponent(id)), function (raw) {
            return normalize.lyrics(raw, function (status) { log("diag: lyrics capStatus=" + plainWord(status)); });
          });
        } catch (e) {
          if (e instanceof Failure && e.code === "http-404") return { v: 1, synced: false, lines: [] }; // no lyrics
          throw e;
        }
      },
      "player.state": function () {
        return rest("player.state", config.rest.cluster, function (raw, report) {
          return normalize.playerState(raw, config.likedSongsUri, config.artistTracksContextPrefix, config.queueMax, report);
        });
      },
      "player.seek": function (args) {
        if (!Number.isInteger(args.ms) || args.ms < 0) throw new Failure("bad-args");
        return playerCommand(config.play.seekBody, { ms: args.ms });
      },
      "player.shuffle": function (args) {
        if (typeof args.on !== "boolean") throw new Failure("bad-args");
        return playerCommand(config.play.shuffleBody, { shuffle: args.on });
      },
      "player.repeat": function (args) {
        const flags = Object.prototype.hasOwnProperty.call(REPEAT, args.mode) ? REPEAT[args.mode] : null;
        if (!flags) throw new Failure("bad-args");
        return playerCommand(config.play.repeatBody, { repeatContext: flags[0], repeatTrack: flags[1] });
      },
      /** M3b. The playlists Niko can change, with whether each holds the song [uri] (Spotify needs a song). */
      "playlists.editable": function (args) {
        const uri = trackArg(args);
        if (args.folder !== undefined && !(typeof args.folder === "string" && FOLDER.test(args.folder))) throw new Failure("bad-args");
        return op("playlists.editable", "editable", { uri: uri, offset: args.offset, limit: args.limit, folder: args.folder }, normalize.editable);
      },
      /** M4: Spotify's own Home tiles (the top of its Home), for Home's small tiles. */
      "home.tiles": function () {
        return op("home.tiles", "homeTiles", { timeZone: timeZone() }, normalize.homeTiles);
      },
      "playlist.canEdit": function (args) {
        return op("playlist.canEdit", "canEdit", { playlist: playlistArg(args) }, normalize.canEdit);
      },
      /** Spotify's suggestions for one of Niko's playlists, without the ids in [skip] (Refresh). */
      "playlist.suggestions": function (args) {
        const playlist = playlistArg(args);
        const skip = args.skip;
        if (!Array.isArray(skip) || skip.length > config.suggestionsSkipMax || !skip.every(function (id) {
          return typeof id === "string" && SPOTIFY_ID.test(id);
        })) throw new Failure("bad-args");
        const s = config.rest.suggestions;
        return rest("playlist.suggestions", s.address, normalize.suggestions,
          fill(s.body, { playlist: playlist, skip: skip, count: config.suggestionsCount }));
      },
      /** A song on its own (as the page plays a song tapped in search): it is its own context, autoplay follows. */
      "player.playSong": function (args) {
        if (typeof args.track !== "string" || args.track.length === 0) throw new Failure("bad-args");
        return play({ context: args.track });
      },
    };

    async function run(msg) {
      const fn = fns[msg && msg.fn];
      const id = msg && msg.id;
      if (!fn) return { v: 1, type: "result", id: id, ok: false, error: "unknown-fn" };
      try {
        const data = await fn(msg.args || {});
        return { v: 1, type: "result", id: id, ok: true, data: data };
      } catch (e) {
        return { v: 1, type: "result", id: id, ok: false, error: e instanceof Failure ? e.code : "bad-response" };
      }
    }

    /** Discovery only: the raw answer of an operation a bundle marks as a query (never a mutation). */
    async function probe(op, variables) {
      if (!hashes.isQuery(op)) return { ok: false, error: "not-a-query" };
      try {
        return { ok: true, body: JSON.stringify(await query(op, variables || {})) };
      } catch (e) {
        return { ok: false, error: e instanceof Failure ? e.code : String(e) };
      }
    }

    /** Discovery only: the raw answer of a GET to api.spotify.com or the page's spclient host. */
    async function probeGet(url) {
      try {
        const full = spotifyUrl(url);
        if (!full) return { ok: false, error: "not-allowed" };
        const res = await get("probe-get", full);
        return { ok: true, body: await res.text() };
      } catch (e) {
        return { ok: false, error: e instanceof Failure ? e.code : String(e) };
      }
    }

    /** Discovery only: the raw answer of a POST to one of config.probePostAddresses (reads only). */
    async function probePost(address, body) {
      try {
        if ((config.probePostAddresses || []).indexOf(address) === -1) return { ok: false, error: "not-allowed" };
        const full = spotifyUrl(address);
        if (!full) return { ok: false, error: "not-allowed" };
        const res = await post("probe-post", full, body || {});
        return { ok: true, body: await res.text() };
      } catch (e) {
        return { ok: false, error: e instanceof Failure ? e.code : String(e) };
      }
    }

    return { run: run, probe: probe, probeGet: probeGet, probePost: probePost };
  }

  const api = { create: create, fill: fill };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfCalls = api;
  }
})(this);
