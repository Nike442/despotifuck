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

    function Failure(code) {
      this.code = code;
    }

    async function query(op, variables) {
      const headers = session.headers();
      if (!headers) throw new Failure("no-session");
      const hash = hashes.get(op);
      if (!hash) throw new Failure("no-hash:" + op);
      let res;
      try {
        res = await fetch(config.pathfinderUrl, {
          method: "POST",
          headers: Object.assign({ "content-type": "application/json;charset=UTF-8" }, headers),
          body: JSON.stringify({
            variables: variables,
            operationName: op,
            extensions: { persistedQuery: { version: 1, sha256Hash: hash } },
          }),
        });
      } catch (e) {
        throw new Failure("network");
      }
      if (!res.ok) throw new Failure("http-" + res.status);
      let body;
      try {
        body = await res.json();
      } catch (e) {
        throw new Failure("bad-response");
      }
      if (!body || (!body.data && body.errors)) throw new Failure("api-error");
      return body;
    }

    /** POSTs a player command to the page's own device. */
    async function command(body) {
      const headers = session.headers();
      if (!headers) throw new Failure("no-session");
      const device = session.deviceId();
      const origin = session.spclient();
      if (!device || !origin) throw new Failure("no-device");
      let res;
      try {
        res = await fetch(origin + config.play.path.split("$device").join(device), {
          method: "POST",
          headers: Object.assign({ "content-type": "application/json;charset=UTF-8" }, headers),
          body: JSON.stringify(body),
        });
      } catch (e) {
        throw new Failure("network");
      }
      if (!res.ok) throw new Failure("http-" + res.status);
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

    async function op(name, args, read) {
      const spec = config.ops[name];
      const raw = await query(spec.op, fill(spec.variables, args));
      return shaped(read, raw);
    }

    const fns = {
      me: function () {
        return op("me", {}, normalize.me);
      },
      "library.playlists": function (args) {
        return op("playlists", { offset: args.offset, limit: args.limit }, normalize.playlists);
      },
      "playlist.tracks": function (args) {
        return op("playlist", { uri: args.uri, offset: args.offset, limit: args.limit }, normalize.playlist);
      },
      "liked.tracks": function (args) {
        return op("liked", { offset: args.offset, limit: args.limit }, function (raw) {
          return normalize.liked(raw, config.likedSongsUri);
        });
      },
      "player.play": play,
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

    return { run: run, probe: probe };
  }

  const api = { create: create, fill: fill };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfCalls = api;
  }
})(this);
