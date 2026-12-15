# Forge Browser — Privacy Policy (draft)

_Last updated: 15 December 2026. Hosted at
https://xanforge.vercel.app/privacy.html — keep this file, that page
and the future Play Data Safety form in sync with actual behavior._

## What Forge Browser collects

**We operate no servers and collect nothing ourselves.** There are no
accounts and no analytics. Since v0.3.1 the free tier shows ads via
**Google AdMob** (Google Mobile Ads SDK), described below. Forge Pro
shows no ads.

## Advertising (free tier, Google AdMob)

- Ads are served by Google. To serve and measure ads, Google may
  collect your **advertising ID (AD_ID)**, IP address, device/app
  information, and ad-interaction data, under
  [Google's Privacy Policy](https://policies.google.com/privacy) and
  the AdMob partner terms. We do not receive your personal data from
  Google; we see aggregated ad performance reports.
- **Consent (UMP):** on first launch the app requests consent info
  via Google's User Messaging Platform and shows a consent form where
  required (e.g. EEA/UK). Ads only load if consent allows ad requests.
  Where required, you can change your choice anytime in
  Settings → Ad privacy options.
- **Advertising ID:** you can reset it or opt out of ads
  personalisation in Android Settings → Privacy → Ads. The app
  declares the `com.google.android.gms.permission.AD_ID` permission
  for this.
- **Placements:** banner on the home/downloads screens, an occasional
  interstitial after a download completes, and opt-in rewarded ads:
  free users may watch 3 rewarded ads to unlock the download button
  for 24 hours. Rewarded ads only play when you tap to watch.
- **Debug/test builds** use Google test ads, which collect no
  production ad data.

## What stays on your device

- Browsing history, bookmarks, speed-dial shortcuts, open tabs, and
  settings are stored only on your phone (app-private files / WebView
  data) and never leave it. Incognito tabs write no history or session.
- Files you download and statuses you save are stored in the app's
  `Downloads/ForgeBrowser` folder, under your control.
- **WhatsApp Status Saver / file manager:** Forge only accesses a
  folder you explicitly pick with Android's folder picker (e.g.
  WhatsApp's `.Statuses` folder). It reads statuses you have already
  viewed so you can save copies; nothing is uploaded anywhere. You can
  revoke the folder access in Android settings at any time.
- Home-page headlines are fetched from public RSS feeds (BBC,
  Al Jazeera, Nigerian outlets and others listed in the app)
  and cached on-device; no personal data is sent with those requests
  beyond a normal web request.
- Reading list, recently-closed tabs, per-site settings, and pages
  you save offline are also stored only on your phone.
- **Search suggestions:** if enabled, text you type in the address bar
  is sent to your chosen search engine to fetch suggestions (as in
  Chrome). Turn it off in Settings → Search suggestions; local
  history/bookmark suggestions never leave the device.
- **Passwords:** Forge stores no passwords or credentials. Android
  Autofill is enabled so your own password manager can fill logins.
- Clearing the app's data or uninstalling removes this local data.

## Network access

Forge Browser connects to the websites you visit and to the file/media
URLs you choose to download, exactly as any browser does. Those websites
see your IP address and whatever you send them, under their own privacy
policies. We operate no servers in between.

## Permissions

- **Internet / network state** — to load pages, download files,
  respect Wi-Fi-only download settings, and load ads (free tier).
- **Advertising ID (AD_ID)** — used by Google AdMob to serve/measure
  ads on the free tier; resettable/opt-out in Android settings.
- **Notifications / foreground service** — shows your download
  progress with pause/cancel while downloads run in the background.
- **Media/file access (only if you grant it)** — the file manager
  can scan your phone's media by category after you grant Android
  media permission; the Status Saver uses folders you pick (SAF).
  Nothing is uploaded.

## Future changes

If a future version adds analytics, accounts, or payments, this
policy will be updated **before** that version ships, describing
what is collected, why, and how to opt out where applicable.

## Contact

Questions about this policy: XanForge (Blxkhearted Xvn) via the
[Forge Browser GitHub repository](https://github.com/xanforge/forge-browser).
