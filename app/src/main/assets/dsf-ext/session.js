/*
 * The logged-in page's session, copied from its own requests (webRequest.onBeforeSendHeaders):
 * auth headers from api-partner (renewed tokens also from the page's frequent spclient requests), plus the
 * spclient host and the page's player device id. Values stay in memory only and are never logged.
 */
(function (root) {
  "use strict";

  function create(config) {
    let headers = null;
    let spclient = null;
    let deviceId = null;
    let deviceSince = 0;
    let tokenSince = 0;
    let waiters = [];
    const devicePatterns = config.deviceIdFrom.map(function (p) { return new RegExp(p); });

    /** Returns true when this request brought a token we didn't have. */
    function observe(method, url, requestHeaders) {
      let u;
      try {
        u = new URL(url);
      } catch (e) {
        return false;
      }
      if (u.hostname.indexOf("spclient") !== -1) {
        for (let i = 0; i < devicePatterns.length; i++) {
          const m = devicePatterns[i].exec(u.pathname);
          if (m) {
            setDevice(m[1]);
            spclient = u.origin;
            break;
          }
        }
      }
      const sessionHost = config.sessionHosts.indexOf(u.hostname) !== -1;
      const tokenHost = (config.tokenHostParts || []).some(function (part) { return u.hostname.indexOf(part) !== -1; });
      if (!sessionHost && !tokenHost) return false;
      const found = {};
      (requestHeaders || []).forEach(function (h) {
        const name = String(h.name).toLowerCase();
        if (config.copyHeaders.indexOf(name) !== -1) found[name] = h.value;
      });
      if (!found.authorization) return false;
      if (!sessionHost && headers === null) return false; // the other headers come from api-partner first
      const before = headers && headers.authorization;
      headers = Object.assign({}, headers, found); // header by header: a request missing one keeps the old value
      if (found.authorization === before) return false;
      tokenSince = Date.now();
      const woken = waiters;
      waiters = [];
      woken.forEach(function (w) { w(true); });
      return true;
    }

    /** Resolves true as soon as the token differs from [stale], false after [ms]. */
    function awaitNewToken(stale, ms) {
      if (headers && headers.authorization !== stale) return Promise.resolve(true);
      return new Promise(function (resolve) {
        let done = false;
        const finish = function (renewed) {
          if (done) return;
          done = true;
          clearTimeout(timer);
          waiters = waiters.filter(function (w) { return w !== finish; });
          resolve(renewed);
        };
        const timer = setTimeout(function () { finish(false); }, ms);
        waiters.push(finish);
      });
    }

    /** A request body the page sent: its player registration names the player's device id. */
    function observeBody(method, url, body) {
      if (method !== "POST" || typeof body !== "string" || body.length === 0) return;
      let u;
      try {
        u = new URL(url);
      } catch (e) {
        return;
      }
      if (u.hostname.indexOf("spclient") === -1 || u.pathname !== config.deviceRegistrationPath) return;
      let id;
      try {
        id = JSON.parse(body).device.device_id;
      } catch (e) {
        return;
      }
      if (typeof id !== "string" || !/^[A-Za-z0-9]{8,80}$/.test(id)) return;
      setDevice(id);
      spclient = u.origin;
    }

    /** A player id seen again keeps its age; a new one (a new page's player) starts at 0. */
    function setDevice(id) {
      if (id === deviceId) return;
      deviceId = id;
      deviceSince = Date.now();
    }

    return {
      observe: observe,
      observeBody: observeBody,
      ready: function () { return headers !== null; },
      headers: function () { return headers ? Object.assign({}, headers) : null; },
      spclient: function () { return spclient; },
      deviceId: function () { return deviceId; },
      /** How long ago the current player id first appeared (null without one). */
      deviceAgeMs: function () { return deviceId ? Date.now() - deviceSince : null; },
      /** The player was rebuilt: the old page's device is gone, so wait for the new page to name its own. */
      forgetDevice: function () { deviceId = null; },
      /** Log out: forget the copied login (headers, host, device), so calls wait for the next login's own page. */
      forgetLogin: function () {
        headers = null;
        spclient = null;
        deviceId = null;
        tokenSince = 0;
      },
      awaitNewToken: awaitNewToken,
      /** Whole minutes since the current token first appeared (null before any). */
      tokenAgeMinutes: function () { return headers ? Math.floor((Date.now() - tokenSince) / 60000) : null; },
    };
  }

  const api = { create: create };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfSession = api;
  }
})(this);
