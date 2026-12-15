package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdPolicyTest {

    private val hour = 60L * 60 * 1000
    private val now = 1_700_000_000_000L

    @Test
    fun `debug builds use google test units, release uses real units`() {
        assertEquals(AdIds.BANNER_TEST, AdIds.banner(debug = true))
        assertEquals(AdIds.INTERSTITIAL_TEST, AdIds.interstitial(debug = true))
        assertEquals(AdIds.REWARDED_TEST, AdIds.rewarded(debug = true))
        assertEquals(AdIds.BANNER_REAL, AdIds.banner(debug = false))
        assertEquals(AdIds.INTERSTITIAL_REAL, AdIds.interstitial(debug = false))
        assertEquals(AdIds.REWARDED_REAL, AdIds.rewarded(debug = false))
        // Test units are Google's publisher, never ours.
        assertTrue(AdIds.BANNER_TEST.startsWith("ca-app-pub-3940256099942544/"))
        assertTrue(AdIds.BANNER_REAL.startsWith("ca-app-pub-3099958969351774/"))
        assertTrue(AdIds.APP_ID.startsWith("ca-app-pub-3099958969351774~"))
    }

    @Test
    fun `all real ids share one publisher and match app-ads txt`() {
        assertEquals(AdIds.APP_ID_TEST, AdIds.appId(debug = true))
        assertEquals(AdIds.APP_ID, AdIds.appId(debug = false))
        val real = listOf(
            AdIds.APP_ID, AdIds.BANNER_REAL,
            AdIds.INTERSTITIAL_REAL, AdIds.REWARDED_REAL,
        )
        real.forEach {
            assertTrue(it, it.startsWith("ca-app-" + AdIds.PUBLISHER_ID))
        }
        // The hosted app-ads.txt line must authorize the same publisher.
        assertTrue(AdIds.APP_ADS_TXT_LINE.contains(AdIds.PUBLISHER_ID))
        assertTrue(AdIds.APP_ADS_TXT_LINE.startsWith("google.com, "))
        assertTrue(AdIds.APP_ADS_TXT_LINE.contains(", DIRECT, "))
        // Test IDs are Google's publisher, never ours.
        assertFalse(AdIds.APP_ID_TEST.contains(AdIds.PUBLISHER_ID))
    }

    @Test
    fun `free downloads locked until three rewarded ads complete`() {
        var state = DownloadPassState()
        assertFalse(state.downloadsUnlocked(now, isPro = false))
        assertEquals("0/3", state.progressLabel())
        state = state.onRewardEarned(now)
        assertEquals("1/3", state.progressLabel())
        assertFalse(state.downloadsUnlocked(now, isPro = false))
        state = state.onRewardEarned(now)
        assertEquals("2/3", state.progressLabel())
        assertFalse(state.downloadsUnlocked(now, isPro = false))
        state = state.onRewardEarned(now)
        assertTrue(state.downloadsUnlocked(now, isPro = false))
        assertEquals("0/3", state.progressLabel()) // counter resets for next cycle
    }

    @Test
    fun `closing a rewarded ad early earns no credit`() {
        var state = DownloadPassState(rewardsEarned = 2)
        state = state.onRewardNotEarned()
        assertEquals(2, state.rewardsEarned)
        assertFalse(state.downloadsUnlocked(now, isPro = false))
    }

    @Test
    fun `pass lasts 24 hours then re-locks`() {
        val state = DownloadPassState().onRewardEarned(now)
            .onRewardEarned(now).onRewardEarned(now)
        assertTrue(state.passActive(now + 23 * hour))
        assertFalse(state.passActive(now + 24 * hour))
        assertFalse(state.downloadsUnlocked(now + 25 * hour, isPro = false))
        assertEquals("1h 0m left", formatPassRemaining(state.passRemainingMs(now + 23 * hour)))
        assertEquals("expired", formatPassRemaining(state.passRemainingMs(now + 25 * hour)))
    }

    @Test
    fun `earning during an active pass extends it`() {
        var state = DownloadPassState(passExpiryMs = now + 10 * hour)
        repeat(REWARDS_REQUIRED) { state = state.onRewardEarned(now) }
        assertEquals(now + 10 * hour + DOWNLOAD_PASS_MS, state.passExpiryMs)
    }

    @Test
    fun `pro bypasses the download gate and all ads`() {
        val locked = DownloadPassState()
        assertTrue(locked.downloadsUnlocked(now, isPro = true))
        assertFalse(bannerVisible(isPro = true, canRequestAds = true))
        assertFalse(
            InterstitialPolicy.canShow(
                InterstitialPolicy.State(), now, isPro = true, lastRewardUnlockMs = 0L,
            ),
        )
    }

    @Test
    fun `banner needs consent`() {
        assertTrue(bannerVisible(isPro = false, canRequestAds = true))
        assertFalse(bannerVisible(isPro = false, canRequestAds = false))
    }

    @Test
    fun `interstitial frequency cap and rewarded quiet period`() {
        var state = InterstitialPolicy.State()
        assertTrue(InterstitialPolicy.canShow(state, now, isPro = false, lastRewardUnlockMs = 0L))
        state = InterstitialPolicy.onShown(state, now)
        // Too soon after previous interstitial.
        assertFalse(
            InterstitialPolicy.canShow(state, now + 5 * 60_000L, isPro = false, 0L),
        )
        // Right after a rewarded unlock: quiet period, no stacking.
        assertFalse(
            InterstitialPolicy.canShow(
                InterstitialPolicy.State(), now, isPro = false, lastRewardUnlockMs = now - 30_000L,
            ),
        )
        // Daily cap.
        val capped = InterstitialPolicy.State(
            lastShownMs = now - 2 * hour,
            shownToday = InterstitialPolicy.MAX_PER_DAY,
            dayKey = InterstitialPolicy.epochDay(now),
        )
        assertFalse(InterstitialPolicy.canShow(capped, now, isPro = false, 0L))
        // Next day resets the count.
        assertTrue(
            InterstitialPolicy.canShow(capped, now + 25 * hour, isPro = false, 0L),
        )
    }
}
