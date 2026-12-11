# Forge Browser

An Android-first browser with a **built-in file/media downloader**, built by
[XanForge](https://github.com/xanforge) for phone users who pay for every
megabyte.

> **Status: MVP (v0.1.0), debug APK built.** The download/media core is
> real and unit-tested (26 tests, passing). A signed debug APK
> (713 KB, minSdk 26, targetSdk 34) has been built and verified with
> `apksigner`/`aapt2`; on-device testing is the immediate next step.
> Play Store submission still requires target SDK 36 and a signed .aab
> (see [MONETIZATION.md](MONETIZATION.md)).

## Why

For many Nigerian phone users, data is expensive and networks drop
mid-download. Browsers that restart a 200 MB download from zero after a
network hiccup waste real money. Forge Browser is built around that:

- **Pause / resume** with HTTP Range requests — a dropped network pauses
  the download; it resumes from the byte it reached, not from zero.
- **Wi-Fi-only policy** in the queue: downloads can wait for Wi-Fi instead
  of silently burning mobile data.
- **Media sniffer**: one tap lists video/audio/files the current page
  openly serves, so saving them does not need a separate downloader app.
- **No duplicate downloads**: tapping the same link twice reuses the
  existing task.
- **Safe filenames**: server-provided names are sanitized and collisions
  get `name (1).ext` instead of overwriting.

### Boundary

Forge Browser downloads media and files that a page **openly serves**
(direct file URLs in markup or page resources). It does **not** circumvent
DRM, paywalls, or streaming-service protection, and it is not a tool for
ripping protected streams. HLS (`.m3u8`) entries are detected and flagged
as streams; downloading them is a roadmap item and will only ever apply to
openly served, unprotected streams.

## Architecture

```
app/src/main/java/com/xanforge/forgebrowser/
├── MainActivity.kt        Browser shell: tabs, address/search, media button
├── DownloadsActivity.kt   Downloads list: progress, pause/resume/cancel
├── BrowserTab.kt          Tab model + address-bar resolution
├── DownloadEngine.kt      Android runner: HttpURLConnection + Range resume
└── core/                  Pure Kotlin, no Android imports, JVM-tested
    ├── DownloadTask.kt    Task model, state machine, resume policy
    ├── DownloadQueue.kt   Concurrency cap, Wi-Fi-only policy, dedupe
    ├── FileNames.kt       Sanitization, Content-Disposition, collisions
    ├── ProgressTracker.kt Rolling-window speed / ETA, formatting
    ├── MediaSniffer.kt    Media detection, classification, ranking
    └── Monetization.kt    Free/Pro feature flags, ad-slot placeholders
```

The core is deliberately Android-free: the same download engine logic can
power a desktop build later, and every rule (state transitions, resume
decisions, filename safety, media ranking) is covered by unit tests that
run on a plain JVM.

## MVP scope (this scaffold)

- [x] WebView browser shell: address/search bar, back/forward/reload
- [x] Basic tabs (open / switch / close, lazy WebViews)
- [x] Download interception for file links
- [x] Media sniffer button (🎬) listing page media by type
- [x] Download queue: max 2 concurrent, dedupe, Wi-Fi-only policy (core)
- [x] Pause / resume / cancel with partial-file Range resume
- [x] Downloads screen with per-task progress
- [x] Free/Pro feature flags + Forge Pro upsell (no payment flow yet)
- [x] 26 unit tests for the core, passing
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

- [ ] On-device test (Infinix SMART 8 class hardware)
- [ ] Target SDK 36 + signed .aab for Play submission (keystore offline)
- [ ] Foreground download service + notifications (survive backgrounding)
- [ ] Persist queue/history/bookmarks across restarts
- [ ] Wi-Fi-only + data-saver settings UI, network-change auto-pause
- [ ] Live speed/ETA in the downloads list (tracker already in core)
- [ ] Quality picker for multi-format media, HLS segment downloading
      (openly served streams only)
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
