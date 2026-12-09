/*
 * GraphQL persisted-query hashes, read from the web player's own script bundles, so a Spotify update
 * brings its new hashes with it. config.fallbackHashes covers the time before a bundle has been read.
 *
 * Some operations (search) are defined only in later scripts ("chunks") the page loads when it needs them. The main
 * bundle lists every chunk (config.chunkMap); find() reads them until the operation turns up, and snapshot()/restore()
 * keep what each chunk defined, so that happens once per Spotify release. The main bundle's definitions always win.
 */
(function (root) {
  "use strict";

  function create(config) {
    const found = {}; // op -> {hash, kind, from: "main" | "chunk"}
    const known = {}; // chunk url -> {op: {hash, kind}}: what each chunk defined (also restored from a snapshot)
    let chunks = []; // the current main bundle's chunk URLs, in its order
    let scanned = {}; // chunk url -> true once its definitions are in `found`
    let mainUrl = null;
    let queue = Promise.resolve(); // find() calls run one after another, so they share one scan

    function fileName(url) {
      try {
        return new URL(url).pathname.split("/").pop();
      } catch (e) {
        return "";
      }
    }

    function isBundle(url) {
      try {
        const u = new URL(url);
        return u.hostname === config.bundle.host && u.pathname.indexOf(config.bundle.pathPrefix) === 0 && /\.js$/.test(u.pathname);
      } catch (e) {
        return false;
      }
    }

    function isMain(url) {
      return new RegExp(config.bundle.mainPattern).test(fileName(url));
    }

    function definitions(text) {
      const re = new RegExp(config.hashPattern, "g");
      const defs = {};
      let m;
      while ((m = re.exec(String(text || ""))) !== null) defs[m[1]] = { hash: m[3], kind: m[2] };
      return defs;
    }

    function addChunkDefinitions(defs) {
      Object.keys(defs).forEach(function (op) {
        if (!found[op]) found[op] = { hash: defs[op].hash, kind: defs[op].kind, from: "chunk" };
      });
    }

    /**
     * Reads the definitions in a script. [url] tells a chunk from the main bundle (no url = main bundle): a chunk never
     * replaces what the main bundle defined, and a new main bundle (a Spotify release) forgets the old build's chunks.
     */
    function scan(text, url) {
      const defs = definitions(text);
      if (url && !isMain(url)) {
        known[url] = defs;
        scanned[url] = true;
        addChunkDefinitions(defs);
      } else {
        if (url && mainUrl && url !== mainUrl) {
          Object.keys(found).forEach(function (op) { delete found[op]; });
          chunks = [];
          scanned = {};
        }
        if (url) mainUrl = url;
        Object.keys(defs).forEach(function (op) {
          found[op] = { hash: defs[op].hash, kind: defs[op].kind, from: "main" };
        });
      }
      return Object.keys(defs).length;
    }

    /** Every chunk URL the main bundle's runtime map names, in its order (a chunk without a name uses its id). */
    function chunkUrls(text) {
      const m = new RegExp(config.chunkMap.pattern).exec(String(text || ""));
      if (!m) return [];
      const entries = function (body) {
        const out = [];
        const re = /"?([\w-]+)"?:"([^"]*)"/g;
        let e;
        while ((e = re.exec(body)) !== null) out.push([e[1], e[2]]);
        return out;
      };
      const names = {};
      entries(m[config.chunkMap.namesGroup]).forEach(function (e) { names[e[0]] = e[1]; });
      const base = "https://" + config.bundle.host + config.bundle.pathPrefix;
      const urls = entries(m[config.chunkMap.hashesGroup]).map(function (e) {
        return base + (names[e[0]] || e[0]) + "." + e[1] + ".js";
      });
      return urls.filter(function (u, i) { return urls.indexOf(u) === i; });
    }

    function addChunks(urls) {
      (urls || []).forEach(function (u) {
        if (chunks.indexOf(u) === -1) chunks.push(u);
      });
    }

    function get(op) {
      if (found[op]) return found[op].hash;
      return (config.fallbackHashes && config.fallbackHashes[op]) || null;
    }

    async function findNow(op, fetchText) {
      if (found[op]) return found[op].hash;
      const hint = config.chunkHints && config.chunkHints[op];
      const hinted = hint ? chunks.filter(function (u) { return fileName(u).indexOf(hint) !== -1; }) : [];
      const order = hinted.concat(chunks.filter(function (u) { return hinted.indexOf(u) === -1; }));
      for (const url of order) {
        if (scanned[url]) continue;
        let defs = known[url];
        if (!defs) {
          try {
            defs = definitions(await fetchText(url));
          } catch (e) {
            continue; // left unscanned: tried again next time
          }
          known[url] = defs;
        }
        scanned[url] = true;
        addChunkDefinitions(defs);
        if (found[op]) break;
      }
      return get(op);
    }

    /** The hash for [op]: from the scripts read so far, else from the chunks not read yet, else the fallback. */
    function find(op, fetchText) {
      const result = queue.then(function () { return findNow(op, fetchText); });
      queue = result.catch(function () {});
      return result;
    }

    /** True only for operations a bundle defines as queries (safe to run for discovery). */
    function isQuery(op) {
      return !!found[op] && found[op].kind === "query";
    }

    function snapshot() {
      return { chunks: JSON.parse(JSON.stringify(known)) };
    }

    function restore(s) {
      if (s && s.chunks && typeof s.chunks === "object") Object.assign(known, s.chunks);
    }

    return {
      isBundle: isBundle, scan: scan, get: get, isQuery: isQuery,
      chunkUrls: chunkUrls, addChunks: addChunks, find: find, snapshot: snapshot, restore: restore,
    };
  }

  const api = { create: create };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfHashes = api;
  }
})(this);
