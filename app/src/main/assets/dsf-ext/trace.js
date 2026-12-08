/*
 * Discovery helpers for the API trace (background.js, cmd "trace-api"): which pathfinder operation a request
 * runs, and a privacy-safe one-line description of a request (ids replaced by ":id", no query string).
 */
(function (root) {
  "use strict";

  const ID_SEGMENT = [/^(hobs_)?[0-9a-f]{32,}$/i, /^[A-Za-z0-9]{22}$/];

  function pick(o) {
    const op = o && o.operationName;
    const pq = o && o.extensions && o.extensions.persistedQuery;
    const hash = pq && pq.sha256Hash;
    return typeof op === "string" && typeof hash === "string" ? { op: op, hash: hash } : null;
  }

  /** A pathfinder POST body (JSON) or GET query string → {op, hash}, else null. */
  function opFromBody(text) {
    if (typeof text !== "string" || !text) return null;
    try {
      if (text.charAt(0) === "{") return pick(JSON.parse(text));
      const params = new URLSearchParams(text);
      const ext = params.get("extensions");
      return pick({ operationName: params.get("operationName"), extensions: ext ? JSON.parse(ext) : null });
    } catch (e) {
      return null;
    }
  }

  function describe(method, url) {
    let u;
    try {
      u = new URL(url);
    } catch (e) {
      return method + " ?";
    }
    const segs = u.pathname.split("/");
    const path = segs
      .map(function (seg, i) {
        if (i > 0 && segs[i - 1] === "user" && seg) return ":id"; // user names are personal
        return ID_SEGMENT.some(function (re) { return re.test(seg); }) ? ":id" : seg;
      })
      .join("/");
    return method + " " + u.hostname + path;
  }

  const api = { opFromBody: opFromBody, describe: describe };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfTrace = api;
  }
})(this);
