# Forge Browser

An Android-first browser with a **built-in file/media downloader**, built by
[XanForge](https://github.com/xanforge) for phone users who pay for every
megabyte.

> **Status: v0.3.8, debug APK built with AdMob integrated.**
> Chrome-parity pack on top of the Phoenix + Titanium merge, plus
> Google Mobile Ads: UMP consent, adaptive banner (home/downloads),
> frequency-capped interstitial after downloads, and rewarded ads —
> free users watch 3 rewarded ads to unlock the download button for
> 24 hours; Pro bypasses the gate and all ads. **Debug builds use
> Google TEST ad units/app ID; release uses the real units.**
> The core is unit-tested (131 tests, passing); the signed debug APK
> (minSdk 26, targetSdk 34) is verified with `apksigner`/`aapt2`.
> Real ads won't serve until the app is reviewed/listed (Play) and
> `app-ads.txt` is hosted (see [MONETIZATION.md](MONETIZATION.md)).
> Play Store submission still requires target SDK 36 and a signed .aab.

## Why

For many Nigerian phone users, data is expensive and networks drop
mid-download. Browsers that restart a 200 MB download from zero after a
network hiccup waste real money. Forge Browser is built around that:

- **Pause / resume** with HTTP Range requests — a dropped network pauses
  the download; it resumes from the byte it reached, not from zero.
- **Wi-Fi-only policy** in the queue: downloads can wait for Wi-Fi instead
  of silently burning mobile data.
- **Always-on video detection**: whenever a page has playable video,
  an orange floating ⬇ button appears automatically (with a count
  badge). Detection watches the network requests the page makes
  (including extensionless CDN URLs from X, TikTok, Facebook,
  Instagram, YouTube), scans `<video>`/`<audio>` DOM sources and
  `og:video` meta, and rescans as feeds inject new players. Downloads
  replay the page's Referer/User-Agent/cookies so session-bound CDN
  links keep working. Open, unencrypted HLS streams download as one
  `.ts` file.
- **No duplicate downloads**: tapping the same link twice reuses the
  existing task.
- **Safe filenames**: server-provided names are sanitized and collisions
  get `name (1).ext` instead of overwriting.

### Boundary

Forge Browser downloads media and files that a page **openly serves**
for playback (markup sources and the media requests the page itself
makes). It does **not** circumvent DRM, paywalls, login walls, or
streaming-service protection, never cracks signature ciphers, and is
not a tool for ripping protected streams. Honest per-platform limits:

- **X / TikTok / Facebook / Instagram**: progressive MP4s the player
  loads are detected and downloadable with session headers.
- **Generic sites**: direct video/audio files and open HLS streams
  download; encrypted HLS and DASH are detected and labelled, not
  decrypted.
- **YouTube**: streams are detected, but they may be video-only,
  expire quickly, or be protected — the picker says so per item and a
  download may fail. Protected videos will not download.

## Features (Phoenix + Titanium, realistic set)

**Phoenix side:** WhatsApp Status Saver (SAF folder picker — only the
`.Statuses` folder you pick, no broad storage permission), scoped file
manager (downloads + picked folder, sort/open/share/rename/delete),
bundled ad/tracker blocker with per-site allowlist + blocked counter,
data-saver lite mode (block images/autoplay, JS toggle, text zoom —
honestly labelled; no proxy compression), incognito tabs, built-in
video/audio player, home page with speed-dial + bookmarks + cached RSS
headlines, desktop mode, multiple search engines, dark/light themes.

**Titanium side (built-in equivalents):** privacy controls (clear
history/cache/cookies, cookie toggle, pop-up blocker, Do Not Track),
external download-manager handoff, reader mode, find in page,
share/copy/shortcut/translate, consolidated Settings. **Chrome
extension support is not possible in a WebView app** — it needs a
Chromium fork (Titanium is ~80–300 MB; Forge is under 1 MB) — so it is
roadmap, not faked.

**Chrome-parity (v0.3):** omnibox with local (history/bookmarks/
speed-dial) + search-engine suggestions, lock icon + site-info dialog,
per-site settings (JavaScript/cookies/images/pop-ups/desktop, persisted
per host), tab groups/duplicate/close-all/recently-closed, reading
list, save page offline (.mht) + reopen offline, print / save as PDF,
share via locally-generated QR code, page screenshot, voice search,
picture-in-picture, default-browser role request + share-target intent,
text-selection Search/Translate/Share, force-dark web pages, zoom
controls, clear-data time ranges, download-now vs later-on-Wi-Fi
scheduling, favicon home-screen shortcuts, and on-device deceptive-URL
warnings (heuristic — honestly not Google Safe Browsing). Android
Autofill is enabled so password managers can fill logins; **Forge
stores no passwords** (a built-in vault needs a proper crypto design —
roadmap). Excluded honestly: Chrome extensions, Google account sync,
Chrome Web Store, Lens, built-in translate engine (routes to Google
Translate), WebAPK install (needs a Chromium shell).

**Core:** persistent history/bookmarks, tab switcher + session restore,
downloads with live speed/ETA under a foreground service (progress
notification, pause/cancel), long-press link/image menu, error page
with retry, SSL warnings that never silently proceed.

**Excluded as unrealistic (roadmap):** Chrome extensions (Chromium
fork), BitTorrent/magnet (heavy native lib), true proxy data
compression (server infra/cost), YouTube/DRM/protected-stream
downloading (Google policy — Phoenix excludes YouTube too), account
sync/passkeys.

## Architecture

```
app/src/main/java/com/xanforge/forgebrowser/
├── MainActivity.kt        Shell: tabs, home, menu, detection, ad-block
├── DownloadsActivity.kt   Downloads: speed/ETA, pause/resume/retry/play
├── StatusSaverActivity.kt WhatsApp .Statuses via SAF, preview/save/share
├── FilesActivity.kt       Scoped file manager (downloads + picked folder)
├── SettingsActivity.kt    All toggles (privacy, data saver, appearance)
├── HistoryActivity.kt     History + bookmarks (search/delete/clear)
├── ReaderActivity.kt      Clean reading view, font size
├── PlayerActivity.kt      Built-in video/audio player, fullscreen
├── DownloadService.kt     Foreground service + progress notification
├── FileShareProvider.kt   content:// sharing without AndroidX
├── Prefs.kt               Settings + private-file stores + theme
├── BrowserTab.kt          Tab model + address-bar resolution
├── DownloadEngine.kt      Android runner: HttpURLConnection + Range resume
└── core/                  Pure Kotlin, no Android imports, JVM-tested
    ├── DownloadTask.kt    Task model, state machine, resume policy
    ├── DownloadQueue.kt   Concurrency cap, Wi-Fi-only policy, dedupe
    ├── FileNames.kt       Sanitization, Content-Disposition, collisions
    ├── ProgressTracker.kt Rolling-window speed / ETA, formatting
    ├── MediaSniffer.kt    Media detection (CDN heuristics), ranking, headers
    ├── HlsPlaylist.kt     Open-HLS playlist parsing (encrypted = refused)
    ├── AdBlock.kt         Bundled ad/tracker host blocklist + allowlist
    ├── Stores.kt          History/bookmark/dial/session codecs + rules
    ├── AppSettingsModel.kt Settings model, search engines, themes
    ├── MediaFiles.kt      Status/file kinds, sorting, reader, RSS parse
    └── Monetization.kt    Free/Pro feature flags, ad-slot placeholders
```

The core is deliberately Android-free: the same download engine logic can
power a desktop build later, and every rule (state transitions, resume
decisions, filename safety, media ranking) is covered by unit tests that
run on a plain JVM.

## Scope

- [x] WebView browser shell: address/search bar, back/forward/reload
- [x] Basic tabs (open / switch / close, lazy WebViews)
- [x] Download interception for file links
- [x] App logo/icon (adaptive + legacy PNG mipmaps) + toolbar mark
- [x] Always-on video detection (network + DOM + og:video) with
      floating ⬇ download button and count badge
- [x] CDN heuristics: X, TikTok, Facebook, Instagram, YouTube
- [x] Session-header replay (Referer/User-Agent/cookies) on downloads
- [x] Open unencrypted HLS download (segments → one .ts file)
- [x] Download queue: max 2 concurrent, dedupe, Wi-Fi-only policy (core)
- [x] Pause / resume / cancel with partial-file Range resume
- [x] Downloads screen with per-task progress
- [x] Free/Pro feature flags + Forge Pro upsell (no payment flow yet)
- [x] 38 unit tests for the core, passing
- [x] First debug APK built + signature-verified

## Monetization

Forge Browser is built to be sellable, honestly: free tier for everyone,
a Pro tier (more concurrent downloads, quality picker, HLS, scheduling,
ad-free) behind feature flags, and ad-slot placeholders that stay off
until a real ad account exists. Routes ranked by speed to revenue —
white-label builds as a XanForge service, direct Pro licensing, then
Play Store free + ads + Pro IAP — are detailed in
[MONETIZATION.md](MONETIZATION.md), with the accounts/fees and Play
policy steps each route needs. Privacy draft: [PRIVACY.md](PRIVACY.md).
Store listing draft: [docs/store-listing.md](docs/store-listing.md).

## Roadmap

- [x] On-device test started (Infinix SMART 8; v0.2 from user feedback)
- [ ] Target SDK 36 + signed .aab for Play submission (keystore offline)
- [ ] Foreground download service + notifications (survive backgrounding)
- [ ] Persist queue/history/bookmarks across restarts
- [ ] Wi-Fi-only + data-saver settings UI, network-change auto-pause
- [ ] Live speed/ETA in the downloads list (tracker already in core)
- [ ] Quality picker UI for multi-format media (ranking exists in core)
- [ ] History, bookmarks, find-in-page, desktop mode toggle
- [ ] Designed UI (the MVP shell is programmatic and dependency-free)
- [ ] Desktop build reusing the pure-Kotlin core

## Building

Requirements: JDK 17, Android SDK (platform 34), Gradle 8.7.

```sh
# Unit tests for the core (no device needed)
./gradlew :app:testDebugUnitTest

# Debug APK
./gradlew :app:assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

Note: this scaffold ships `gradle/wrapper/gradle-wrapper.properties` but
not the wrapper JAR. Generate it once with a local Gradle
(`gradle wrapper --gradle-version 8.7`) or open the project in Android
Studio, which will do it for you. CI (`.github/workflows/ci.yml`) installs
Gradle itself, runs the unit tests, and builds a debug APK artifact.

## License

MIT — see [LICENSE](LICENSE). Copyright (c) 2026 Godbless Niboro (XanForge).
