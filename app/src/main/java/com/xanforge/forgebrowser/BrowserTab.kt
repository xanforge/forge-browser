package com.xanforge.forgebrowser

import android.webkit.WebView
import com.xanforge.forgebrowser.core.AppSettingsModel
import com.xanforge.forgebrowser.core.MediaCandidate
import java.util.UUID

/**
 * One browser tab. The WebView is created lazily by MainActivity so
 * background tabs do not hold rendering resources until first shown.
 * Incognito tabs never write history/session and are tinted distinctly.
 */
class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    var url: String = HOME_URL,
    var title: String = "New tab",
    var incognito: Boolean = false,
    var group: String? = null,
) {
    var webView: WebView? = null

    /** Media detected on the current page (network + DOM), best first. */
    var detectedMedia: List<MediaCandidate> = emptyList()

    /** Ads/trackers blocked on the current page. */
    var blockedOnPage: Int = 0

    /** Favicon captured from the page, for shortcuts/tab polish. */
    var favicon: android.graphics.Bitmap? = null

    /** Host the user already approved past a safety warning this session. */
    var safetyApprovedHost: String? = null

    val isHome: Boolean get() = url == HOME_URL

    companion object {
        const val HOME_URL: String = AppSettingsModel.HOME_URL
    }
}

/** Turns address-bar text into a URL using the chosen search engine. */
fun resolveAddressInput(input: String, settings: AppSettingsModel = AppSettingsModel()): String =
    settings.resolveInput(input)
