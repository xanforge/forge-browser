package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusPathsTest {
    @Test fun candidatesCoverWhatsAppAndBusiness() {
        val paths = StatusPaths.CANDIDATES.map { it.relativePath }
        assertTrue("Android/media/com.whatsapp/WhatsApp/Media/.Statuses" in paths)
        assertTrue(
            "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses" in paths,
        )
        assertTrue("WhatsApp/Media/.Statuses" in paths)
        // Most likely first: modern WhatsApp before legacy.
        assertEquals(
            "Android/media/com.whatsapp/WhatsApp/Media/.Statuses", paths.first(),
        )
    }

    @Test fun documentIdForSafInitialUri() {
        assertEquals(
            "primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses",
            StatusPaths.documentId(
                "Android/media/com.whatsapp/WhatsApp/Media/.Statuses",
            ),
        )
        assertEquals("primary:WhatsApp/Media/.Statuses",
            StatusPaths.documentId("/WhatsApp/Media/.Statuses/"))
    }

    @Test fun statusesFolderDetection() {
        assertTrue(StatusPaths.isStatusesFolder(".Statuses"))
        assertTrue(StatusPaths.isStatusesFolder(
            "primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses"))
        assertFalse(StatusPaths.isStatusesFolder("Media"))
        assertFalse(StatusPaths.isStatusesFolder("WhatsApp"))
        assertFalse(StatusPaths.isStatusesFolder(".StatusesBackup"))
    }

    @Test fun descendOnlyIntoLikelyParents() {
        assertTrue(StatusPaths.shouldDescend("Media"))
        assertTrue(StatusPaths.shouldDescend("com.whatsapp"))
        assertTrue(StatusPaths.shouldDescend("WhatsApp Business"))
        assertFalse(StatusPaths.shouldDescend("DCIM"))
        assertFalse(StatusPaths.shouldDescend("Downloads"))
    }

    @Test fun labelForFoundPath() {
        assertEquals("WhatsApp", StatusPaths.labelFor(
            "primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses"))
        assertEquals("WhatsApp Business", StatusPaths.labelFor(
            "primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"))
    }

    @Test fun premiumTokensSane() {
        assertTrue(UiDesign.ELEV_FLOATING > UiDesign.ELEV_RAISED)
        assertTrue(UiDesign.ELEV_RAISED > UiDesign.ELEV_CARD)
        assertTrue(UiDesign.RADIUS_CARD >= 20)
        assertTrue(UiDesign.BOTTOM_BAR_HEIGHT >= 60)
        assertTrue(UiDesign.bgGradientEnd(true) != UiDesign.bg(true))
        assertTrue(UiDesign.glass(true) != UiDesign.surface(true))
    }
}
