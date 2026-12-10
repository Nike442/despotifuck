/*
 * The song the page is playing, learned from its own outgoing requests: for every new song the page asks
 * Spotify for that song's details by its exact uri (config.nowTrack, recorded 2026-12-09). No extra traffic.
 */
(function (root) {
  "use strict";

  /** A pathfinder request's {op, variables} from its JSON body, or from the URL's query string; else null. */
  function request(url, body) {
    try {
      if (typeof body === "string" && body.charAt(0) === "{") {
        const j = JSON.parse(body);
        return j && typeof j.operationName === "string" ? { op: j.operationName, variables: j.variables } : null;
      }
      const q = typeof url === "string" ? url.indexOf("?") : -1;
      if (q === -1) return null;
      const params = new URLSearchParams(url.slice(q + 1));
      const op = params.get("operationName");
      const vars = params.get("variables");
      return op ? { op: op, variables: vars ? JSON.parse(vars) : null } : null;
    } catch (e) {
      return null;
    }
  }

  function create(config) {
    const signals = config.nowTrack || [];

    /**
     * The song's uri when this request is a configured signal for it (the same song again too: after a page rebuild
     * the app has forgotten it); null otherwise. [origin]: who sent it;
     * the extension's own calls (moz-extension://) never count, only the page's.
     */
    function observe(url, body, origin) {
      if (typeof origin === "string" && origin.indexOf("moz-extension:") === 0) return null;
      const r = request(url, body);
      if (!r || !r.variables || typeof r.variables !== "object") return null;
      for (let i = 0; i < signals.length; i++) {
        if (signals[i].op !== r.op) continue;
        const uri = r.variables[signals[i].variable];
        if (typeof uri !== "string" || uri.indexOf("spotify:track:") !== 0) return null;
        return uri;
      }
      return null;
    }

    return { observe: observe };
  }

  const api = { create: create };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfNowTrack = api;
  }
})(this);
