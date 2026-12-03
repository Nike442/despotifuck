# Spotify adapter notes

Everything the app knows about Spotify's web player lives in `app/src/main/assets/adapter.js` (CONFIG block) and `app/src/main/assets/adblock/rules.txt`. This file records where each value came from and whether it has been verified on a real device.

## Current values

| What | Value | Source | Verified |
|---|---|---|---|
| Desktop user-agent | Chrome 142 / Windows 10 (`SpotifyConfig.DESKTOP_UA`) | chosen | no |
| Next button | `[data-testid="control-button-skip-forward"]` | seed (known web-player test id) | no |
| Previous button | `[data-testid="control-button-skip-back"]` | seed | no |
| Play/pause button | `[data-testid="control-button-playpause"]` | seed | no |
| Ad marker | `[data-testid="context-item-info-ad-subtitle"]` | seed, guess | no |
| Login button | `[data-testid="login-button"]` | seed | no |
| Login hosts | `accounts.spotify.com` | known | no |
| Primary control path | page's own `navigator.mediaSession` action handlers (captured) | design | no |
| Track metadata | `navigator.mediaSession.metadata` setter hook | design | no |
| Position/duration | last `HTMLMediaElement` that called `play()` | design | no |
| Ad hosts/paths | see `rules.txt` | seed list | no |

## Findings from M0

_To fill in from Niko's checklist results and the debug log._
