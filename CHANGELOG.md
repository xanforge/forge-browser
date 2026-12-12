# Changelog

## 0.3.0 — 2026-12-12
"Chrome features" pack (final touch before AdMob integration).

- **Omnibox**: history/bookmark/speed-dial suggestions ranked
  Chrome-style + live search-engine suggestions (toggleable), lock
  icon (🔒/⚠/⛔) with site-info dialog, localhost/IP/port handling,
  voice search (🎤, speech-recognizer intent).
- **Tabs**: duplicate, close-all, recently-closed restore (persisted),
  named tab groups, tab count.
- **Reading list / offline**: Save for later + reading list
  (open/mark-read/remove), save page offline as .mht and reopen
  offline, print / save as PDF (PrintManager).
- **Share tools**: share via QR code (own QR encoder, byte mode EC-M
  v1–10, generated on-device — verified scannable), page screenshot
  (save + share), favicon home-screen shortcuts.
- **Site settings**: per-host JavaScript/cookies/images/pop-ups/
  desktop overrides persisted; clear browsing data with time ranges
  (last hour / 24 hours / all time).
- **Safety**: on-device deceptive-URL heuristics (@-trick, punycode,
  raw-IP hosts, brand-on-wrong-domain incl. Nigerian banks/fintechs,
  harvest wording) with warning interstitial. Heuristic only — not
  Google Safe Browsing, labelled as such.
- **Media/downloads**: picture-in-picture, download-now vs
  later-on-Wi-Fi choice in the media picker wired to the queue policy.
- **Default browser**: RoleManager BROWSER request (API 29+,
  settings fallback), VIEW/BROWSABLE + SEND share-target intents.
- **Accessibility/polish**: force-dark web contents, zoom-controls
  setting, text-selection Search/Translate/Share actions.
- **Passwords**: no vault built (security-sensitive); Android Autofill
  enabled for password managers, documented as roadmap.
- 70 unit tests passing (16 new). APK ~918 KB, still no ad SDK/IDs.

## 0.2.0 — 2026-12-12
From first on-device feedback ("no logo; download button whenever
there's a video — X, YouTube, TikTok, Facebook, other websites").

- **Logo/icon**: forge flame + F lettermark — adaptive icon, round
  icon, legacy PNG mipmaps (mdpi–xxxhdpi), toolbar mark, 512px store
  asset in `docs/ic_launcher_512.png`.
- **Floating download button**: orange ⬇ button appears automatically
  whenever playable media is detected, with a count badge; tap to pick
  quality/item and download. Hides when the page has no media.
- **Always-on detection, three layers**: (a) network interception of
  media requests incl. extensionless CDN URLs (video.twimg.com,
  tiktokcdn, fbcdn/cdninstagram, googlevideo) with platform + quality
  heuristics; (b) DOM scanner for `<video>`/`<audio>`/`<source>` and
  `og:video` meta with MutationObserver + periodic rescan for feeds;
  (c) HTML sniffer. Segments, thumbnails, tracking pixels filtered;
  duplicates (incl. volatile range params) collapsed; best quality
  ranked first.
- **Session-header replay**: downloads send the page Referer,
  User-Agent, and WebView cookies so CDN links keep working.
- **Open HLS downloading**: unencrypted `.m3u8` (master → best variant)
  downloads segments into one `.ts` file. Encrypted HLS and DASH are
  detected and labelled, never decrypted.
- **Honest limits in UI**: YouTube/protected streams carry per-item
  warnings; nothing fakes success.
- 38 unit tests passing (12 new: CDN detection, noise filtering,
  ranking/dedupe, headers, HLS parsing).

### Phoenix + Titanium feature merge (same 0.2.0 build)
User direction: "Combine all features from both but make it something
that we can realistically do."

Phoenix side:
- **WhatsApp Status Saver**: SAF folder picker for `.Statuses`
  (WhatsApp + Business paths guided), persisted folder-only access,
  preview, save copies to Downloads/ForgeBrowser, share.
- **File manager**: downloads + user-picked folder, sort
  (newest/oldest/name/size), open/share/rename/delete.
- **Ad blocker**: bundled curated ad/tracker host blocklist,
  per-site allowlist, blocked counter (page + total).
- **Data saver / lite mode**: block images, stop autoplay/preload,
  JS toggle, text zoom. Honest label — no fake proxy-compression claims.
- **Incognito tabs**: no history/session, distinct tint, cookies/site
  data cleared when the last incognito tab closes (WebView cookies are
  global; stated in-app).
- **Built-in player**: downloaded/status video+audio, seek ±10s,
  fullscreen landscape.
- **Home page**: speed-dial shortcuts (add/remove), search, bookmarks
  row, quick actions, cached RSS headlines (BBC/Al Jazeera, offline-safe).
- **Desktop mode** toggle, **search engines** (DuckDuckGo/Google/Bing/
  Yandex/Brave), **dark/light themes**.

Titanium side (built-in equivalents — Chrome extensions need a
Chromium fork and are roadmap, not faked):
- Privacy controls: clear history/cache/cookies, cookie toggle,
  pop-up blocker, Do Not Track.
- External download-manager handoff setting.
- Reader mode with font-size controls; find in page; share/copy link;
  home-screen shortcut; page translate; full Settings screen.

Core completeness:
- Persistent history + bookmarks (search, delete, clear), tab
  switcher + session restore, downloads screen with live speed/ETA
  and play/open/share/retry, **foreground download service** with
  progress notification (pause/cancel), long-press link/image menu,
  error page with retry, SSL warning dialog (never silently proceeds).
- 54 unit tests passing (16 new: ad-block, stores, settings,
  status filtering, reader, RSS). Debug APK ~898 KB.

## 0.1.0 — 2026-12-12
- MVP: WebView shell, tabs, download queue with pause/resume,
  media-sniffer button, Free/Pro monetization layer, CI + debug APK.
