# DeSpotiFUCK

Personal Android app: a Melo-style interface over Spotify's web player, ads blocked.
Not affiliated with Spotify. Private, personal use only.

- Design: `docs/superpowers/specs/2026-12-02-despotifuck-design.md`
- Plans: M1 bridge + Library (done 2026-12-09): `docs/superpowers/plans/2026-12-08-m1-bridge-and-library.md`; M2 Search, artist and album pages (done 2026-12-09): `docs/superpowers/plans/2026-12-09-m2-search.md`; M3 Now Playing (done 2026-12-10): `docs/superpowers/plans/2026-12-09-m3-now-playing.md`; M3b playlists (done 2026-12-10): `docs/superpowers/plans/2026-12-10-m3b-playlists.md`; M4 Home and Settings (done 2026-12-10): `docs/superpowers/plans/2026-12-10-m4-home-and-settings.md`; M5 local music skipped (Niko, 2026-12-10); M6 polish (built 2026-12-11): `docs/superpowers/plans/2026-12-10-m6-polish.md`; M7 customization (built 2026-12-11): `docs/superpowers/plans/2026-12-11-m7-customization.md`. M0 spike: `docs/superpowers/plans/2026-12-02-m0-foundation-and-spike.md`

## Builds

GitHub Actions builds the app on every push. Tagging `v*` publishes a Release with
`DeSpotiFUCK-<tag>.apk` attached — download that on the phone and install it.

Local adapter tests: `node --test "tools/adapter-test/*.test.mjs"`
