package com.xanforge.forgebrowser.core

/**
 * Heavy single-page-app sites (X above all) that can kill the WebView
 * renderer / OOM low-RAM phones (Infinix SMART 8 class). For these,
 * Forge defers its own page injection until the page settles, uses a
 * lighter media scanner (no MutationObserver), and always requests
 * the mobile user-agent even in desktop mode — the desktop X/Facebook
 * bundles are far heavier and were implicated in force-stops when
 * tapping the X quick-access tile (v0.3.2 retest: still crashing).
 */
object HeavySite {
    private val HOSTS = setOf(
        "x.com", "twitter.com",
        "facebook.com", "m.facebook.com", "web.facebook.com",
        "instagram.com",
        "tiktok.com",
        "youtube.com", "m.youtube.com",
        "reddit.com", "old.reddit.com",
        "linkedin.com",
        "web.whatsapp.com",
        "threads.net", "threads.com",
        "pinterest.com",
        "twitch.tv",
    )

    /** Normalised host: lowercase, no port, no leading www./mobile. kept. */
    fun hostOf(url: String): String {
        val raw = url.substringAfter("://", url)
            .substringBefore('/').substringBefore('?').substringBefore('#')
            .substringBefore(':').lowercase().trim()
        return raw.removePrefix("www.")
    }

    fun isHeavy(urlOrHost: String): Boolean {
        if (urlOrHost.isBlank()) return false
        val host = hostOf(urlOrHost)
        if (host in HOSTS) return true
        // Subdomains of a heavy host count too (mobile.twitter.com, etc.),
        // but lookalikes (notx.com, x.com.evil.example) must not.
        return HOSTS.any { host.endsWith(".$it") }
    }

    /** Delay before injecting helpers/scanner after onPageFinished. */
    fun injectionDelayMs(url: String): Long = if (isHeavy(url)) 4_000L else 0L

    /** Heavy pages: no MutationObserver (mutation storm), slow interval. */
    fun useMutationObserver(url: String): Boolean = !isHeavy(url)

    fun scannerIntervalMs(url: String): Long = if (isHeavy(url)) 15_000L else 5_000L

    fun scannerCap(url: String): Int = if (isHeavy(url)) 30 else 60

    /** Force mobile UA on heavy sites even when desktop mode is on. */
    fun forceMobileUserAgent(url: String): Boolean = isHeavy(url)
}
