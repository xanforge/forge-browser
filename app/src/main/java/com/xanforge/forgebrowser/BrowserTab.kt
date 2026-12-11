package com.xanforge.forgebrowser

import android.webkit.WebView
import java.util.UUID

/**
 * One browser tab. The WebView is created lazily by MainActivity so
 * background tabs do not hold rendering resources until first shown.
 */
class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    var url: String = HOME_URL,
    var title: String = "New tab",
) {
    var webView: WebView? = null

    companion object {
        const val HOME_URL = "https://duckduckgo.com/"
        const val SEARCH_URL = "https://duckduckgo.com/?q="
    }
}

/** Turns address-bar text into a URL: domains load directly, the rest searches. */
fun resolveAddressInput(input: String): String {
    val text = input.trim()
    if (text.isEmpty()) return BrowserTab.HOME_URL
    if (text.startsWith("http://") || text.startsWith("https://")) return text
    val looksLikeDomain = !text.contains(' ') && text.contains('.') &&
        text.substringAfterLast('.').length in 2..24
    return if (looksLikeDomain) {
        "https://$text"
    } else {
        BrowserTab.SEARCH_URL + java.net.URLEncoder.encode(text, "UTF-8")
    }
}
