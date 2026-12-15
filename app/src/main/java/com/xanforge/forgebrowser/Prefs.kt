package com.xanforge.forgebrowser

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.MotionEvent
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
import com.xanforge.forgebrowser.core.DynamicTheme
import com.xanforge.forgebrowser.core.SiteStats
import com.xanforge.forgebrowser.core.UiDesign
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
        val p = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val all = (p.getStringSet("status_trees", emptySet()) ?: emptySet()) + uri
        p.edit().putString("status_tree", uri)
            .putStringSet("status_trees", all).apply()
    }

    /** All remembered .Statuses folders (WhatsApp + Business …). */
    fun statusTreeUris(ctx: Context): List<String> {
        val p = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val set = p.getStringSet("status_trees", emptySet()) ?: emptySet()
        val single = p.getString("status_tree", null)
        return (set + listOfNotNull(single)).distinct()
    }

    fun filesTreeUri(ctx: Context): String? =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString("files_tree", null)

    fun saveFilesTreeUri(ctx: Context, uri: String) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("files_tree", uri).apply()
    }

    // ---- PIN / app lock (hash only) ----
    fun pinHash(ctx: Context): String? =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString("pin_hash", null)
    fun pinSalt(ctx: Context): String =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString("pin_salt", "forge") ?: "forge"
    fun savePin(ctx: Context, hash: String?, salt: String) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("pin_hash", hash).putString("pin_salt", salt).apply()
    }

    // ---- Clipboard history (manual saves only) ----
    fun clips(ctx: Context): List<String> =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString("clips", "").orEmpty().lines().filter { it.isNotBlank() }
    fun saveClips(ctx: Context, clips: List<String>) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("clips", clips.take(30).joinToString("\n")).apply()
    }

    // ---- Per-site visit counts (data/battery estimate base) ----
    fun siteVisits(ctx: Context): Map<String, Int> = SiteStats.decode(
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString("site_visits", "").orEmpty(),
    )
    fun bumpSiteVisit(ctx: Context, host: String) {
        if (host.isBlank()) return
        val counts = siteVisits(ctx).toMutableMap()
        counts[host] = (counts[host] ?: 0) + 1
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("site_visits", SiteStats.encode(counts)).apply()
    }

    // ---- Local tools (price/expense/habit raw codecs) ----
    fun localTool(ctx: Context, key: String): String =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString("tool_$key", "").orEmpty()
    fun saveLocalTool(ctx: Context, key: String, raw: String) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("tool_$key", raw).apply()
    }
    fun accentName(ctx: Context): String? =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString("accent", null)
    fun saveAccentName(ctx: Context, name: String) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("accent", name).apply()
    }

    // ---- Monetization entitlement (v0.3.1 AdMob) ----

    /** Permanent Pro flag (future Play Billing / license key). */
    fun isPro(ctx: Context): Boolean =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getBoolean("pro", false)

    /** Pro interest flag, on-device only (Pro is not on sale yet). */
    fun proWaitlist(ctx: Context): Boolean =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getBoolean("pro_waitlist", false)

    fun saveProWaitlist(ctx: Context, interested: Boolean) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("pro_waitlist", interested).apply()
    }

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

/** Forge theme colours + view helpers (no AndroidX, programmatic UI).
 *  v0.3.4: layered warm surfaces, ember gradient, rounded cards/pills,
 *  press + fade motion, designed empty states. Tokens live in
 *  core/UiDesign so dark/light cannot drift apart. */
object Ui {
    // Accent theme (mutable; set from Prefs on launch).
    var ORANGE: Int = UiDesign.EMBER_START
    var AMBER: Int = UiDesign.EMBER_END

    fun isDark(theme: AppTheme): Boolean = DynamicTheme.resolve(
        theme, java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
    ) == AppTheme.FORGE_DARK
    private fun dark(theme: AppTheme) = isDark(theme)
    fun bg(theme: AppTheme): Int = UiDesign.bg(dark(theme))
    fun surface(theme: AppTheme): Int = UiDesign.surface(dark(theme))
    fun raised(theme: AppTheme): Int = UiDesign.raised(dark(theme))
    fun stroke(theme: AppTheme): Int = UiDesign.stroke(dark(theme))
    fun text(theme: AppTheme): Int = UiDesign.text(dark(theme))
    fun muted(theme: AppTheme): Int = UiDesign.muted(dark(theme))
    fun emberSoft(theme: AppTheme): Int = UiDesign.emberSoft(dark(theme))
    fun incognitoBg(): Int = UiDesign.INCOGNITO_BG
    fun incognitoSurface(): Int = UiDesign.INCOGNITO_SURFACE

    fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()

    /** Rounded filled drawable with optional hairline stroke. */
    fun rounded(ctx: Context, fill: Int, radiusDp: Int, strokeColor: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setColor(fill)
            if (strokeColor != null) setStroke(maxOf(1, dp(ctx, 1)), strokeColor)
        }

    /** Ember brand gradient (hero, FAB, primary buttons). */
    fun emberGradient(ctx: Context, radiusDp: Int): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(ORANGE, AMBER),
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(ctx, radiusDp).toFloat()
        }

    /** Premium layered surface: subtle top-light gradient + hairline. */
    fun surfaceGradient(ctx: Context, theme: AppTheme, radiusDp: Int): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(raised(theme), surface(theme)),
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setStroke(maxOf(1, dp(ctx, 1)), stroke(theme))
        }

    /** Full-page ambient gradient (warm ember tint fading down). */
    fun pageGradient(theme: AppTheme): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(UiDesign.bgGradientEnd(dark(theme)), bg(theme)),
        ).apply { shape = GradientDrawable.RECTANGLE }

    fun glass(ctx: Context, theme: AppTheme, radiusDp: Int): GradientDrawable =
        rounded(ctx, UiDesign.glass(dark(theme)), radiusDp, stroke(theme))

    fun card(ctx: Context, theme: AppTheme, radiusDp: Int = UiDesign.RADIUS_CARD): GradientDrawable =
        surfaceGradient(ctx, theme, radiusDp)

    /** Small premium chip (status / filter / pass). */
    fun chip(ctx: Context, text: String, theme: AppTheme, selected: Boolean = false): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            if (selected) {
                setTextColor(Color.WHITE)
                background = emberGradient(ctx, UiDesign.RADIUS_PILL)
                elevation = dp(ctx, 3).toFloat()
            } else {
                setTextColor(text(theme))
                background = glass(ctx, theme, UiDesign.RADIUS_PILL)
            }
            setPadding(dp(ctx, 16), dp(ctx, 9), dp(ctx, 16), dp(ctx, 9))
            addPressScale(this)
        }

    /** Card background + ripple press feedback. */
    fun pressable(ctx: Context, theme: AppTheme, radiusDp: Int = UiDesign.RADIUS_CARD): RippleDrawable =
        RippleDrawable(
            ColorStateList.valueOf(
                Color.argb(if (dark(theme)) 46 else 32, 255, 143, 0),
            ),
            card(ctx, theme, radiusDp),
            rounded(ctx, Color.WHITE, radiusDp),
        )

    /** Subtle scale-down while touched; never blocks the click. */
    fun addPressScale(view: View) {
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.performHapticFeedback(
                        android.view.HapticFeedbackConstants.KEYBOARD_TAP,
                    )
                    v.animate()
                    .scaleX(UiDesign.PRESS_SCALE).scaleY(UiDesign.PRESS_SCALE)
                    .setDuration(UiDesign.ANIM_PRESS_MS).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate()
                    .scaleX(1f).scaleY(1f)
                    .setDuration(UiDesign.ANIM_PRESS_MS).start()
            }
            false
        }
    }

    /** Fade + rise entrance, staggered by section index. */
    fun fadeIn(view: View, index: Int = 0) {
        view.alpha = 0f
        view.translationY = 18f
        view.animate().alpha(1f).translationY(0f)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
            .setStartDelay(UiDesign.staggerDelayMs(index))
            .setDuration(UiDesign.ANIM_FADE_MS).start()
    }

    /** Springy entrance: scale + fade with overshoot. */
    fun springIn(view: View, index: Int = 0) {
        view.alpha = 0f
        view.scaleX = 0.92f; view.scaleY = 0.92f
        view.translationY = 24f
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
            .setInterpolator(android.view.animation.OvershootInterpolator(1.4f))
            .setStartDelay(UiDesign.staggerDelayMs(index))
            .setDuration(340L).start()
    }

    /** Skeleton shimmer: gentle alpha pulse until content replaces it. */
    fun shimmer(view: View) {
        view.alpha = 0.45f
        view.animate().alpha(0.85f).setDuration(650L)
            .setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())
            .withEndAction {
                if (view.parent != null) {
                    view.animate().alpha(0.45f).setDuration(650L)
                        .withEndAction { if (view.parent != null) shimmer(view) }
                        .start()
                }
            }.start()
    }

    fun label(ctx: Context, text: String, theme: AppTheme, size: Float = 16f): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = size
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(text(theme))
            setPadding(dp(ctx, 4), dp(ctx, 14), dp(ctx, 4), dp(ctx, 6))
        }

    /** Section header: title left, optional action text right. */
    fun sectionHeader(
        ctx: Context, title: String, theme: AppTheme,
        action: String? = null, onAction: (() -> Unit)? = null,
    ): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        // Clear demarcation: ember tick, title, hairline rule to action.
        background = rounded(ctx, emberSoft(theme), UiDesign.RADIUS_CHIP, stroke(theme))
        setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            topMargin = dp(ctx, UiDesign.SPACE_SECTION)
            bottomMargin = dp(ctx, 10)
        }
        addView(View(ctx).apply {
            background = emberGradient(ctx, UiDesign.RADIUS_PILL)
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 4), dp(ctx, 20))
                .apply { rightMargin = dp(ctx, 10) }
        })
        addView(TextView(ctx).apply {
            text = title
            textSize = 17f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(text(theme))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (action != null && onAction != null) {
            addView(TextView(ctx).apply {
                text = action
                textSize = 13f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(ORANGE)
                setPadding(dp(ctx, 12), dp(ctx, 6), dp(ctx, 4), dp(ctx, 6))
                background = rounded(ctx, emberSoft(theme), UiDesign.RADIUS_PILL)
                setOnClickListener { onAction() }
            })
        }
    }

    fun smallLabel(ctx: Context, text: String, theme: AppTheme): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = 13f
            setTextColor(muted(theme))
            setLineSpacing(0f, 1.25f)
            setPadding(dp(ctx, 4), dp(ctx, 2), dp(ctx, 4), dp(ctx, 8))
        }

    /** Pill button; primary = ember gradient, else raised surface. */
    fun button(
        ctx: Context, text: String, theme: AppTheme? = null,
        primary: Boolean = false, onClick: () -> Unit,
    ): Button = Button(ctx).apply {
        this.text = text
        isAllCaps = false
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        minHeight = dp(ctx, 44)
        setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 16), dp(ctx, 8))
        if (primary) {
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = emberGradient(ctx, UiDesign.RADIUS_PILL)
            elevation = dp(ctx, UiDesign.ELEV_RAISED).toFloat()
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                outlineSpotShadowColor = ORANGE
                outlineAmbientShadowColor = ORANGE
            }
        } else if (theme != null) {
            setTextColor(text(theme))
            background = pressable(ctx, theme, UiDesign.RADIUS_PILL)
            elevation = dp(ctx, 1).toFloat()
        }
        addPressScale(this)
        setOnClickListener { onClick() }
    }

    /** Designed empty state card (icon, title, guidance, optional CTA). */
    fun emptyState(
        ctx: Context, kind: String, theme: AppTheme,
        cta: String? = null, onCta: (() -> Unit)? = null,
    ): LinearLayout {
        val e = UiDesign.emptyState(kind)
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = card(ctx, theme)
            elevation = dp(ctx, UiDesign.ELEV_CARD).toFloat()
            setPadding(dp(ctx, 24), dp(ctx, 28), dp(ctx, 24), dp(ctx, 28))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(ctx, 8); bottomMargin = dp(ctx, 8) }
            addView(TextView(ctx).apply {
                text = e.icon; textSize = 34f; gravity = Gravity.CENTER
                background = rounded(ctx, emberSoft(theme), UiDesign.RADIUS_PILL)
                setPadding(dp(ctx, 18), dp(ctx, 12), dp(ctx, 18), dp(ctx, 12))
            })
            addView(TextView(ctx).apply {
                text = e.title; textSize = 17f; gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(text(theme))
                setPadding(0, dp(ctx, 14), 0, dp(ctx, 6))
            })
            addView(TextView(ctx).apply {
                text = e.body; textSize = 13.5f; gravity = Gravity.CENTER
                setTextColor(muted(theme)); setLineSpacing(0f, 1.35f)
            })
            if (cta != null && onCta != null) {
                addView(button(ctx, cta, theme, primary = true, onClick = onCta).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(ctx, 16) }
                })
            }
            fadeIn(this)
        }
    }

    fun column(ctx: Context, theme: AppTheme): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = pageGradient(theme)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

    fun styleList(activity: Activity, theme: AppTheme) {
        activity.window.statusBarColor = bg(theme)
        activity.window.navigationBarColor = surface(theme)
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            var flags = activity.window.decorView.systemUiVisibility
            flags = if (dark(theme)) {
                flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            } else {
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            }
            activity.window.decorView.systemUiVisibility = flags
        }
    }

    fun divider(ctx: Context, theme: AppTheme): View = View(ctx).apply {
        setBackgroundColor(stroke(theme))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, dp(ctx, 1)),
        ).apply { topMargin = dp(ctx, 6); bottomMargin = dp(ctx, 6) }
    }
}
