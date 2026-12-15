# Changelog

## 0.4.0 — 2026-12-15
Download resilience for flaky mobile data.

- **Auto-retry downloads**: network drops, timeouts, HTTP
  408/429/5xx and truncated transfers requeue automatically
  (up to 3 retries, 5s/15s/45s backoff) and resume from the
  partial file with HTTP Range — no starting over on metered
  data. Permanent failures (404/403/410, encrypted HLS) fail
  immediately. Manual Retry resets the auto-retry budget.
- **Integrity check**: a stream that ends before the promised
  total size is no longer marked Completed; it is treated as
  incomplete and auto-retried/resumed.
- **Ad/tracker blocklist expanded** with more pop/push and
  aggressive ad networks common on download sites.
- Ads gate unchanged (3 rewarded ads = 24-hour download pass;
  debug = Google test ads).
- **Monetization hardening**: ad IDs centralised in `AdIds` (Gradle
  parses the app IDs from it; publisher/app-ads.txt match is
  unit-tested); UMP consent revocation drops preloaded ads at once
  and the unlock sheet explains consent-blocked ads instead of
  looping on no-fill; rewarded credit applies on dismiss (no dialog
  stacking under the ad); interstitial cap consumed only by ads
  that showed; no-fill preloads retry after 60s. Forge Pro upsell
  is honestly "coming soon, not on sale" with on-device-only
  interest saving. Landing-page APK is now a release-config build
  (real ad units) instead of a debug/test-ads build.

## 0.3.8 — 2026-12-12
Download links stay in Forge (Chrome escape fix).

- **Download interception**: tapping a file link (APK/ZIP/PDF/
  archives/docs/ebooks) now downloads inside Forge instead of
  navigating out. Explicit `a[download]` and blob:/data: download
  buttons are intercepted in-page and saved to Forge downloads
  (blob files up to 64 MB).
- **No silent Chrome handoff**: intent:// links naming Chrome or
  another browser package, web-scheme intents, and googlechrome://
  links load/download their target in Forge. Genuine app intents
  (WhatsApp, tel:, mailto:) still hand off. Leaving Forge for
  another browser only happens when the user explicitly picks
  "Open in other browser" or enables an external download manager.
- 131 unit tests passing. Ads gate unchanged.

## 0.3.7 — 2026-12-12
Premium UI/UX + Status Saver auto-locate.

- **Status Saver auto-locate**: Forge finds the hidden .Statuses
  folder itself — direct scan of WhatsApp / WhatsApp Business /
  legacy paths first, then the folder picker opens pre-opened at
  the right folder (just tap "Use this folder" → Allow).
  Picking a parent folder (WhatsApp/Media) also works: Forge
  descends and finds .Statuses. Folders are remembered; WhatsApp
  + Business merge into one grid.
- **Status grid**: 3-column thumbnail grid (photos + video
  frames), All/Photos/Videos filter chips, saved badge,
  tap to preview, long-press to save, auto-refresh on return.
- **Premium UI**: deeper charcoal + ember-tinted gradient
  backgrounds, glass toolbar/bottom bar, layered gradient
  cards with soft shadows, 3-stop ember gradient, selected
  bottom-nav pill, feed-tab pills, gradient Me profile card,
  icon badges in Tools, haptic ticks, springier motion.
- **Premium pack**: personalized greeting + smart subtitle,
  skeleton shimmer, smart Download Hub (stats, pause/resume all,
  clear done; resume + speed/ETA kept), data-saver meter
  (labelled estimate), privacy shield score with tips, one-tap
  cache clean (history/cookies untouched), offline reading,
  edge-swipe gesture nav (back/forward), dynamic Auto day/night
  theme, haptics + spring animations throughout.
- **Smart tools**: on-device extractive Smart summary (no cloud
  AI), translate link, QR share, PIN app lock (salted hash only),
  tab carousel cards, split tabs side-by-side, picture-in-picture,
  reader sepia/light/dark + font size, adblock stats, incognito
  toggle, home-screen widget (Search/Status/Downloads/Incognito),
  voice search, screenshot + annotate (draw/undo/save/share),
  PDF print, unit/currency converter (user-entered rate),
  football RSS in feed, novel reader (paste text), background
  music player service, manual clipboard saves, per-site visit
  stats with estimated data (Android exposes no exact per-site
  data/battery, so Forge does not fake it).
- **Local tools**: price tracker list, job-alerts RSS, crypto &
  forex widget (public price APIs, labelled sources), expense
  tracker, habit streaks, accent themes (Ember/Ocean/Forest/
  Royal/Mono), honest Share Forge invite (no referral rewards
  program exists). Cloud sync, extensions and AI chat are listed
  as honest "coming soon" — no fake functionality.
- 126 unit tests passing. Ads gate unchanged (3 rewarded ads =
  24-hour download pass; debug = Google test ads).

## 0.3.6 — 2026-12-12
Phone file manager + junk clean.

- **File/media access**: Files page asks Android for photos,
  videos and music access (granular on Android 13+, legacy read
  capped at Android 12). No access = designed prompt, no scan.
- **Phone scan** via MediaStore (up to 20,000 files, background
  thread) + Forge downloads folder.
- **Categories with counts + sizes**: Photos, Videos, Music,
  Documents, Downloads, Apps (APKs), Zips, WhatsApp, Instagram,
  Other. App folders win, so WhatsApp/Instagram media counts
  under its app. Tap a category for its file picker.
- **Clean junk list**: Forge cache, large files (50 MB+), large
  videos (20 MB+), old downloads (90+ days), possible duplicates
  (extras only), tiny files — each with count + size.
- **Picker**: tick files (tick/untick all), live total to free,
  confirm dialog, then delete. Android 11+ uses the system
  delete confirmation for other apps' media. Nothing deletes
  unticked or unconfirmed.
- Original Forge downloads + SAF picked folder, sort/open/
  share/rename/delete kept.
- 111 unit tests passing. Ads gate unchanged.

## 0.3.5 — 2026-12-12
Phoenix-clean layout (reference-matched, no betting tiles).

- **Home**: slim greeting header under the top rounded search pill
  with tab-count badge; 5-column round icon tiles with labels
  (DuckDuckGo, Google, YouTube, X, Facebook, TikTok, Instagram,
  WhatsApp, Wikipedia, BBC News + Add — no betting tiles).
- **Feed tabs**: For you / Short video / Football / Novel /
  Politics underline selector; Football/Politics/Novel filter the
  real news feed by topic, Short video shows videos only.
- **Cards**: 2-column short-video grid; news list with thumbnail
  on the right; clean spacing throughout.
- **Bottom nav**: Home · Tools · Tabs (count) · Me · Menu.
  Visible in-app Back stays in the top bar.
- **Tools page**: grouped cards — Status Saver / Downloads /
  File manager / Music / Bookmarks / Reading list grid with
  counts, Junk clean list (cache/history/cookies/download
  history → clear-data picker), Protection group.
- **Me page**: anonymous profile card with pass/Pro status,
  Favourites/History/Downloads/Reading list, My news/Football/
  Novels/Music, grouped Settings cards.
- 108 unit tests passing. Ads gate / features unchanged.

## 0.3.4 — 2026-12-12
UI refresh (no feature or ads-gate changes).

- **Modern home**: hero card with time-aware greeting, brand mark,
  pill search and a download-pass status chip (tap to start the
  3-ads unlock when locked); section headers with pill actions.
- **Quick-access tiles** are now rounded cards with ripple + press
  scale, recognisable brand logos kept, plus an ember "Add" tile;
  bookmarks are chips; quick actions are three equal cards.
- **Omnibox pill**: raised rounded address bar with ember focus
  ring, lock/site-info and voice inside; slim ember progress bar;
  designed suggestions surface.
- **Bottom bar** (thumb reach): Back · Forward · Home (ember) ·
  Tabs with count · Menu. Top bar keeps logo, omnibox, downloads.
- **Dark/light polish**: warm layered surfaces, hairline strokes,
  ember gradient (hero accents, FAB, primary buttons), correct
  status/nav bar colours and light-status-bar icons in light theme,
  incognito purple chrome kept.
- **Motion**: staggered fade-and-rise home sections, press-scale on
  tiles/cards/buttons, download FAB pop-in. Short and capped —
  no infinite animations, low-RAM friendly.
- **Empty states + skeletons**: designed cards for bookmarks,
  shortcuts, news/videos (with retry), downloads, history, files
  and status saver; skeleton cards while feeds first load.
- News rows and short-video cards are rounded pressable cards with
  clipped thumbnails and a pill play badge.
- **Visible in-app Back**: ember circular ‹ button in the top bar
  (plus Back in the bottom bar) — never rely on the phone button;
  dims on home, forward dims when there's nowhere to go.
- **Loading split fixed**: a full-area themed loading overlay
  (logo, spinner, host name) covers the whole content area until
  first paint; WebView/container backgrounds match the theme (no
  white flash) and the progress bar reserves its space, so the
  screen no longer splits dark-top/blank-bottom while loading.
- **Clear demarcation**: section headers are ember-ticked bands
  with hairline strokes, dividers separate toolbar/content/bottom
  bar, Settings sections use the same bands.
- **Clear browsing data picker**: tick exactly what to clear —
  history, cookies & site data, cache, download history (files
  kept), bookmarks, reading list & saved pages, site settings,
  suggestions — with time range and a live summary. Only the safe
  three (history/cookies/cache) start ticked; nothing unticked is
  touched. Same picker in menu and Settings.
- Design tokens centralised in `core/UiDesign` (JVM-tested);
  107 unit tests passing. AdMob IDs / 3-ads gate unchanged.

## 0.3.3 — 2026-12-12
Retest: **every** quick-access tile still stopped the app (not just X),
and tiles showed plain orange letters instead of app logos.

- **Common navigation path hardened**: tile/bookmark/headline clicks
  and page loads now catch `Throwable` (not just `Exception` — OOM
  and other Errors slipped past v0.3.2), recover to home, and offer
  "Open in other browser" if the phone's WebView itself is broken.
  WebViewClient callbacks (page started/finished, URL override,
  request intercept) are individually guarded — an exception in any
  of them crashed every site. Home banner AdView is paused/detached
  on navigation and destroyed 2 s later instead of synchronously
  inside the tile click. Page load is posted until the WebView is
  attached. History writes moved off the UI thread; ad-block count
  is an atomic counter (no settings copy/lock per subresource).
- **Heavy sites (`core/HeavySite`)**: X/Twitter, Facebook, Instagram,
  TikTok, YouTube, Reddit, LinkedIn, WhatsApp Web etc. defer Forge
  injection 4 s until the page settles, media scanner drops its
  MutationObserver (15 s interval, 30 cap), and the mobile
  user-agent is forced even in desktop mode (desktop X bundle OOMs
  low-RAM phones). Renderer priority policy set; background
  WebViews trimmed on low memory; `largeHeap` enabled.
- **Crash log**: uncaught exceptions + recovered failures recorded
  on-device, viewable/copyable in Settings > Diagnostics, so the
  next force-stop is diagnosable. Never uploaded.
- **Quick-access logos**: tiles now draw recognisable brand marks
  in code (X, Facebook, YouTube, TikTok, Instagram, WhatsApp,
  Google, DuckDuckGo, Wikipedia, BBC, Telegram, Reddit, LinkedIn,
  Spotify, Netflix, GitHub, Amazon) with brand colours; unknown
  sites get a stable coloured letter tile. Instagram + WhatsApp
  added to default tiles. No downloaded trademark assets.
- **Real news feed**: home News section fetches public RSS
  (Punch, Vanguard, Premium Times, Daily Post, TechCabal, BBC
  Africa, Al Jazeera) with thumbnails, source + relative time,
  cached for offline, auto-refresh when stale (>30 min) plus a
  Refresh button. No placeholder headlines: failures show cached
  items with their age, or an honest error + Retry.
- **Short videos**: Phoenix-style horizontal video cards from
  legitimate public feeds (YouTube channel RSS for BBC News/TED/
  NASA + Vimeo Staff Picks) with thumbnails, play badge, duration
  when the feed provides it, source + age; tap opens the watch
  page in a tab. Same cache/refresh/error behaviour. Nothing
  scraped; no protected streams downloaded.
- 100 unit tests passing (11 new). AdMob IDs / 3-ads gate unchanged.

## 0.3.2 — 2026-12-12
Crash/freeze fix from first device test ("browser stops when I click
an app/site option"; "clicked the X option and the app force stopped").

- **URL routing (`core/UrlRouter`)**: normal links load in-tab;
  tel/sms/mailto/geo/market/whatsapp/telegram etc. hand off to apps;
  `intent://` "open in app" links are parsed with their
  `S.browser_fallback_url` (app missing → web fallback, never silent);
  unknown schemes show a notice instead of swallowing the tap.
  Subframe app-scheme loads ignored (ad/redirect noise).
- **Renderer crash recovery**: `onRenderProcessGone` — heavy pages
  (X) killing the renderer on low-RAM phones no longer force-stop
  the whole app; tab recovers to home with a toast.
- **Media scanner throttled/capped/deduped** (800 ms debounce, 60
  URLs, no performance-entry dump): the old mutation-storm scanner
  froze X/Facebook. Media merge is now thread-safe.
- **Ad-block**: no per-request SharedPreferences writes on the
  intercept thread; login/app-link infra hosts unblocked
  (graph.facebook.com, connect.facebook.net, branch.io, app.link,
  adjust, appsflyer) which hung "continue with / open in app" flows.
- **Missing WebChromeClient handlers added**: JS alert/confirm/
  prompt, file chooser (uploads), geolocation + permission prompts,
  HTTP auth — pages using them previously hung or did nothing.
- **Pop-ups**: `onCreateWindow` with no transport returns false
  instead of stranding a blank tab. Shortcut/bookmark/headline
  clicks are defensive (try/catch + routing, never crash).
- 89 unit tests passing (11 new URL-routing tests). AdMob IDs and
  the 3-ads download gate unchanged.

## 0.3.1 — 2026-12-12
AdMob integration (account approved + identity verified).

- **Google Mobile Ads SDK 23.6.0 + UMP consent 3.1.0**: consent info
  requested on launch, form shown if required, ads initialise/load
  only when `canRequestAds()`. Privacy-options entry in Settings when
  required. `AD_ID` permission declared.
- **Rewarded download gate (user-directed model)**: free users watch
  **3 rewarded ads** to unlock the download button for **24 hours**
  (progress 0/3 → 3/3 in the unlock sheet, pass expiry shown on home
  + Settings, counter/pass persisted). Only completed ads count —
  closing early earns no credit; no-fill/offline shows an honest
  retry and never permanently bricks downloads. Pro bypasses entirely.
- **Banner**: adaptive, home + downloads screens only — never over
  browsing content or the download FAB. Free tier + consent only.
- **Interstitial**: after a download completes, frequency-capped
  (max 4/day, 30 min apart, 2-min quiet period after a rewarded
  unlock, never on app open, never for Pro).
- **Test vs real ads**: debug builds use Google TEST app ID + test
  units; release uses the real AdMob app/units. Never test with real
  units (invalid-traffic risk).
- `docs/app-ads.txt` prepared (hosting instructions in
  MONETIZATION.md). PRIVACY.md updated for ads/AD_ID/consent.
- 78 unit tests passing (8 new: counter/pass expiry/Pro bypass/
  early-close-no-credit/caps/test-vs-real IDs). APK 5.5 MB (was 918 KB) with the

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
