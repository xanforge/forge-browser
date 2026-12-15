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
    fun `free tier has real enabled ad slots on every placement`() {
        val config = MonetizationConfig()
        AdPlacement.entries.forEach { assertTrue(config.adsVisibleAt(it)) }
        assertTrue(config.adSlots.all { it.enabled && !it.unitId.isNullOrBlank() })
        assertTrue(config.adSlots.all { it.unitId!!.startsWith("ca-app-pub-3099958969351774/") })
    }

    @Test
    fun `pro never sees ads even if a slot is enabled`() {
        val slot = AdSlotConfig(AdPlacement.DOWNLOADS_BANNER, enabled = true, unitId = "ca-app-pub-test")
        val pro = MonetizationConfig(tier = Tier.PRO, adSlots = listOf(slot))
        assertFalse(pro.adsVisibleAt(AdPlacement.DOWNLOADS_BANNER))
        val free = MonetizationConfig(tier = Tier.FREE, adSlots = listOf(slot))
        assertTrue(free.adsVisibleAt(AdPlacement.DOWNLOADS_BANNER))
        assertFalse(free.adsVisibleAt(AdPlacement.HOME_BANNER))
    }

    @Test
    fun `pro offer is honestly not on sale`() {
        assertFalse(ProOffer.ON_SALE)
        assertTrue(ProOffer.STATUS_LABEL.contains("not on sale", true))
        assertTrue(ProOffer.WAITLIST_NOTE.contains("No email", true))
        assertTrue(ProOffer.benefits.any { it.contains("No ads") })
        assertTrue(
            ProOffer.benefits.any { it.contains("always unlocked") },
        )
    }

    @Test
    fun `an enabled ad slot without a real unit id is rejected`() {
        try {
            AdSlotConfig(AdPlacement.HOME_BANNER, enabled = true, unitId = null)
            fail("enabled slot without unit ID must be rejected")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
    }
}
