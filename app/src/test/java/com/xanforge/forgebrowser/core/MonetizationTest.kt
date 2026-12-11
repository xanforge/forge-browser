package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MonetizationTest {

    @Test
    fun `free tier is the default and gates pro features`() {
        val config = MonetizationConfig()
        assertEquals(Tier.FREE, config.tier)
        assertFalse(config.isPro)
        ProFeature.entries.forEach { assertFalse(config.canUse(it)) }
        assertEquals(MonetizationConfig.FREE_MAX_CONCURRENT, config.maxConcurrentDownloads)
    }

    @Test
    fun `pro tier unlocks every pro feature and raises the cap`() {
        val config = MonetizationConfig(tier = Tier.PRO)
        assertTrue(config.isPro)
        ProFeature.entries.forEach { assertTrue(config.canUse(it)) }
        assertEquals(MonetizationConfig.PRO_MAX_CONCURRENT, config.maxConcurrentDownloads)
        assertTrue(config.maxConcurrentDownloads > MonetizationConfig.FREE_MAX_CONCURRENT)
    }

    @Test
    fun `ads are off by default on every placement`() {
        val config = MonetizationConfig()
        AdPlacement.entries.forEach { assertFalse(config.adsVisibleAt(it)) }
        assertTrue(config.adSlots.all { !it.enabled && it.unitId == null })
    }

    @Test
    fun `pro never sees ads even if a slot is enabled`() {
        val slot = AdSlotConfig(AdPlacement.DOWNLOADS_SCREEN, enabled = true, unitId = "ca-app-pub-test")
        val pro = MonetizationConfig(tier = Tier.PRO, adSlots = listOf(slot))
        assertFalse(pro.adsVisibleAt(AdPlacement.DOWNLOADS_SCREEN))
        val free = MonetizationConfig(tier = Tier.FREE, adSlots = listOf(slot))
        assertTrue(free.adsVisibleAt(AdPlacement.DOWNLOADS_SCREEN))
        assertFalse(free.adsVisibleAt(AdPlacement.NEW_TAB_PAGE))
    }

    @Test
    fun `an enabled ad slot without a real unit id is rejected`() {
        try {
            AdSlotConfig(AdPlacement.NEW_TAB_PAGE, enabled = true, unitId = null)
            fail("enabled slot without unit ID must be rejected")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
    }
}
