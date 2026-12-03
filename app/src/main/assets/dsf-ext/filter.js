/*
 * DeSpotiFUCK ad filter (runs in the built-in extension's background page).
 * Rule syntax, one per line (see rules.txt):
 *   host:<domain>             blocks that domain and every subdomain
 *   path:<host>|<pathPrefix>  blocks URLs on exactly <host> whose path starts with <pathPrefix>
 *   # comment, blank lines ignored
 */
(function (root) {
  "use strict";

  function create(rules) {
    const hosts = [];
    const paths = [];
    (rules || []).forEach(function (raw) {
      const line = String(raw).trim();
      if (!line || line.charAt(0) === "#") return;
      if (line.indexOf("host:") === 0) {
        const h = line.slice(5).trim().toLowerCase();
        if (h) hosts.push(h);
      } else if (line.indexOf("path:") === 0) {
        const body = line.slice(5);
        const sep = body.indexOf("|");
        if (sep > 0) paths.push([body.slice(0, sep).trim().toLowerCase(), body.slice(sep + 1).trim()]);
      }
    });

    function shouldBlock(url) {
      let u;
      try {
        u = new URL(url);
      } catch (e) {
        return false;
      }
      const host = (u.hostname || "").toLowerCase();
      if (!host) return false;
      for (let i = 0; i < hosts.length; i++) {
        if (host === hosts[i] || host.endsWith("." + hosts[i])) return true;
      }
      for (let i = 0; i < paths.length; i++) {
        if (host === paths[i][0] && u.pathname.indexOf(paths[i][1]) === 0) return true;
      }
      return false;
    }

    return { shouldBlock: shouldBlock };
  }

  const api = { create: create };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfFilter = api;
  }
})(this);
