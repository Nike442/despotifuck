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
