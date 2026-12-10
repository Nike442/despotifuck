/*
 * Spotify's own requests that fail (an HTTP error, or a network error), as one privacy-safe log line: the host and
 * the first part of the path only (ids hidden). Used to see why the page says "Spotify can't play this right now".
 * The same failure is logged at most once every 30 s; cancelled requests, our own calls and other sites never.
 */
(function (root) {
  "use strict";

  const HOSTS = [/(^|\.)spotify\.com$/, /(^|\.)scdn\.co$/, /(^|\.)spotifycdn\.com$/];
  // the page cancels its own requests on a skip; blocked requests (ours or uBlock's) end as an abort too
  const QUIET = ["NS_BINDING_ABORTED", "NS_ERROR_ABORT"];
  const ID_SEGMENT = [/^(hobs_)?[0-9a-f]{32,}$/i, /^[A-Za-z0-9]{22}$/];
  const SAME_MS = 30000;

  function where(url) {
    let u;
    try {
      u = new URL(url);
    } catch (e) {
      return null;
    }
    if (!HOSTS.some(function (re) { return re.test(u.hostname); })) return null;
    const seg = u.pathname.split("/")[1] || "";
    return u.hostname + "/" + (ID_SEGMENT.some(function (re) { return re.test(seg); }) ? ":id" : seg);
  }

  function what(d) {
    if (typeof d.statusCode === "number") return d.statusCode >= 400 ? "http-" + d.statusCode : null;
    if (typeof d.error !== "string" || QUIET.indexOf(d.error) !== -1) return null;
    return /^[A-Z][A-Z0-9_]{2,60}$/.test(d.error) ? d.error : "network-error";
  }

  function create(opts) {
    const now = (opts && opts.now) || Date.now;
    const seen = {};

    /** A log line for a failed Spotify request (webRequest onCompleted / onErrorOccurred details), or null. */
    function describe(d) {
      if (!d || typeof d.url !== "string") return null;
      if (typeof d.originUrl === "string" && d.originUrl.indexOf("moz-extension:") === 0) return null;
      const w = what(d);
      if (!w) return null;
      const at = where(d.url);
      if (!at) return null;
      const key = w + " " + at;
      const t = now();
      if (seen[key] !== undefined && t - seen[key] < SAME_MS) return null;
      seen[key] = t;
      return "diag: spotify request failed " + key;
    }

    return { describe: describe };
  }

  const api = { create: create };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfFailures = api;
  }
})(this);
