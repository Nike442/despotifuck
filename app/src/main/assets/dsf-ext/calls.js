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
        const device = session.deviceId();
        if (!origin || !device) throw new Failure("no-device");
        return origin + url.slice("spclient:".length).split("$device").join(device);
      }
      return url.indexOf("https://api.spotify.com/") === 0 ? url : null;
    }

    /** A GraphQL error's name when it is a bare name (e.g. PersistedQueryNotFound); "?" for anything else. */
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

    /** POSTs a player command to the page's own device. */
    async function command(body) {
      if (!session.headers()) throw new Failure("no-session");
      const device = session.deviceId();
      const origin = session.spclient();
      if (!device || !origin) throw new Failure("no-device");
      await post("player command", origin + config.play.path.split("$device").join(device), body);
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
    async function rest(fn, address, read) {
      const url = spotifyUrl(address);
      if (!url) throw new Failure("bad-args");
      const res = await get(fn, url);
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

    return { run: run, probe: probe, probeGet: probeGet };
  }

  const api = { create: create, fill: fill };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfCalls = api;
  }
})(this);
