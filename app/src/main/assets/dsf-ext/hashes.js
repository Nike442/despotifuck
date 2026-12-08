/*
 * GraphQL persisted-query hashes, read from the web player's own script bundles, so a Spotify update
 * brings its new hashes with it. config.fallbackHashes covers the time before a bundle has been read.
 */
(function (root) {
  "use strict";

  function create(config) {
    const found = {}; // op -> {hash, kind}

    function isBundle(url) {
      try {
        const u = new URL(url);
        return u.hostname === config.bundle.host && u.pathname.indexOf(config.bundle.pathPrefix) === 0 && /\.js$/.test(u.pathname);
      } catch (e) {
        return false;
      }
    }

    function scan(text) {
      const re = new RegExp(config.hashPattern, "g");
      let n = 0;
      let m;
      while ((m = re.exec(String(text || ""))) !== null) {
        found[m[1]] = { hash: m[3], kind: m[2] };
        n++;
      }
      return n;
    }

    function get(op) {
      if (found[op]) return found[op].hash;
      return (config.fallbackHashes && config.fallbackHashes[op]) || null;
    }

    /** True only for operations a bundle defines as queries (safe to run for discovery). */
    function isQuery(op) {
      return !!found[op] && found[op].kind === "query";
    }

    return { isBundle: isBundle, scan: scan, get: get, isQuery: isQuery };
  }

  const api = { create: create };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfHashes = api;
  }
})(this);
