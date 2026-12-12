package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlRouterTest {

    @Test fun normalLinksLoadInWebView() {
        assertEquals(RouteAction.LOAD_IN_WEBVIEW, UrlRouter.decide("https://x.com/").action)
        assertEquals(RouteAction.LOAD_IN_WEBVIEW, UrlRouter.decide("http://example.com/a?b=1").action)
        assertEquals(RouteAction.LOAD_IN_WEBVIEW, UrlRouter.decide("https://m.youtube.com/watch?v=1").action)
        assertEquals(RouteAction.LOAD_IN_WEBVIEW, UrlRouter.decide("file:///data/page.mht").action)
        assertEquals(RouteAction.LOAD_IN_WEBVIEW, UrlRouter.decide("about:blank").action)
    }

    @Test fun hostPortIsNotAScheme() {
        assertNull(UrlRouter.schemeOf("example.com:8080/path"))
        assertEquals(RouteAction.LOAD_IN_WEBVIEW, UrlRouter.decide("example.com:8080/path").action)
    }

    @Test fun externalAppSchemesHandOff() {
        for (url in listOf(
            "tel:+2347037950212", "sms:+123", "mailto:a@b.com",
            "geo:6.5,3.3", "market://details?id=com.twitter.android",
            "whatsapp://send?phone=123", "tg://resolve?domain=x",
            "spotify:track:abc", "vnd.youtube://watch?v=1",
        )) {
            assertEquals(url, RouteAction.EXTERNAL_APP, UrlRouter.decide(url).action)
        }
    }

    @Test fun intentLinksCarryFallback() {
        val url = "intent://x.com/home#Intent;scheme=https;" +
            "package=com.twitter.android;" +
            "S.browser_fallback_url=https%3A%2F%2Fx.com%2Fhome;end"
        val d = UrlRouter.decide(url)
        assertEquals(RouteAction.INTENT_WITH_FALLBACK, d.action)
        assertEquals("https://x.com/home", d.fallbackUrl)
        assertEquals("com.twitter.android", UrlRouter.intentPackage(url))
    }

    @Test fun intentWithoutFallbackIsNull() {
        val url = "intent://scan/#Intent;scheme=zxing;package=com.google.zxing;end"
        assertEquals(RouteAction.INTENT_WITH_FALLBACK, UrlRouter.decide(url).action)
        assertNull(UrlRouter.decide(url).fallbackUrl)
        // Non-web fallback is rejected (no scheme smuggling).
        val evil = "intent://x/#Intent;S.browser_fallback_url=javascript%3Aalert(1);end"
        assertNull(UrlRouter.intentFallbackUrl(evil))
    }

    @Test fun unknownSchemesIgnoredWithNotice() {
        val d = UrlRouter.decide("frobnicate://thing")
        assertEquals(RouteAction.IGNORE_WITH_NOTICE, d.action)
        assertTrue(d.notice!!.contains("frobnicate"))
    }

    @Test fun scriptAndBlobNavigationsSilent() {
        assertEquals(RouteAction.IGNORE_SILENT, UrlRouter.decide("javascript:void(0)").action)
        assertEquals(RouteAction.IGNORE_SILENT, UrlRouter.decide("blob:https://x.com/abc").action)
        assertEquals(RouteAction.IGNORE_SILENT, UrlRouter.decide("data:text/html,hi").action)
    }

    @Test fun retryScheme() {
        assertEquals(RouteAction.RETRY, UrlRouter.decide("forge-retry://retry").action)
    }

    @Test fun shortcutsLoadableOnlyWhenWeb() {
        assertTrue(UrlRouter.isLoadableShortcut("https://x.com/"))
        assertTrue(UrlRouter.isLoadableShortcut("https://www.facebook.com/"))
        assertFalse(UrlRouter.isLoadableShortcut("intent://x.com/#Intent;end"))
        assertFalse(UrlRouter.isLoadableShortcut("whatsapp://send"))
        assertFalse(UrlRouter.isLoadableShortcut(""))
        assertFalse(UrlRouter.isLoadableShortcut("   "))
    }

    @Test fun everyDefaultDialIsLoadable() {
        for (dial in DialRules.DEFAULTS) {
            assertTrue(dial.title, UrlRouter.isLoadableShortcut(dial.url))
        }
    }

    @Test fun downloadLinksDetected() {
        for (url in listOf(
            "https://example.com/app.apk", "https://x.com/f.zip?token=1",
            "https://x.com/doc.PDF#page=2", "http://x.com/a.tar.gz",
            "https://x.com/book.epub",
        )) assertTrue(url, UrlRouter.isDownloadUrl(url))
        for (url in listOf(
            "https://x.com/watch?v=1", "https://x.com/video.mp4",
            "https://x.com/page.html", "intent://x.com/f.apk#Intent;end",
            "https://x.com/download",
        )) assertFalse(url, UrlRouter.isDownloadUrl(url))
    }

    @Test fun chromeIntentStaysInForge() {
        val url = "intent://example.com/app.apk#Intent;scheme=https;" +
            "package=com.android.chrome;end"
        val d = UrlRouter.decide(url)
        assertEquals(RouteAction.LOAD_IN_WEBVIEW, d.action)
        assertEquals("https://example.com/app.apk", d.fallbackUrl)
        assertTrue(UrlRouter.isDownloadUrl(d.fallbackUrl!!))
        assertTrue(UrlRouter.isBrowserPackage("com.android.chrome"))
        assertFalse(UrlRouter.isBrowserPackage("com.twitter.android"))
    }

    @Test fun webIntentWithoutPackageStaysInForge() {
        val url = "intent://example.com/page#Intent;scheme=https;end"
        val d = UrlRouter.decide(url)
        assertEquals(RouteAction.LOAD_IN_WEBVIEW, d.action)
        assertEquals("https://example.com/page", d.fallbackUrl)
    }

    @Test fun genuineAppIntentStillHandsOff() {
        val url = "intent://send?phone=123#Intent;scheme=whatsapp;" +
            "package=com.whatsapp;end"
        assertEquals(
            RouteAction.INTENT_WITH_FALLBACK, UrlRouter.decide(url).action,
        )
    }

    @Test fun chromeSchemeIgnoredWithNotice() {
        assertEquals(
            RouteAction.IGNORE_WITH_NOTICE,
            UrlRouter.decide("googlechrome://navigate?url=https://x.com").action,
        )
    }

    @Test fun loginAndAppLinkHostsNotAdBlocked() {
        // Regression: blocking these hung "continue with / open in app" flows.
        for (host in listOf(
            "graph.facebook.com", "connect.facebook.net",
            "branch.io", "app.link", "adjust.com", "appsflyer.com",
        )) {
            assertFalse(host, AdBlock.isBlockedHost(host))
        }
        // Real ad hosts still blocked.
        assertTrue(AdBlock.isBlockedHost("ads.doubleclick.net"))
    }
}
