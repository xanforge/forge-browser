package com.xanforge.forgebrowser.core

/**
 * Which recognisable brand mark a quick-access tile should draw.
 * Pure mapping (host/title -> brand) so it is unit-testable; the
 * Android layer (BrandLogoView) draws each mark with canvas paths —
 * no downloaded trademark image assets are bundled.
 */
enum class Brand {
    X, FACEBOOK, YOUTUBE, TIKTOK, INSTAGRAM, WHATSAPP, GOOGLE,
    DUCKDUCKGO, WIKIPEDIA, BBC, TELEGRAM, REDDIT, LINKEDIN,
    SPOTIFY, NETFLIX, GITHUB, AMAZON, GENERIC,
}

object BrandMark {
    private val BY_HOST: List<Pair<String, Brand>> = listOf(
        "x.com" to Brand.X,
        "twitter.com" to Brand.X,
        "facebook.com" to Brand.FACEBOOK,
        "fb.com" to Brand.FACEBOOK,
        "youtube.com" to Brand.YOUTUBE,
        "youtu.be" to Brand.YOUTUBE,
        "tiktok.com" to Brand.TIKTOK,
        "instagram.com" to Brand.INSTAGRAM,
        "whatsapp.com" to Brand.WHATSAPP,
        "wa.me" to Brand.WHATSAPP,
        "google.com" to Brand.GOOGLE,
        "duckduckgo.com" to Brand.DUCKDUCKGO,
        "wikipedia.org" to Brand.WIKIPEDIA,
        "bbc.com" to Brand.BBC,
        "bbc.co.uk" to Brand.BBC,
        "telegram.org" to Brand.TELEGRAM,
        "t.me" to Brand.TELEGRAM,
        "reddit.com" to Brand.REDDIT,
        "linkedin.com" to Brand.LINKEDIN,
        "spotify.com" to Brand.SPOTIFY,
        "netflix.com" to Brand.NETFLIX,
        "github.com" to Brand.GITHUB,
        "amazon.com" to Brand.AMAZON,
        "amazon.co.uk" to Brand.AMAZON,
        "amazon.de" to Brand.AMAZON,
    )

    fun forUrl(url: String, title: String = ""): Brand {
        val host = HeavySite.hostOf(url)
        for ((domain, brand) in BY_HOST) {
            if (host == domain || host.endsWith(".$domain")) return brand
        }
        // Title fallback for user-added tiles with odd URLs.
        return when (title.trim().lowercase()) {
            "x", "twitter" -> Brand.X
            "facebook" -> Brand.FACEBOOK
            "youtube" -> Brand.YOUTUBE
            "tiktok" -> Brand.TIKTOK
            "instagram" -> Brand.INSTAGRAM
            "whatsapp" -> Brand.WHATSAPP
            "google" -> Brand.GOOGLE
            "duckduckgo" -> Brand.DUCKDUCKGO
            "wikipedia" -> Brand.WIKIPEDIA
            "bbc", "bbc news" -> Brand.BBC
            "telegram" -> Brand.TELEGRAM
            "reddit" -> Brand.REDDIT
            "linkedin" -> Brand.LINKEDIN
            "spotify" -> Brand.SPOTIFY
            "netflix" -> Brand.NETFLIX
            "github" -> Brand.GITHUB
            "amazon" -> Brand.AMAZON
            else -> Brand.GENERIC
        }
    }

    /** Fallback letter for GENERIC tiles. */
    fun fallbackLetter(url: String, title: String): String {
        val source = title.ifBlank { HeavySite.hostOf(url) }
        return source.firstOrNull { it.isLetterOrDigit() }
            ?.uppercase() ?: "?"
    }

    /** Stable tile colour for GENERIC brands (ARGB), from the host. */
    fun genericColor(url: String): Int {
        val palette = intArrayOf(
            0xFFEF6C00.toInt(), 0xFF00897B.toInt(), 0xFF3949AB.toInt(),
            0xFF8E24AA.toInt(), 0xFF43A047.toInt(), 0xFFD81B60.toInt(),
            0xFF00ACC1.toInt(), 0xFF6D4C41.toInt(),
        )
        val host = HeavySite.hostOf(url)
        val hash = host.fold(0) { acc, c -> acc * 31 + c.code }
        return palette[((hash % palette.size) + palette.size) % palette.size]
    }
}
