/*
 * Spotify's GraphQL answers → the app's own small format ("v":1). The only place that knows their JSON shapes.
 * Every function throws on an unexpected shape; calls.js reports that as "bad-response".
 */
(function (root) {
  "use strict";

  function need(value, what) {
    if (value === undefined || value === null) throw new Error("missing " + what);
    return value;
  }

  function me(raw) {
    const profile = need(need(need(raw, "answer").data, "data").me, "me").profile;
    need(profile, "profile");
    return { v: 1, userId: need(profile.username, "username"), name: profile.name || "" };
  }

  const api = { me: me };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  } else {
    root.DsfNormalize = api;
  }
})(this);
