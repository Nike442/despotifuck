# M6 and M7: the decisions Claude made, and the small findings left for later

Copied from the build ledgers (2026-12-11) when M6 and M7 were built. Each decision ends with what it costs if it was wrong.

## M6 (polish) decisions
- Task 1: Ruling: recorded from the web player's search chunk in a logged-out browser (op searchTracks, hash, variables, answer path data.searchV2.tracksV2) instead of trace-api on the phone (Claude app was in front) — the chunk is the source the extension itself scans; the probe on the phone was refused (not-a-query) until the extension knows the op — page size and the real answer get confirmed by a probe after Task 2's build; if the shape differs, fixture and normalize change then.
- Task 2: Ruling: an unknown Home tile is logged through op()'s existing line "diag: home.tiles skipped unknown <wrapper>/<type> xN" instead of a new "home tile skipped" line — same information (kind only), one log format — none. Podcast tiles (PodcastOrAudiobookResponseWrapper) count as known-skipped, not unknown.
- Task 2: Ruling: added run_searchTracks_withoutWords_isRefused and homeTiles_kindsTheAppCantOpen_areNotReported (a guard that passed before the change, by design) — cheap guards — none.
- Task 4: Ruling: full-screen spinners and error boxes stay centred on the whole screen, not the space above the panels — Spinner/ErrorBox are also used inside sheets and list items, where a bottom inset would be wrong; the offset is about half the panels' height — cost: they sit ~70 dp low.
- Task 4: Ruling: the Debug screen is padded as a whole (its log list is only 140 dp when the web player shows) — keeps the log readable — none.
- Task 5: Ruling: Haze in a sheet's window (HazeInput.Sources across windows) left the song menu invisible on the phone (only "Close sheet" in the UI dump) → sheets and the Log out dialog use the planned fallback: FrostBehindWindow() (FLAG_BLUR_BEHIND + blurBehindRadius via the window's LayoutParams) under FrostSheetTint. The phone reports mBlurEnabled=false (window blur off system-wide; a setting we don't touch), so on Niko's phone sheets are a deep tint (0xF21E1622) with no blur — cost: sheets look less glassy than the mini-player/tab bar; if Niko turns window blur on, they blur.
- Task 5: Ruling: the Undo message inside the Add-to-playlist sheet's window gets LocalHaze = null (tint only) for the same reason — none.
- Task 6: Ruling: only the Add-to-playlist sheet passes retrying = true (its error stays up while it asks again); every other caller's Retry puts its state back to Loading, so the card is replaced by the spinner at once and the spinner is the busy sign — cost: none.
- Task 6: Ruling: the Wi-Fi-off look is not run by Claude (Wi-Fi is a phone setting, off-limits) → Niko's checklist item. Cold start: Home opens from its saved copy at once, so no spinner shows there; "Starting Spotify…" shows only where a spinner is up during start (e.g. a playlist opened in the first seconds) → checklist item — cost: unverified on the phone until Niko's check.
- Task 7: Ruling: the three-covers check (wash fades to each, holds during an ad) needs music playing → Niko's checklist with his OK (play-test rule) — cost: the wash's look on real covers is unseen until then.
- Task 7: Ruling: Palette runs inside runCatching (a cover bitmap Palette can't read keeps the last wash) and TopGradient was removed (only AppShell used it); DsfColors.GradientTop/GradientMid stay as the same values SongWash.Default holds — none.
- Task 8: Ruling: the on-phone lyric taps (jump, play from pause, plain lyrics do nothing) need music playing → Niko's checklist with his OK — cost: unseen on the phone until then.
- Task 9: Ruling: the end of a 1000-song list and a rare word's short list were not scrolled on the phone (the pager's end handling is unit-tested, and the fixture's last-page test covers the reader) → Niko's checklist — cost: a wrong end on a real list would show as a spinner that never stops at the bottom.
- Task 9: Ruling: ListHeader takes showCover and nullable onPlay/onShuffle (Play/Shuffle drawn only when both are given) rather than a second header — smallest change — none.
- Task 10: Ruling: GeckoEngine's onPageLost is a required constructor parameter (a default can't call the engine's own replaceSession), so the service is the only one that decides — none.
- Task 10: Ruling: "playing" for the gate is the service's stats.playing (the plan's choice), not the engine's media.playing that replaceSession used before — cost: if the two disagree at the moment of a kill, a playing song could be put off; both come from the same media session updates.
- Task 11: Ruling: the status-bar hand (ic_stat_dsf) is a filled white silhouette, not an outline — at 24 dp the outline of six overlapping shapes draws their inner crossings; a filled hand reads as one shape — cost: if Niko wants the outline look there, one file to change.
- Task 11: Ruling: values/ic_launcher_background.xml (colour #3B1F3A) deleted: nothing else used it — none.
- Task 12: Ruling: PlaylistEdits' companion became public with KEY public and UNDO/LIKED private (the test needs KEY) — none.
- Final: Ruling: the whole-branch review runs before Task 13 (phone check + docs), because the phone isn't connected; Task 13 then checks the fixed build on the phone and writes the docs — cost: none (the review covers the code, the phone check covers the look).
- Final: Ruling: blur strength, icon drawing and exact tint — settled on the phone in Q1/Q7 — cost: a look Niko dislikes, one value to change.
- Final: Ruling: whether Spotify's ads carry a picture — the fix covers both cases (no picture: nothing is remembered wrongly) — none.
- Final: Ruling: whether GeckoView fires onDeactivated on navigation — the fix forgets the song either way (late pause or deactivation) — none.
- Final: Ruling: Next/Previous do nothing after a put-off rebuild until Play — the plan's choice and the existing behaviour after any rebuild; Next does rebuild the player — cost: one extra press on the watch in that rare case.
- Final: Ruling: a second Play/Pause during the ~15 s resume after a rebuild — the existing resume path, unchanged by M6 — cost: as before M6.
- Final: Ruling: See all loses its scroll after Go to artist → Back — every song list already does this — cost: a scroll back.
- Final: Ruling: a message over the tab bar blocks tab taps for ~4 s — M3b's design — none new.
- Final: Ruling: after the 15 s wait Home may show "Spotify is still starting…" — the fallback the spec asked for — none.
- Final: Ruling: #1ED760 in the icon — the plan's colour; it's a colour, not Spotify's logo — none.
- Final: Ruling: the reviewer's note that the login GeckoView now sits inside the blur's source — checked in Q12 (log back in) — cost: a login screen that doesn't draw, found before Niko depends on it.

## M6 small findings left for later
- a lyric tap right after a rebuild-on-open plays from the paused spot, not the tapped line (no media session yet; onSeek fails, PLAY resumes at the old spot). **Fixed 2026-12-13** (cleanup round).
- Debug's "Full screen" web player has no bottom inset, so the panels cover its bottom ~180 dp.
- the Undo message over Now Playing blurs the screen hidden under Now Playing (should get LocalHaze = null while Now Playing is open). **Fixed 2026-12-13** (cleanup round).
- plain messages and Undo share one queue; a 4 s plain message can hold an Undo back so it appears late over the tab bar. **Partly fixed 2026-12-13:** a message on screen gives way to an Undo; one still waiting in line goes first.
- stale doc comments: send()'s KDoc now sits above logOut's in PlaybackService; rebuildPlayer's KDoc mentions only the sound part.
- RebuildGate logs ", rebuilt on play" for Next/Previous too (", rebuilt on a skip" would be exact).
- the animated wash colours are read during composition, so AppShell recomposes each frame for 500 ms per song change (drawBehind would keep it to drawing).
- "See all songs" shows even when the search found fewer songs than the top list holds. **Fixed 2026-12-13** (cleanup round). (the extension now passes Spotify's song total)
- a cover Palette can't read is silent (no diag line).
- allowBackup="false" stops Google cloud backup (as asked) but not device-to-device transfer (Smart Switch); dataExtractionRules only if Niko also wants that.
- GeckoEngine could ignore onKill/onCrash from a session that's no longer the current one (reviewer's hardening suggestion).

## M7 (Customization) decisions
- Ruling: M7's code starts before M6's Task 13 (the plan says after) — the phone isn't connected (Niko home ~3:30) and Niko said to build now; M6's phone check will run on M6's own last build (run 48843835122, M6-only), so the two still don't mix; each M7 task's on-phone Step 4 check moves to the phone session — cost if wrong: an M6 phone finding lands as a fix commit in the middle of M7's range.
- Task 2: Ruling: the on-phone check (Solid at once, kept after restart) moves to the phone session — the phone isn't connected — cost if wrong: a look bug found later than planned.
- Task 3: Ruling: 11 ready-made gradients (plum, ocean, forest, sunset, midnight, wine, teal, ember, violet, slate, rose); tops darkened in steps of 3% until ≥ 4.6:1 — the builder's call per the spec — cost if wrong: Niko wants other colours (a list edit).
- Task 3: Ruling: the picker's swatches show the colours as used (darkened), with a note saying so; the page has no scroll (it fits) so drags on the square never scroll — cost if wrong: on a smaller screen the hue bar could be cut off (only Niko's S23+ matters).
- Task 3: Ruling: the on-phone check moves to the phone session (phone not connected) — cost if wrong: a picker bug found later.
- Task 4: Ruling: tab names and icons moved to a new ui/nav/TabLook.kt (not in the plan's file list), shared by the bar and the order list; Nav.kt stays free of UI code — cost if wrong: none (one small file).
- Task 4: Ruling: the first tab follows the order through changeCustom (every change sets nav.withFirst(tabs.first())) rather than in the Tabs section — same effect, one place — cost if wrong: none.
- Task 4: Ruling: the on-phone check moves to the phone session (phone not connected).
- Task 5: Ruling: the other-app check counts media/game players and cancels only on a rise above the fewest seen since the pause (VolumeRule.playersChanged, 4 extra tests) instead of "any active media player while ours is paused" — Android lists players without saying whose, so our own paused player could cancel every volume pause; this works whether ours stays listed or not — cost if wrong: another app's sound starting exactly as ours drops out isn't noticed (the 5 minutes still cover it).
- Task 5: Ruling: both the volume settings observer and Android's VOLUME_CHANGED_ACTION broadcast feed one check that acts only on a real change of (volume, output) — the plan had the broadcast as a fallback if the observer fails with the screen off; listening to both up front avoids a second phone round — cost if wrong: none (duplicates are dropped).
- Task 5: Ruling: forgotten volume pauses are logged ("diag: volume pause forgotten (<why>)", no names) besides the plan's three lines — for checking C5–C10 on the phone — cost if wrong: a few log lines.
- Task 5: Ruling: send()'s stray KDoc (M6 deferred minor 5) folded into send's new KDoc, since this task rewrites it — cost if wrong: none.
- Task 5: Ruling: the on-phone sound checks move to the phone session (phone not connected; they need Niko's OK and his volume keys/earbuds).
- Task 6: Ruling: the phone check and docs (Task 6) run after the final review, together with M6's Task 13, when the phone is connected — the final review needs no phone — cost if wrong: a phone finding lands after the review.
- Final: Ruling: checklist C7 as written can't be done (after a volume pause the watch offers Play) — reworded to play-then-pause on the watch; rows added for screen-off 2+ min resume and a quick 1→0→1 — cost if wrong: none (docs).
- Final: Ruling: declined items 1–5, 8–10 (screen-off resume, mid-switch reads, player count false-cancel, stray device events, both volume notices firing, buds sending play on reconnect, the output switcher, picker fit) are checked on the phone in C5–C10 and the added rows; a failure there becomes a fix — cost if wrong: a resume that doesn't come back (never music that starts unasked, except item 1's restart path).
- Final: Ruling: declined 6 (Spotify on the PC pulled to the phone by a volume-up within 5 min) and 7 (media muted by Do Not Disturb reads as zero, so unmuting within 5 min resumes) stand — the spec accepted the 5-minute limit as the guard, and muting is the rule's meaning — cost if wrong: a rare unwanted resume within 5 minutes.
- Task 6: Ruling: C4's first cold start (force-stop ~1 s after the last change) showed Home and then lost the front; no crash logged; two reruns (warm and cold) opened on Search — counted as passed — cost if wrong: after being killed right after a change, the app could open once on the old first tab.

## M7 small findings left for later
- tapping a song (library.play) forgets a volume pause only once the player reports playing; a failed tap + volume up within 5 min resumes the old song.
- every drag step in the colour picker saves 8 keys with separate apply() calls (write storm; could hitch on leaving).
- the log shows the raw command JSON in "volume pause forgotten ({"cmd":"pause"} pressed)".
- the picker's hue bar and square reach 16dp from the screen edges; a drag starting there can trigger the Back gesture (no systemGestureExclusion). **Fixed 2026-12-13** (cleanup round). The picker keeps out of the side gesture zone (`WindowInsets.systemGestures`); Niko's phone has none (Back is a bottom swipe), so there it is unchanged.
- returning from Custom resets the gradient row's scroll, so the ringed Custom tile is off-screen.
- an unknown saved gradient id shows plum with no tile ringed.
- Solid also makes the Undo message solid (it uses frosted()). **Fixed 2026-12-13** (cleanup round).
- the service's sound wiring (event order, dedup, noisy/device forgetting) has no tests.
