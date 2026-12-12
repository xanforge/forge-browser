package com.xanforge.forgebrowser.core

import java.net.URLEncoder

enum class SearchEngine(val label: String, val searchUrl: String, val homeUrl: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=", "https://duckduckgo.com/"),
    GOOGLE("Google", "https://www.google.com/search?q=", "https://www.google.com/"),
    BING("Bing", "https://www.bing.com/search?q=", "https://www.bing.com/"),
    YANDEX("Yandex", "https://yandex.com/search/?text=", "https://yandex.com/"),
    BRAVE("Brave", "https://search.brave.com/search?q=", "https://search.brave.com/"),
}

enum class AppTheme(val label: String) { FORGE_DARK("Forge dark"), LIGHT("Light"), AUTO("Auto (day/night)") }

/**
 * All user settings in one pure model. The Android layer maps this to
 * SharedPreferences; defaults are the sensible Phoenix/Titanium-style set.
 */
data class AppSettingsModel(
    val adBlockEnabled: Boolean = true,
    val adBlockAllowlist: Set<String> = emptySet(),
    val blockedCount: Long = 0L,
    val dataSaver: Boolean = false,
    val blockImages: Boolean = false,
    val javaScriptEnabled: Boolean = true,
    val cookiesEnabled: Boolean = true,
    val popupsBlocked: Boolean = true,
    val doNotTrack: Boolean = false,
    val desktopMode: Boolean = false,
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val theme: AppTheme = AppTheme.FORGE_DARK,
    val textZoomPercent: Int = 100,
    val externalDownloadManager: Boolean = false,
    val restoreSession: Boolean = true,
    val wifiOnlyDownloads: Boolean = false,
    // v0.3 Chrome-parity additions
    val forceDarkWeb: Boolean = false,
    val zoomControls: Boolean = false,
    val safeBrowsing: Boolean = true,
    val omniboxSuggestions: Boolean = true,
    val searchSuggestions: Boolean = true,
) {
    fun searchUrlFor(query: String): String =
        searchEngine.searchUrl + URLEncoder.encode(query, "UTF-8")

    /** Address-bar input -> URL (domain loads, anything else searches). */
    fun resolveInput(input: String): String {
        val text = input.trim()
        if (text.isEmpty()) return HOME_URL
        if (text == HOME_URL || text.startsWith("forge://")) return HOME_URL
        if (text.startsWith("http://") || text.startsWith("https://")) return text
        val hostPart = text.substringBefore('/').substringBefore('?')
        val looksLikeDomain = !text.contains(' ') && (
            (text.contains('.') &&
                text.substringAfterLast('.').substringBefore('/').substringBefore(':').length in 2..24) ||
                hostPart == "localhost" || hostPart.startsWith("localhost:") ||
                Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?$").matches(hostPart)
            )
        return if (looksLikeDomain) "https://$text" else searchUrlFor(text)
    }

    fun withAllowlistToggled(host: String): AppSettingsModel {
        val h = host.lowercase().removePrefix("www.")
        return copy(
            adBlockAllowlist = if (h in adBlockAllowlist) {
                adBlockAllowlist - h
            } else {
                adBlockAllowlist + h
            },
        )
    }

    companion object {
        /** Internal home page (speed dial). Not a network URL. */
        const val HOME_URL = "forge://home"

        const val DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    }
}
