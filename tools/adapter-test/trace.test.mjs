import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { opFromBody, describe } = require("../../app/src/main/assets/dsf-ext/trace.js");

test("opFromBody_pathfinderPost", () => {
  const body =
    '{"operationName":"fetchPlaylist","variables":{},"extensions":{"persistedQuery":{"version":1,"sha256Hash":"' +
    "a".repeat(64) +
    '"}}}';
  assert.deepEqual(opFromBody(body), { op: "fetchPlaylist", hash: "a".repeat(64) });
});

test("opFromBody_getQueryString", () => {
  const qs =
    "operationName=libraryV3&variables=%7B%7D&extensions=%7B%22persistedQuery%22%3A%7B%22version%22%3A1%2C%22sha256Hash%22%3A%22" +
    "b".repeat(64) +
    "%22%7D%7D";
  assert.deepEqual(opFromBody(qs), { op: "libraryV3", hash: "b".repeat(64) });
});

test("opFromBody_garbage_returnsNull", () => {
  for (const x of ["", "{", "x=1", null, undefined]) assert.equal(opFromBody(x), null, String(x));
});

test("describe_hidesIds", () => {
  const dev = "c".repeat(40);
  assert.equal(
    describe("POST", "https://gue1-spclient.spotify.com/connect-state/v1/player/command/from/" + dev + "/to/" + dev),
    "POST gue1-spclient.spotify.com/connect-state/v1/player/command/from/:id/to/:id"
  );
  assert.equal(
    describe("PUT", "https://gue1-spclient.spotify.com/connect-state/v1/devices/hobs_" + "e".repeat(40)),
    "PUT gue1-spclient.spotify.com/connect-state/v1/devices/:id"
  );
  assert.equal(
    describe("GET", "https://spclient.wg.spotify.com/color-lyrics/v2/track/4uLU6hMCjMI75M1A2tKUQC"),
    "GET spclient.wg.spotify.com/color-lyrics/v2/track/:id"
  );
});

test("describe_dropsQueryString", () => {
  assert.equal(
    describe("GET", "https://api-partner.spotify.com/pathfinder/v2/query?x=1"),
    "GET api-partner.spotify.com/pathfinder/v2/query"
  );
});

test("describe_garbage_isSafe", () => {
  assert.equal(describe("GET", "not a url"), "GET ?");
});

test("describe_hidesUserNames", () => {
  assert.equal(
    describe("GET", "https://spclient.wg.spotify.com/recently-played/v3/user/someuser123abc/recently-played"),
    "GET spclient.wg.spotify.com/recently-played/v3/user/:id/recently-played"
  );
});
