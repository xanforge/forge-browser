package com.xanforge.forgebrowser.core

/**
 * Bundled ad/tracker host blocklist (Phoenix/Titanium-style ad blocking,
 * lightweight edition). Curated common ad, analytics and tracking hosts —
 * deliberately not a giant list, to keep the APK lean. Matching is by
 * host suffix: blocking "doubleclick.net" also blocks "ads.doubleclick.net".
 * A per-site allowlist (page host) disables blocking on that site.
 */
object AdBlock {

    val BLOCKED_HOSTS: Set<String> = setOf(
        // Google ads / analytics
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "googletagmanager.com", "google-analytics.com", "analytics.google.com",
        "adservice.google.com", "pagead2.googlesyndication.com",
        // Social trackers (NOT graph.facebook.com/connect.facebook.net:
        // blocking those hangs Facebook login + app-link flows)
        
        "analytics.twitter.com", "ads-twitter.com", "static.ads-twitter.com",
        "snap.licdn.com", "px.ads.linkedin.com", "analytics.tiktok.com",
        "business-api.tiktok.com",
        // Big ad networks
        "amazon-adsystem.com", "adsystem.amazon.com", "criteo.com",
        "criteo.net", "taboola.com", "outbrain.com", "mgid.com",
        "revcontent.com", "adroll.com", "adnxs.com", "adsrvr.org",
        "rubiconproject.com", "pubmatic.com", "openx.net", "casalemedia.com",
        "smartadserver.com", "adform.net", "bidswitch.net", "yieldmo.com",
        "sharethrough.com", "triplelift.com", "33across.com", "gumgum.com",
        "indexww.com", "lijit.com", "sovrn.com", "teads.tv", "spotxchange.com",
        "springserve.com", "innovid.com", "flashtalking.com", "serving-sys.com",
        "moatads.com", "adsafeprotected.com", "doubleverify.com",
        // Pop-under / push / aggressive networks common on download sites
        "popads.net", "popcash.net", "propellerads.com", "adsterra.com",
        "exoclick.com", "juicyads.com", "trafficjunky.net", "hilltopads.net",
        "clickadu.com", "pushground.com", "evadav.com", "richads.com",
        "galaksion.com", "onclickads.net", "ad-maven.com", "admaven.com",
        "zeropark.com", "trafficfactory.biz", "adnium.com",
        // Analytics / session recording / fingerprinting
        "hotjar.com", "fullstory.com", "clarity.ms", "mouseflow.com",
        "luckyorange.com", "crazyegg.com", "mixpanel.com", "amplitude.com",
        "segment.io", "segment.com", "heap.io", "heapanalytics.com",
        "quantserve.com", "scorecardresearch.com", "comscore.com",
        "nr-data.net", "newrelic.com", "sentry.io", "bugsnag.com",
        "optimizely.com", "visualwebsiteoptimizer.com", "abtasty.com",
        "kameleoon.com", "smartlook.com", "logrocket.com",
        // Mobile / in-app ad SDK endpoints seen on the web
        "applovin.com", "unityads.unity3d.com", "vungle.com", "inmobi.com",
        "chartboost.com", "adcolony.com", "mopub.com", "ironsrc.com",
        "supersonicads.com", "tapjoy.com", "fyber.com", "smaato.net",
        "startapp.com", "admob.com", "ads.admob.com",
        // Misc trackers (branch.io/app.link/adjust/appsflyer deliberately
        // NOT blocked: they power "open in app" deep links)
         "kochava.com",
        "singular.net", "tenjin.io", "yandexmetrica.com", "mc.yandex.ru",
        "counter.yadro.ru", "top-fwz1.mail.ru", "bat.bing.com",
        "clarity.microsoft.com", "ads.microsoft.com", "c.bing.com",
        "trk.pinterest.com", "ct.pinterest.com", "analytics.pinterest.com",
        "sc-static.net", "tr.snapchat.com", "ads.reddit.com",
        "pixel.reddit.com", "alb.reddit.com", "events.redditmedia.com",
        "ads.yahoo.com", "analytics.yahoo.com", "gemini.yahoo.com",
        "ads.nexage.com", "admarvel.com", "millennialmedia.com",
        "inmobi.net", "adsmobi.com", "buzzcity.com", "leadbolt.net",
        "airpush.com", "senddroid.com", "mobfox.com", "inner-active.com",
        "ads.mopub.com", "ads.pubmatic.com", "prebid.org", "amazonaws.com.ads",
        // Extra aggressive / pop / push networks (0.4.0)
        "adcash.com", "bidvertiser.com", "clicksor.com", "infolinks.com",
        "media.net", "yllix.com", "richpush.com", "propush.me",
        "onclickalgo.com", "adx1.com", "monetag.com", "a-ads.com",
        "coinzilla.com", "bitmedia.io", "adspyglass.com", "hilltopads.net",
        "clickadu.com", "adsterra.com", "exoclick.com", "trafficjunky.com",
        "juicyads.com", "popads.net", "popcash.net", "propellerads.com",
        "smartadserver.com", "adform.com", "criteo.com", "taboola.com",
    )

    /** Normalised host of a URL (lowercase, no port, no leading www.). */
    fun hostOf(url: String): String {
        var s = url.trim().lowercase()
        val schemeIdx = s.indexOf("://")
        if (schemeIdx >= 0) s = s.substring(schemeIdx + 3)
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        s = s.substringAfterLast('@')
        s = s.substringBefore(':')
        return s.removePrefix("www.")
    }

    /** True when [host] equals a blocked host or is a subdomain of one. */
    fun isBlockedHost(host: String): Boolean {
        val h = host.lowercase().removePrefix("www.")
        if (h.isBlank()) return false
        if (h in BLOCKED_HOSTS) return true
        var idx = h.indexOf('.')
        while (idx >= 0) {
            if (h.substring(idx + 1) in BLOCKED_HOSTS) return true
            idx = h.indexOf('.', idx + 1)
        }
        return false
    }

    /**
     * Decide whether a subresource request should be blocked.
     * Never blocks the main document itself, and never blocks anything
     * on an allowlisted page host.
     */
    fun shouldBlock(
        requestUrl: String,
        pageUrl: String?,
        enabled: Boolean,
        allowlist: Set<String>,
        isMainFrame: Boolean = false,
    ): Boolean {
        if (!enabled || isMainFrame) return false
        val pageHost = pageUrl?.let { hostOf(it) }.orEmpty()
        if (pageHost.isNotBlank() && isAllowlisted(pageHost, allowlist)) return false
        val reqHost = hostOf(requestUrl)
        if (reqHost.isBlank() || reqHost == pageHost) return false
        return isBlockedHost(reqHost)
    }

    fun isAllowlisted(host: String, allowlist: Set<String>): Boolean {
        val h = host.lowercase().removePrefix("www.")
        return allowlist.any { entry ->
            val e = entry.lowercase().removePrefix("www.")
            h == e || h.endsWith(".$e")
        }
    }
}
