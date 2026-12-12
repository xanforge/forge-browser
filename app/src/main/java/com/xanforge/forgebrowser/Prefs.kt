package com.xanforge.forgebrowser

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.xanforge.forgebrowser.core.AppSettingsModel
import com.xanforge.forgebrowser.core.DownloadPassState
import com.xanforge.forgebrowser.core.InterstitialPolicy
import com.xanforge.forgebrowser.core.AppTheme
import com.xanforge.forgebrowser.core.Bookmark
import com.xanforge.forgebrowser.core.DialRules
import com.xanforge.forgebrowser.core.HistoryEntry
import com.xanforge.forgebrowser.core.ClosedTab
import com.xanforge.forgebrowser.core.ReadingItem
import com.xanforge.forgebrowser.core.ReadingListRules
import com.xanforge.forgebrowser.core.SearchEngine
import com.xanforge.forgebrowser.core.SiteSettings
import com.xanforge.forgebrowser.core.SiteSettingsRules
import com.xanforge.forgebrowser.core.SpeedDial
import com.xanforge.forgebrowser.core.StoreCodec
import java.io.File

/** SharedPreferences-backed settings + private-file stores. */
object Prefs {
    private const val NAME = "forge_settings"

    fun settings(ctx: Context): AppSettingsModel {
        val p = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        return AppSettingsModel(
            adBlockEnabled = p.getBoolean("adblock", true),
            adBlockAllowlist = p.getStringSet("adblock_allow", emptySet()) ?: emptySet(),
            blockedCount = p.getLong("blocked_count", 0L),
            dataSaver = p.getBoolean("data_saver", false),
            blockImages = p.getBoolean("block_images", false),
            javaScriptEnabled = p.getBoolean("javascript", true),
            cookiesEnabled = p.getBoolean("cookies", true),
            popupsBlocked = p.getBoolean("popups_blocked", true),
            doNotTrack = p.getBoolean("dnt", false),
            desktopMode = p.getBoolean("desktop", false),
            searchEngine = runCatching {
                SearchEngine.valueOf(p.getString("engine", null) ?: "DUCKDUCKGO")
            }.getOrDefault(SearchEngine.DUCKDUCKGO),
            theme = runCatching {
                AppTheme.valueOf(p.getString("theme", null) ?: "FORGE_DARK")
            }.getOrDefault(AppTheme.FORGE_DARK),
            textZoomPercent = p.getInt("text_zoom", 100),
            externalDownloadManager = p.getBoolean("external_dm", false),
            restoreSession = p.getBoolean("restore_session", true),
            wifiOnlyDownloads = p.getBoolean("wifi_only", false),
            forceDarkWeb = p.getBoolean("force_dark_web", false),
            zoomControls = p.getBoolean("zoom_controls", false),
            safeBrowsing = p.getBoolean("safe_browsing", true),
            omniboxSuggestions = p.getBoolean("omnibox_suggestions", true),
            searchSuggestions = p.getBoolean("search_suggestions", true),
        )
    }

    fun save(ctx: Context, s: AppSettingsModel) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("adblock", s.adBlockEnabled)
            .putStringSet("adblock_allow", s.adBlockAllowlist)
            .putLong("blocked_count", s.blockedCount)
            .putBoolean("data_saver", s.dataSaver)
            .putBoolean("block_images", s.blockImages)
            .putBoolean("javascript", s.javaScriptEnabled)
            .putBoolean("cookies", s.cookiesEnabled)
            .putBoolean("popups_blocked", s.popupsBlocked)
            .putBoolean("dnt", s.doNotTrack)
            .putBoolean("desktop", s.desktopMode)
            .putString("engine", s.searchEngine.name)
            .putString("theme", s.theme.name)
            .putInt("text_zoom", s.textZoomPercent)
            .putBoolean("external_dm", s.externalDownloadManager)
            .putBoolean("restore_session", s.restoreSession)
            .putBoolean("wifi_only", s.wifiOnlyDownloads)
            .putBoolean("force_dark_web", s.forceDarkWeb)
            .putBoolean("zoom_controls", s.zoomControls)
            .putBoolean("safe_browsing", s.safeBrowsing)
            .putBoolean("omnibox_suggestions", s.omniboxSuggestions)
            .putBoolean("search_suggestions", s.searchSuggestions)
            .apply()
    }

    fun bumpBlocked(ctx: Context) {
        val p = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        p.edit().putLong("blocked_count", p.getLong("blocked_count", 0L) + 1).apply()
    }

    fun statusTreeUri(ctx: Context): String? =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString("status_tree", null)

    fun saveStatusTreeUri(ctx: Context, uri: String) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("status_tree", uri).apply()
    }

    fun filesTreeUri(ctx: Context): String? =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString("files_tree", null)

    fun saveFilesTreeUri(ctx: Context, uri: String) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("files_tree", uri).apply()
    }

    // ---- Monetization entitlement (v0.3.1 AdMob) ----

    /** Permanent Pro flag (future Play Billing / license key). */
    fun isPro(ctx: Context): Boolean =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getBoolean("pro", false)

    fun downloadPass(ctx: Context): DownloadPassState {
        val p = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        return DownloadPassState(
            rewardsEarned = p.getInt("reward_counter", 0),
            passExpiryMs = p.getLong("download_pass_expiry", 0L),
        )
    }

    fun saveDownloadPass(ctx: Context, state: DownloadPassState) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putInt("reward_counter", state.rewardsEarned)
            .putLong("download_pass_expiry", state.passExpiryMs)
            .apply()
    }

    fun lastRewardUnlockMs(ctx: Context): Long =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getLong("last_reward_unlock", 0L)

    fun saveLastRewardUnlockMs(ctx: Context, ms: Long) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putLong("last_reward_unlock", ms).apply()
    }

    fun interstitialState(ctx: Context): InterstitialPolicy.State {
        val p = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        return InterstitialPolicy.State(
            lastShownMs = p.getLong("interstitial_last", 0L),
            shownToday = p.getInt("interstitial_count", 0),
            dayKey = p.getLong("interstitial_day", 0L),
        )
    }

    fun saveInterstitialState(ctx: Context, state: InterstitialPolicy.State) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putLong("interstitial_last", state.lastShownMs)
            .putInt("interstitial_count", state.shownToday)
            .putLong("interstitial_day", state.dayKey)
            .apply()
    }

    fun cachedHeadlines(ctx: Context): String =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString("headlines_cache", "") ?: ""

    fun saveHeadlines(ctx: Context, text: String) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("headlines_cache", text).apply()
    }

    // Home feeds (news + short videos): cached items + fetch time.
    fun feedCache(ctx: Context, key: String): Pair<String, Long> {
        val p = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        return (p.getString(key, "") ?: "") to p.getLong(key + "_at", 0L)
    }

    fun saveFeedCache(ctx: Context, key: String, text: String, fetchedAtMs: Long) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString(key, text).putLong(key + "_at", fetchedAtMs).apply()
    }
}

/** History / bookmarks / speed-dial / session persisted to private files. */
object Stores {
    private fun file(ctx: Context, name: String) = File(ctx.filesDir, name)

    private fun read(ctx: Context, name: String): String =
        runCatching { file(ctx, name).readText() }.getOrDefault("")

    private fun write(ctx: Context, name: String, text: String) {
        runCatching { file(ctx, name).writeText(text) }
    }

    fun history(ctx: Context): List<HistoryEntry> =
        StoreCodec.decodeHistory(read(ctx, "history.tsv"))

    fun saveHistory(ctx: Context, entries: List<HistoryEntry>) =
        write(ctx, "history.tsv", StoreCodec.encodeHistory(entries))

    fun bookmarks(ctx: Context): List<Bookmark> =
        StoreCodec.decodeBookmarks(read(ctx, "bookmarks.tsv"))

    fun saveBookmarks(ctx: Context, items: List<Bookmark>) =
        write(ctx, "bookmarks.tsv", StoreCodec.encodeBookmarks(items))

    fun dials(ctx: Context): List<SpeedDial> {
        val f = file(ctx, "dials.tsv")
        if (!f.exists()) {
            saveDials(ctx, DialRules.DEFAULTS)
            return DialRules.DEFAULTS
        }
        return StoreCodec.decodeDials(read(ctx, "dials.tsv"))
    }

    fun saveDials(ctx: Context, items: List<SpeedDial>) =
        write(ctx, "dials.tsv", StoreCodec.encodeDials(items))

    fun session(ctx: Context): List<String> =
        StoreCodec.decodeSession(read(ctx, "session.txt"))

    fun saveSession(ctx: Context, urls: List<String>) =
        write(ctx, "session.txt", StoreCodec.encodeSession(urls))

    // v0.3 stores
    fun readingList(ctx: Context): List<ReadingItem> =
        ReadingListRules.decode(read(ctx, "reading.tsv"))

    fun saveReadingList(ctx: Context, items: List<ReadingItem>) =
        write(ctx, "reading.tsv", ReadingListRules.encode(items))

    fun siteSettings(ctx: Context): List<SiteSettings> =
        SiteSettingsRules.decode(read(ctx, "site_settings.tsv"))

    fun saveSiteSettings(ctx: Context, items: List<SiteSettings>) =
        write(ctx, "site_settings.tsv", SiteSettingsRules.encode(items))

    fun closedTabs(ctx: Context): List<ClosedTab> =
        read(ctx, "closed_tabs.tsv").lines().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 3 || parts[0].isBlank()) null
            else ClosedTab(
                StoreCodec.unescape(parts[0]), StoreCodec.unescape(parts[1]),
                parts[2].toLongOrNull() ?: 0L,
            )
        }

    fun saveClosedTabs(ctx: Context, items: List<ClosedTab>) =
        write(
            ctx, "closed_tabs.tsv",
            items.joinToString("\n") {
                "${StoreCodec.escape(it.url)}\t${StoreCodec.escape(it.title)}\t${it.closedAtMs}"
            },
        )
}

/** Forge theme colours + tiny view helpers (no AndroidX, programmatic UI). */
object Ui {
    val ORANGE: Int = Color.rgb(230, 81, 0)

    fun bg(theme: AppTheme): Int = when (theme) {
        AppTheme.FORGE_DARK -> Color.rgb(22, 22, 26)
        AppTheme.LIGHT -> Color.rgb(250, 250, 250)
    }

    fun surface(theme: AppTheme): Int = when (theme) {
        AppTheme.FORGE_DARK -> Color.rgb(36, 36, 44)
        AppTheme.LIGHT -> Color.WHITE
    }

    fun text(theme: AppTheme): Int = when (theme) {
        AppTheme.FORGE_DARK -> Color.rgb(240, 240, 240)
        AppTheme.LIGHT -> Color.rgb(24, 24, 24)
    }

    fun muted(theme: AppTheme): Int = when (theme) {
        AppTheme.FORGE_DARK -> Color.rgb(170, 170, 180)
        AppTheme.LIGHT -> Color.rgb(100, 100, 100)
    }

    fun incognitoBg(): Int = Color.rgb(42, 32, 64)

    fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()

    fun label(ctx: Context, text: String, theme: AppTheme, size: Float = 16f): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = size
            setTextColor(text(theme))
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 4))
        }

    fun smallLabel(ctx: Context, text: String, theme: AppTheme): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = 13f
            setTextColor(muted(theme))
            setPadding(dp(ctx, 12), dp(ctx, 2), dp(ctx, 12), dp(ctx, 8))
        }

    fun button(ctx: Context, text: String, onClick: () -> Unit): Button =
        Button(ctx).apply {
            this.text = text
            isAllCaps = false
            setOnClickListener { onClick() }
        }

    fun column(ctx: Context, theme: AppTheme): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg(theme))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

    fun styleList(activity: Activity, theme: AppTheme) {
        activity.window.statusBarColor = surface(theme)
        activity.window.navigationBarColor = surface(theme)
    }

    fun divider(ctx: Context, theme: AppTheme): View = View(ctx).apply {
        setBackgroundColor(muted(theme))
        alpha = 0.3f
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 2,
        )
    }
}
