package com.xanforge.forgebrowser.core

/**
 * Monetization-ready feature flags: Free vs Pro tiers and ad-slot config.
 *
 * This is architecture only — there is no payment flow, no ad SDK, and no
 * ad unit IDs in the app yet. The default build is the free tier with a
 * Pro upsell surface. See MONETIZATION.md for what accounts/fees are
 * needed before any of this can earn.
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

/** Where an ad could one day appear. Placeholder architecture only. */
enum class AdPlacement { DOWNLOADS_SCREEN, NEW_TAB_PAGE }

/**
 * Ad-slot placeholder. [enabled] stays false until an AdMob (or similar)
 * account exists and a real SDK is integrated; [unitId] is deliberately
 * null — never ship placeholder/fake ad unit IDs.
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
    val adSlots: List<AdSlotConfig> = AdPlacement.entries.map { AdSlotConfig(it) },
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
