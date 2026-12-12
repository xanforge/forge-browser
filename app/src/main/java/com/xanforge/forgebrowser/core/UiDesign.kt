package com.xanforge.forgebrowser.core

/**
 * Pure design tokens for the v0.3.4 UI refresh. No Android imports so
 * the palette / copy rules are JVM-testable. Prefs.Ui maps these to
 * drawables; keeping numbers here prevents dark/light drift.
 */
object UiDesign {
    // Brand gradient (forge ember): deep orange -> amber.
    const val EMBER_START = 0xFFE65100.toInt()
    const val EMBER_END = 0xFFFF8F00.toInt()
    const val EMBER_SOFT_DARK = 0xFF3A2417.toInt()
    const val EMBER_SOFT_LIGHT = 0xFFFFE8D6.toInt()

    // Dark theme: warm near-black, layered surfaces.
    const val DARK_BG = 0xFF121216.toInt()
    const val DARK_SURFACE = 0xFF1E1E26.toInt()
    const val DARK_SURFACE_RAISED = 0xFF282834.toInt()
    const val DARK_STROKE = 0xFF343442.toInt()
    const val DARK_TEXT = 0xFFF5F2EE.toInt()
    const val DARK_MUTED = 0xFFA8A4B3.toInt()

    // Light theme: warm paper, white cards, soft stroke.
    const val LIGHT_BG = 0xFFF6F3EF.toInt()
    const val LIGHT_SURFACE = 0xFFFFFFFF.toInt()
    const val LIGHT_SURFACE_RAISED = 0xFFFFFFFF.toInt()
    const val LIGHT_STROKE = 0xFFE4DDD3.toInt()
    const val LIGHT_TEXT = 0xFF1D1A17.toInt()
    const val LIGHT_MUTED = 0xFF6E675E.toInt()

    const val INCOGNITO_BG = 0xFF241B3D.toInt()
    const val INCOGNITO_SURFACE = 0xFF322657.toInt()

    // Shape / spacing scale (dp).
    const val RADIUS_CARD = 20
    const val RADIUS_TILE = 18
    const val RADIUS_PILL = 999
    const val RADIUS_CHIP = 14
    const val SPACE_PAGE = 16
    const val SPACE_SECTION = 22
    const val BOTTOM_BAR_HEIGHT = 60
    const val OMNIBOX_HEIGHT = 48
    const val TILE_ICON = 54

    // Motion (ms): short, low-RAM friendly, no infinite animations.
    const val ANIM_FADE_MS = 220L
    const val ANIM_PRESS_MS = 90L
    const val ANIM_STAGGER_MS = 35L
    const val PRESS_SCALE = 0.96f

    fun bg(dark: Boolean) = if (dark) DARK_BG else LIGHT_BG
    fun surface(dark: Boolean) = if (dark) DARK_SURFACE else LIGHT_SURFACE
    fun raised(dark: Boolean) =
        if (dark) DARK_SURFACE_RAISED else LIGHT_SURFACE_RAISED
    fun stroke(dark: Boolean) = if (dark) DARK_STROKE else LIGHT_STROKE
    fun text(dark: Boolean) = if (dark) DARK_TEXT else LIGHT_TEXT
    fun muted(dark: Boolean) = if (dark) DARK_MUTED else LIGHT_MUTED
    fun emberSoft(dark: Boolean) =
        if (dark) EMBER_SOFT_DARK else EMBER_SOFT_LIGHT

    /** Time-aware home greeting; hour is 0..23 local time. */
    fun greeting(hour: Int): String = when (hour.coerceIn(0, 23)) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Up late? Browse light."
    }

    /** Stagger delay for the [index]-th home section, capped. */
    fun staggerDelayMs(index: Int): Long =
        (index.coerceAtLeast(0) * ANIM_STAGGER_MS).coerceAtMost(280L)

    /** Phoenix-style home feed tabs (underline selector). */
    val FEED_TABS = listOf("For you", "Short video", "Football", "Novel", "Politics")

    /** Keyword filter for a feed tab; null = show everything. */
    fun feedKeywords(tab: String): List<String>? = when (tab) {
        "Football" -> listOf("football", "soccer", "premier league", "arsenal",
            "chelsea", "liverpool", "manchester", "super eagles", "nigeria vs",
            "champions league", "goal", "striker", "transfer")
        "Politics" -> listOf("president", "senate", "governor", "election",
            "tinubu", "assembly", "minister", "politic", "court", "party")
        "Novel" -> listOf("novel", "book", "author", "story", "chapter", "literature")
        else -> null
    }

    fun feedMatches(tab: String, title: String, source: String): Boolean {
        val keys = feedKeywords(tab) ?: return true
        val hay = (title + " " + source).lowercase()
        return keys.any { it in hay }
    }

    data class EmptyState(val icon: String, val title: String, val body: String)

    fun emptyState(kind: String): EmptyState = when (kind) {
        "downloads" -> EmptyState(
            "⬇", "Nothing downloading yet",
            "Play a video on any page and tap the orange download button, " +
                "or tap a download link. Files land here with pause & resume.",
        )
        "history" -> EmptyState(
            "🕘", "No history yet",
            "Pages you visit will show up here so you can jump back fast.",
        )
        "bookmarks" -> EmptyState(
            "🔖", "No bookmarks yet",
            "Open a page, tap ⋮ and choose Bookmark. Favourites live here.",
        )
        "files" -> EmptyState(
            "📁", "No files yet",
            "Downloads and saved WhatsApp statuses will appear here.",
        )
        "status" -> EmptyState(
            "💬", "No statuses found",
            "View some statuses in WhatsApp first, then pull Refresh here.",
        )
        "news" -> EmptyState(
            "📰", "News is offline",
            "No connection and nothing saved yet. Reconnect and tap Retry.",
        )
        "videos" -> EmptyState(
            "🎬", "No videos loaded",
            "Short videos need internet the first time. Reconnect and tap Retry.",
        )
        "shortcuts" -> EmptyState(
            "＋", "No shortcuts yet",
            "Add your most-visited sites for one-tap access.",
        )
        else -> EmptyState("🔥", "Nothing here yet", "Come back after browsing a bit.")
    }
}
