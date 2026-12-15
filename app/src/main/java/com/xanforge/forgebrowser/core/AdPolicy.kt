package com.xanforge.forgebrowser.core

/**
 * Ad policy + rewarded download-pass logic (pure, unit-tested).
 *
 * User-directed model (2026-12-12): free users watch
 * [REWARDS_REQUIRED] rewarded ads to unlock the download button.
 * Only a *completed* rewarded ad (reward-earned callback) counts —
 * closing early earns nothing. At 3/3 a 24-hour download pass starts.
 * Pro subscribers bypass the gate and see no banner/interstitial ads.
 *
 * Policy note: rewarded ads must stay clearly opt-in with the reward
 * stated up front (the unlock sheet does this). Gating a core feature
 * behind rewarded ads is aggressive and AdMob/Play reviewers may push
 * back; keep the sheet honest, never auto-play, and be ready to soften
 * (e.g. 1 ad, or pass-per-download) if review objects.
 */
/**
 * Single source of truth for every ad identifier. app/build.gradle.kts
 * parses [APP_ID]/[APP_ID_TEST] from this file for the manifest
 * placeholder, so the Gradle and Kotlin IDs can never drift apart.
 * The publisher ID below must match docs/app-ads.txt (and the copy
 * hosted at the developer-website root).
 */
object AdIds {
    const val PUBLISHER_ID = "pub-3099958969351774"

    /** Real AdMob app ID — RELEASE builds only. */
    const val APP_ID = "ca-app-pub-3099958969351774~8644978320"

    /** Google's official test app ID — DEBUG builds only. */
    const val APP_ID_TEST = "ca-app-pub-3940256099942544~3347511713"

    /** Exact line hosted in app-ads.txt at the website root. */
    const val APP_ADS_TXT_LINE =
        "google.com, pub-3099958969351774, DIRECT, f08c47fec0942fa0"

    // Real units — RELEASE builds only. Never serve/click these in testing.
    const val BANNER_REAL = "ca-app-pub-3099958969351774/6080852171"
    const val INTERSTITIAL_REAL = "ca-app-pub-3099958969351774/4767770509"
    const val REWARDED_REAL = "ca-app-pub-3099958969351774/7980257201"

    // Google's official test units — DEBUG builds only.
    const val BANNER_TEST = "ca-app-pub-3940256099942544/6300978111"
    const val INTERSTITIAL_TEST = "ca-app-pub-3940256099942544/1033173712"
    const val REWARDED_TEST = "ca-app-pub-3940256099942544/5224354917"

    fun appId(debug: Boolean) = if (debug) APP_ID_TEST else APP_ID
    fun banner(debug: Boolean) = if (debug) BANNER_TEST else BANNER_REAL
    fun interstitial(debug: Boolean) = if (debug) INTERSTITIAL_TEST else INTERSTITIAL_REAL
    fun rewarded(debug: Boolean) = if (debug) REWARDED_TEST else REWARDED_REAL
}

const val REWARDS_REQUIRED = 3
const val DOWNLOAD_PASS_MS = 24L * 60 * 60 * 1000

/** Persisted rewarded-gate state: partial counter + pass expiry. */
data class DownloadPassState(
    val rewardsEarned: Int = 0,
    val passExpiryMs: Long = 0L,
) {
    fun passActive(nowMs: Long): Boolean = passExpiryMs > nowMs

    /** Downloads usable: Pro always; free only with an active pass. */
    fun downloadsUnlocked(nowMs: Long, isPro: Boolean): Boolean =
        isPro || passActive(nowMs)

    fun progressLabel(): String =
        "${rewardsEarned.coerceIn(0, REWARDS_REQUIRED)}/$REWARDS_REQUIRED"

    /**
     * One rewarded ad completed (reward-earned callback). Increments the
     * counter; reaching [REWARDS_REQUIRED] grants the 24h pass and resets
     * the counter for the next cycle. Earning while a pass is active
     * extends from max(now, current expiry) so watching early isn't wasted.
     */
    fun onRewardEarned(nowMs: Long): DownloadPassState {
        val next = rewardsEarned + 1
        return if (next >= REWARDS_REQUIRED) {
            DownloadPassState(
                rewardsEarned = 0,
                passExpiryMs = maxOf(nowMs, passExpiryMs) + DOWNLOAD_PASS_MS,
            )
        } else {
            copy(rewardsEarned = next)
        }
    }

    /** Ad closed early / failed to load: no credit, state unchanged. */
    fun onRewardNotEarned(): DownloadPassState = this

    fun passRemainingMs(nowMs: Long): Long = (passExpiryMs - nowMs).coerceAtLeast(0L)
}

/** Human "23h 12m left" / "expired" for UI. */
fun formatPassRemaining(remainingMs: Long): String {
    if (remainingMs <= 0L) return "expired"
    val totalMinutes = remainingMs / 60_000L
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h ${minutes}m left" else "${minutes}m left"
}

/**
 * Interstitial frequency policy: sparingly, after a download completes.
 * Never on app open, never for Pro, never right after a rewarded unlock,
 * at most [MAX_PER_DAY] per day and [MIN_INTERVAL_MS] apart.
 */
object InterstitialPolicy {
    const val MAX_PER_DAY = 4
    const val MIN_INTERVAL_MS = 30L * 60 * 1000
    const val AFTER_REWARD_QUIET_MS = 2L * 60 * 1000

    data class State(
        val lastShownMs: Long = 0L,
        val shownToday: Int = 0,
        val dayKey: Long = 0L, // epoch day
    )

    fun epochDay(nowMs: Long): Long = nowMs / 86_400_000L

    fun canShow(
        state: State,
        nowMs: Long,
        isPro: Boolean,
        lastRewardUnlockMs: Long,
    ): Boolean {
        if (isPro) return false
        val today = epochDay(nowMs)
        val count = if (state.dayKey == today) state.shownToday else 0
        if (count >= MAX_PER_DAY) return false
        if (state.lastShownMs > 0 && nowMs - state.lastShownMs < MIN_INTERVAL_MS) return false
        if (lastRewardUnlockMs > 0 && nowMs - lastRewardUnlockMs < AFTER_REWARD_QUIET_MS) {
            return false
        }
        return true
    }

    fun onShown(state: State, nowMs: Long): State {
        val today = epochDay(nowMs)
        val count = if (state.dayKey == today) state.shownToday else 0
        return State(lastShownMs = nowMs, shownToday = count + 1, dayKey = today)
    }
}

/** Banner shows only for free users who consented (UMP canRequestAds). */
fun bannerVisible(isPro: Boolean, canRequestAds: Boolean): Boolean =
    !isPro && canRequestAds
