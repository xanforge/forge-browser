package com.xanforge.forgebrowser.core

/**
 * Monetization feature flags: Free vs Pro tiers and ad-slot config.
 *
 * v0.3.1: Google Mobile Ads SDK integrated (AdMob app + banner /
 * interstitial / rewarded units; see core/AdPolicy.kt for IDs, the
 * 3-rewarded-ads download pass, and frequency caps). Debug builds use
 * Google TEST ad units; release uses the real units. No payment flow
 * yet — Pro is an entitlement flag (future Play Billing / license).
 * See MONETIZATION.md.
 */
enum class Tier { FREE, PRO }

enum class ProFeature {
    /** More than [MonetizationConfig.FREE_MAX_CONCURRENT] downloads at once. */
    UNLIMITED_CONCURRENT_DOWNLOADS,

    /** Choose video/audio quality before downloading. */
    MEDIA_QUALITY_PICKER,

    /** Download openly served, unprotected HLS streams. */
    HLS_STREAM_DOWNLOADS,

    /** Schedule downloads for Wi-Fi / off-peak windows. */
    WIFI_SCHEDULING,

    /** No ads anywhere in the app. */
    AD_FREE,
}

/** Where ads appear. Banner: home + downloads (never over browsing/FAB). */
enum class AdPlacement { HOME_BANNER, DOWNLOADS_BANNER, INTERSTITIAL, REWARDED }

/**
 * One ad slot. [unitId] is the REAL release unit; debug builds override
 * with Google test units in AdsManager (never test with real units —
 * invalid-traffic risk).
 */
data class AdSlotConfig(
    val placement: AdPlacement,
    val enabled: Boolean = false,
    val unitId: String? = null,
) {
    init {
        require(!enabled || !unitId.isNullOrBlank()) {
            "An enabled ad slot needs a real unit ID from an ad account"
        }
    }
}

data class MonetizationConfig(
    val tier: Tier = Tier.FREE,
    val adSlots: List<AdSlotConfig> = listOf(
        AdSlotConfig(AdPlacement.HOME_BANNER, enabled = true, unitId = AdIds.BANNER_REAL),
        AdSlotConfig(AdPlacement.DOWNLOADS_BANNER, enabled = true, unitId = AdIds.BANNER_REAL),
        AdSlotConfig(AdPlacement.INTERSTITIAL, enabled = true, unitId = AdIds.INTERSTITIAL_REAL),
        AdSlotConfig(AdPlacement.REWARDED, enabled = true, unitId = AdIds.REWARDED_REAL),
    ),
) {
    val isPro: Boolean get() = tier == Tier.PRO

    /** Ads only ever show on the free tier, and only if a slot is enabled. */
    fun adsVisibleAt(placement: AdPlacement): Boolean =
        !isPro && adSlots.any { it.placement == placement && it.enabled }

    fun canUse(feature: ProFeature): Boolean = isPro

    /** Concurrent-download cap for the current tier. */
    val maxConcurrentDownloads: Int
        get() = if (isPro) PRO_MAX_CONCURRENT else FREE_MAX_CONCURRENT

    companion object {
        const val FREE_MAX_CONCURRENT = 2
        const val PRO_MAX_CONCURRENT = 8

        /** Placeholder price shown on the upsell; not a live offer. */
        const val PRO_PRICE_PLACEHOLDER = "₦1,500 one-time (placeholder)"
    }
}

/**
 * Forge Pro offer scaffolding. Pro is NOT on sale: there is no payment
 * flow, no license server and no Play Billing yet, so the upsell must
 * say "coming soon" and never imply a purchase or a real waitlist.
 * "I'm interested" is stored on-device only (Prefs) as a demand
 * signal for the user themselves; nothing is sent anywhere. When a
 * payment route exists (Play Billing after the $25 console fee, or a
 * direct license), flip [ON_SALE] and wire the entitlement setter —
 * the feature gates above already key off Tier.PRO.
 */
object ProOffer {
    const val ON_SALE = false
    const val STATUS_LABEL = "Coming soon — not on sale yet"
    const val WAITLIST_NOTE =
        "Tapping \"I'm interested\" only saves your interest on this " +
            "phone. No email, account or payment is collected."

    val benefits: List<String> = listOf(
        "Download button always unlocked — no rewarded ads",
        "Up to ${MonetizationConfig.PRO_MAX_CONCURRENT} downloads at once",
        "Media quality picker",
        "HLS stream downloads (open streams)",
        "Wi-Fi / off-peak download scheduling",
        "No ads anywhere",
    )
}
