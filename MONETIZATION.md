# Monetizing Forge Browser

Honest routes, ranked by how soon they can realistically pay. **No route
below is income until the accounts, fees, and policy steps listed are
done.** Nothing in the app currently charges money or shows ads: the
Free/Pro flags (`core/Monetization.kt`) and ad-slot placeholders are
architecture only.

## What exists in code today

- `MonetizationConfig` — Free tier by default (browsing, video download
  button, status saver, ad-block, reader mode, 2 concurrent downloads,
  pause/resume). Pro gates unchanged: up to 8 concurrent downloads,
  media quality picker, HLS downloads, Wi-Fi/off-peak scheduling,
  ad-free. The Phoenix/Titanium merge (0.2.0) and Chrome-parity pack (0.3.0) are all free-tier
  value; ad slots remain off with no AdMob SDK or unit IDs.
- A "⭐ Forge Pro" upsell dialog listing benefits with a placeholder
  price (₦1,500 one-time) and a waitlist button. **No payment flow.**
- `AdSlotConfig` placeholders (Downloads screen, new-tab page), **off by
  default, no ad SDK, no ad unit IDs**. An enabled slot without a real
  unit ID is rejected in code, so fake IDs can't ship by accident.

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
- [ ] AdMob — free account, payments profile, `app-ads.txt` hosting
- [ ] Privacy policy hosted at a public URL
- [ ] Release signing keystore generated, backed up offline, never in git
- [ ] Target SDK bumped to 36, signed .aab built and tested
- [ ] (Direct sales) license/unlock mechanism + support channel
