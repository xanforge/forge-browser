package com.xanforge.forgebrowser

import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.xanforge.forgebrowser.core.AppTheme
import com.xanforge.forgebrowser.core.ClearCategory
import com.xanforge.forgebrowser.core.ClearDataRules
import com.xanforge.forgebrowser.core.ClearRange
import com.xanforge.forgebrowser.core.UiDesign
import java.io.File

/**
 * Clear browsing data picker (v0.3.4): tick exactly what to clear —
 * history / cookies / cache / download history / bookmarks / reading
 * list / site settings / suggestions — plus a time range for history.
 * Nothing clears that was not ticked; destructive extras start unticked.
 */
object ClearDataDialog {

    fun show(ctx: Context, theme: AppTheme, clearWebCache: () -> Unit) {
        val selected = ClearDataRules.defaultSelection().toMutableSet()
        var range = ClearRange.ALL_TIME

        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20), Ui.dp(ctx, 8), Ui.dp(ctx, 20), Ui.dp(ctx, 4))
        }
        column.addView(TextView(ctx).apply {
            text = "Tick what to clear. Unticked items are kept."
            textSize = 13.5f
            setTextColor(Ui.muted(theme))
            setPadding(0, 0, 0, Ui.dp(ctx, 10))
        })

        val summary = TextView(ctx).apply {
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Ui.ORANGE)
            background = Ui.rounded(ctx, Ui.emberSoft(theme), UiDesign.RADIUS_CHIP)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 9), Ui.dp(ctx, 12), Ui.dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = Ui.dp(ctx, 12) }
        }
        fun refreshSummary() {
            summary.text = ClearDataRules.summary(selected, range)
        }

        for (category in ClearCategory.entries) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = Ui.card(ctx, theme, UiDesign.RADIUS_CHIP)
                setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 8), Ui.dp(ctx, 12), Ui.dp(ctx, 8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = Ui.dp(ctx, 8) }
            }
            val check = CheckBox(ctx).apply {
                isChecked = category in selected
                buttonTintList = android.content.res.ColorStateList.valueOf(Ui.ORANGE)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selected += category else selected -= category
                    refreshSummary()
                }
            }
            row.addView(check)
            val texts = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f,
                )
                addView(TextView(ctx).apply {
                    text = category.label
                    textSize = 15.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(Ui.text(theme))
                })
                addView(TextView(ctx).apply {
                    text = category.description
                    textSize = 12.5f
                    setTextColor(Ui.muted(theme))
                })
            }
            row.addView(texts)
            row.setOnClickListener { check.isChecked = !check.isChecked }
            column.addView(row)
        }

        column.addView(Ui.sectionHeader(ctx, "Time range (history)", theme))
        val radios = RadioGroup(ctx).apply { orientation = RadioGroup.HORIZONTAL }
        for (r in ClearRange.entries) {
            radios.addView(RadioButton(ctx).apply {
                text = r.label
                textSize = 13.5f
                setTextColor(Ui.text(theme))
                buttonTintList = android.content.res.ColorStateList.valueOf(Ui.ORANGE)
                isChecked = r == range
                setOnCheckedChangeListener { _, checked ->
                    if (checked) { range = r; refreshSummary() }
                }
            })
        }
        column.addView(radios)
        column.addView(summary)
        refreshSummary()

        val dialog = AlertDialog.Builder(ctx)
            .setTitle("🧹 Clear browsing data")
            .setView(ScrollView(ctx).apply { addView(column) })
            .setPositiveButton("Clear selected", null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (selected.isEmpty()) {
                    Toast.makeText(ctx, "Tick at least one item to clear",
                        Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val done = performClear(ctx, selected, range, clearWebCache)
                Toast.makeText(ctx, "Cleared: $done", Toast.LENGTH_LONG).show()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    /** Clear only [selected]; returns a short list of what was cleared. */
    fun performClear(
        ctx: Context,
        selected: Set<ClearCategory>,
        range: ClearRange,
        clearWebCache: () -> Unit,
    ): String {
        val done = mutableListOf<String>()
        if (ClearCategory.HISTORY in selected ||
            ClearCategory.SEARCH_SUGGESTIONS in selected
        ) {
            val kept = ClearDataRules.historyAfterClear(
                Stores.history(ctx), range, System.currentTimeMillis(),
            )
            Stores.saveHistory(ctx, kept)
            done += "history"
        }
        if (ClearCategory.COOKIES in selected) {
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
            done += "cookies & site data"
        }
        if (ClearCategory.CACHE in selected) {
            clearWebCache()
            runCatching { ctx.cacheDir.deleteRecursively() }
            done += "cache"
        }
        if (ClearCategory.DOWNLOADS in selected) {
            // History/list only: finished tasks removed, files kept.
            DownloadEngine.queue.all()
                .filter {
                    it.state == com.xanforge.forgebrowser.core.DownloadState.COMPLETED ||
                        it.state == com.xanforge.forgebrowser.core.DownloadState.FAILED ||
                        it.state == com.xanforge.forgebrowser.core.DownloadState.CANCELLED
                }
                .forEach { DownloadEngine.queue.remove(it.id) }
            done += "download history (files kept)"
        }
        if (ClearCategory.BOOKMARKS in selected) {
            Stores.saveBookmarks(ctx, emptyList())
            done += "bookmarks"
        }
        if (ClearCategory.READING_LIST in selected) {
            Stores.saveReadingList(ctx, emptyList())
            runCatching {
                File(ctx.filesDir, "offline").listFiles()
                    ?.forEach { it.delete() }
            }
            done += "reading list & saved pages"
        }
        if (ClearCategory.SITE_SETTINGS in selected) {
            Stores.saveSiteSettings(ctx, emptyList())
            done += "site settings"
        }
        return done.joinToString(", ")
    }
}
