# Monetizing Forge Browser

Honest routes, ranked by how soon they can realistically pay. **No route
below is income until the accounts, fees, and policy steps listed are
done.** As of v0.3.1 ads are integrated (below); nothing charges money
yet (no payment flow).

## What exists in code today

- `MonetizationConfig` — Free tier by default (browsing, status saver,
  ad-block, reader mode, 2 concurrent downloads, pause/resume). Pro
  gates: download button always unlocked, up to 8 concurrent
  downloads, media quality picker, HLS downloads, Wi-Fi/off-peak
  scheduling, ad-free.
- A "⭐ Forge Pro" upsell dialog (`core/ProOffer`) listing benefits
  with a placeholder price (₦1,500 one-time). **No payment flow and
  Pro is not on sale**; "I'm interested" only saves a flag on the
  user's own phone (no email/account/payment collected) — the dialog
  and Settings say so explicitly.
- **AdMob integrated (v0.3.1)**: Google Mobile Ads 23.6.0 + UMP
  consent 3.1.0. AdMob account approved + identity verified
  (publisher `pub-3099958969351774`). App + banner/interstitial/
  rewarded units created; IDs live in `core/AdPolicy.kt` (`AdIds`).
  **Debug builds use Google TEST app ID + test units; release uses
  the real units** (manifest placeholder + `BuildConfig.DEBUG`).
  Never serve/click real ads in testing — invalid traffic can get
  the account limited or banned.
- **Rewarded download gate (user-directed, 2026-12-12)**: free users
  watch **3 rewarded ads** to unlock the download button for
  **24 hours** (0/3 → 3/3 progress, only completed ads count,
  counter/pass persisted, expiry shown on home + Settings).
  No-fill/offline = honest retry, progress saved, downloads never
  permanently bricked by ad failure. Pro bypasses entirely.
  ⚠️ Policy caution: rewarded ads must remain clearly opt-in with the
  reward stated up front (the unlock sheet does this, never
  auto-plays). Gating a core feature behind 3 rewarded ads is
  aggressive; AdMob/Play review may push back — be ready to soften
  (1 ad, longer pass, or pass-per-download) if review objects.
- **Banner**: adaptive, home + downloads only, never over browsing
  content or the download FAB. **Interstitial**: after a download
  completes, capped (4/day, 30 min apart, 2-min quiet after rewarded
  unlock, never on app open). Pro: no banner/interstitial.
- **`app-ads.txt`**: `google.com, pub-3099958969351774, DIRECT,
  f08c47fec0942fa0` — **live and verified 2026-12-15** at both
  https://xanforge.vercel.app/app-ads.txt and
  https://xanforge.github.io/app-ads.txt (source: `docs/app-ads.txt`
  here + website root; `AdIds.APP_ADS_TXT_LINE` is unit-tested to
  match the publisher). The Play listing's developer-website domain
  must be one of these roots for AdMob app review to pick it up.
- **Direct-distribution APK (landing page)**: the downloadable APK
  must be a **release-config build** (`BuildConfig.DEBUG=false`, real
  AdMob app ID/units) or every ad it serves is a Google test ad
  earning ₦0 — the v0.3.8 landing APK was a debug build and earned
  nothing. It is signed with the existing debug key so it updates in
  place over earlier direct installs; that key is **not** a Play
  upload key. Never click your own live ads (invalid traffic).
  Real ads still need AdMob app review/approval to fill reliably;
  no-fill shows the honest retry sheet and never bricks downloads.
- **Consent correctness**: ads load only when UMP `canRequestAds()`;
  revoking in Settings → Ad privacy options immediately drops
  preloaded ads; the unlock sheet explains when consent (not no-fill)
  is why ads can't load. Rewarded credit fires on dismiss, only from
  the reward-earned callback; the interstitial daily cap is consumed
  only by an ad that actually showed; no-fill preloads retry once
  after 60s.

## Routes, ranked

### 1. White-label / custom browser builds as a XanForge service (fastest money)

Sell the capability, not the app: businesses, schools, media houses, and
creators who want a branded browser/downloader for their audience pay for
a custom build. No Play Console fee, no ad account, no store review —
just a client, a deposit, and delivery. This is the same freelance motion
as the Telegram/WhatsApp bots, with Forge Browser as the proof piece.
Indicative pricing: ₦150k–₦500k+ per custom build depending on branding
and features, 50% deposit first. (Indicative only — price per client.)

### 2. Direct APK sales / Pro licensing outside Play

Sell Pro as a license key / unlock code, distributed via WhatsApp and
social proof (status posts, demo videos), paid by bank transfer. Works
before any store account exists. Indicative: ₦1,000–₦2,500 one-time Pro
unlock for Nigerian users; keep the free tier genuinely useful so word
of mouth does the marketing. Needs: a license-check mechanism (not built
yet), a support channel, and care with piracy expectations — sell
convenience and updates, not unbreakable DRM.

### 3. Play Store: free + ads + Pro in-app purchase (slowest, most scalable)

The long game. Requirements before a naira can be earned this way:

- **Google Play Console account: $25 one-time** registration fee, plus
  identity verification. Personal accounts also face closed-testing
  requirements before production release.
- **Target API 36 (Android 16) and upload a signed .aab** (not APK) —
  Play requires new apps to target API 36 from 31 Aug 2026. The current
  scaffold targets SDK 34 for phone testing; bumping compile/target SDK
  to 36 (with a newer Android Gradle Plugin) and producing a signed
  release AAB is a required pre-submission step. **Never commit the
  signing keystore or its passwords to this repo** — store them offline
  with backups; losing the upload key is recoverable via Play support,
  losing it carelessly is still a bad week.
- **AdMob account** (free) for ads: create the app there, get real ad
  unit IDs, integrate the SDK, publish `app-ads.txt`, complete the
  payments profile (Nigeria is a supported payment country; bank details
  and tax info required before payout; minimum payout thresholds apply).
- **Privacy policy URL + Play Data Safety form** — see `PRIVACY.md`
  draft; it must be hosted at a public URL before submission.
- **Play Billing** for the Pro IAP, with a payments profile and tax
  forms; Google takes a service fee on IAP revenue.

### 4. Open-core GitHub as portfolio proof

The public repo itself is marketing: it proves Android/Kotlin/download-
engine skill to freelance clients and remote employers while routes 1–2
mature. Keep the core open; keep any future license server / Pro-only
modules private if route 2/3 takes off.

## Play policy cautions (downloader apps get scrutiny)

- **Never market it as a way to download copyrighted content** — no
  "download YouTube/Netflix/Spotify" claims in the listing, screenshots,
  or ads. Position it as a browser with a download manager for files and
  media a page openly serves. The code already refuses DRM/paywall
  circumvention; keep the marketing equally clean.
- **Privacy policy + Data Safety must match reality.** The MVP collects
  nothing (see `PRIVACY.md`). Adding ads or analytics changes that —
  update both documents and the Data Safety form in the same release.
- **Permissions:** only request what features need, with in-app rationale.
  Foreground-service and notification permissions are declared for the
  download roadmap; Play will ask for a foreground-service declaration.
- **Ads policy:** no accidental-click layouts, no ads imitating system
  UI, clear separation from download buttons — especially important in a
  downloader, where fake "Download" ads are a known rejection/ban risk.

## Pricing ideas (Nigeria-realistic, indicative)

- Pro unlock: **₦1,000–₦2,500 one-time** (direct) or the Play local-price
  equivalent. One-time beats subscription for this audience.
- White-label build: **₦150k–₦500k+**, 50% deposit.
- Ads: treat as supplementary; Nigerian eCPMs are low, so ads alone
  will not fund development — Pro and services carry the model.

## Accounts/fees checklist before revenue

- [ ] Play Console — $25 one-time + identity verification
- [x] AdMob — account approved + identity verified, app/units created, SDK integrated
- [x] `app-ads.txt` hosted at xanforge.vercel.app + xanforge.github.io roots (verified 2026-12-15)
- [ ] Play listing with developer website = one of those domains (ads serve reliably after AdMob app review)
- [x] Privacy policy hosted at https://xanforge.vercel.app/privacy.html
- [ ] Play upload keystore generated, backed up offline, never in git (direct APK currently debug-key signed for in-place updates)
- [ ] Target SDK bumped to 36, signed .aab built and tested
- [ ] (Direct sales) license/unlock mechanism + support channel
