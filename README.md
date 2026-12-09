# DeSpotiFUCK

Personal Android app: a Melo-style interface over Spotify's web player, ads blocked.
Not affiliated with Spotify. Private, personal use only.

- Design: `docs/superpowers/specs/2026-12-02-despotifuck-design.md`
- Plans: M1 bridge + Library (done 2026-12-09): `docs/superpowers/plans/2026-12-08-m1-bridge-and-library.md`; M2 Search, artist and album pages (done 2026-12-09): `docs/superpowers/plans/2026-12-09-m2-search.md`; next is M3 (Now Playing). M0 spike: `docs/superpowers/plans/2026-12-02-m0-foundation-and-spike.md`

## Builds

GitHub Actions builds the app on every push. Tagging `v*` publishes a Release with
`DeSpotiFUCK-<tag>.apk` attached — download that on the phone and install it.

Local adapter tests: `node --test "tools/adapter-test/*.test.mjs"`
