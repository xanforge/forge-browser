package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiDesignTest {
    @Test fun darkAndLightPalettesDiffer() {
        assertNotEquals(UiDesign.bg(true), UiDesign.bg(false))
        assertNotEquals(UiDesign.text(true), UiDesign.text(false))
        assertNotEquals(UiDesign.surface(true), UiDesign.surface(false))
    }

    @Test fun greetingCoversDay() {
        assertEquals("Good morning", UiDesign.greeting(8))
        assertEquals("Good afternoon", UiDesign.greeting(13))
        assertEquals("Good evening", UiDesign.greeting(19))
        assertTrue(UiDesign.greeting(2).isNotBlank())
        assertTrue(UiDesign.greeting(99).isNotBlank())
    }

    @Test fun staggerIsCapped() {
        assertEquals(0L, UiDesign.staggerDelayMs(0))
        assertEquals(280L, UiDesign.staggerDelayMs(100))
        assertEquals(0L, UiDesign.staggerDelayMs(-3))
    }

    @Test fun emptyStatesHaveCopy() {
        for (kind in listOf("downloads", "history", "bookmarks", "files",
            "status", "news", "videos", "shortcuts", "unknown")) {
            val e = UiDesign.emptyState(kind)
            assertTrue(kind, e.title.isNotBlank() && e.body.length > 20)
        }
    }

    @Test fun touchTargetsAndMotionAreSane() {
        assertTrue(UiDesign.BOTTOM_BAR_HEIGHT >= 52)
        assertTrue(UiDesign.OMNIBOX_HEIGHT >= 44)
        assertTrue(UiDesign.ANIM_FADE_MS in 100..400)
        assertTrue(UiDesign.PRESS_SCALE in 0.9f..1f)
    }

    @Test fun feedTabsFilter() {
        assertEquals(5, UiDesign.FEED_TABS.size)
        assertTrue(UiDesign.feedMatches("For you", "Anything", "BBC"))
        assertTrue(UiDesign.feedMatches("Football", "Arsenal win", "Punch"))
        assertTrue(!UiDesign.feedMatches("Football", "Senate passes bill", "Punch"))
        assertTrue(UiDesign.feedMatches("Politics", "Governor speaks", "Vanguard"))
    }
}
