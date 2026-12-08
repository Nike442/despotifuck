/*
 * The logged-in page's session, copied from its own requests (webRequest.onBeforeSendHeaders):
 * auth headers for api-partner, plus the spclient host and the page's player device id.
 * Values stay in memory only and are never logged.
 */
(function (root) {
  "use strict";

  function create(config) {
    let headers = null;
    let spclient = null;
    let deviceId = null;
    const devicePatterns = config.deviceIdFrom.map(function (p) { return new RegExp(p); });

    function observe(method, url, requestHeaders) {
      let u;
      try {
        u = new URL(url);
      } catch (e) {
        return;
      }
      if (u.hostname.indexOf("spclient") !== -1) {
        for (let i = 0; i < devicePatterns.length; i++) {
          const m = devicePatterns[i].exec(u.pathname);
          if (m) {
            deviceId = m[1];
            spclient = u.origin;
            break;
          }
        }
      }
      if (config.sessionHosts.indexOf(u.hostname) === -1) return;
      const found = {};
      (requestHeaders || []).forEach(function (h) {
        const name = String(h.name).toLowerCase();
        if (config.copyHeaders.indexOf(name) !== -1) found[name] = h.value;
      });
      if (found.authorization) headers = found;
    }

    return {
      observe: observe,
      ready: function () { return headers !== null; },
      headers: function () { return headers ? Object.assign({}, headers) : null; },
      spclient: function () { return spclient; },
      deviceId: function () { return deviceId; },
    };
  }

  const api = { create: create };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfSession = api;
  }
})(this);
