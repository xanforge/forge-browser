package com.xanforge.forgebrowser

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast
import com.xanforge.forgebrowser.core.HistoryRules
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Persistent history + bookmarks with search and delete. */
class HistoryActivity : Activity() {

    private var showBookmarks = false
    private lateinit var listView: ListView
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var searchInput: EditText
    private var currentUrls: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Prefs.settings(this)
        Ui.styleList(this, settings.theme)
        title = "History & bookmarks"

        val root = Ui.column(this, settings.theme).apply {
            setPadding(Ui.dp(this@HistoryActivity, 16), Ui.dp(this@HistoryActivity, 12),
                Ui.dp(this@HistoryActivity, 16), Ui.dp(this@HistoryActivity, 8))
        }
        root.addView(Ui.label(this, "History & bookmarks", settings.theme, 24f))
        val tabsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val historyBtn = Ui.button(this, "🕘 History", settings.theme) {
            showBookmarks = false; render()
        }
        val bookmarksBtn = Ui.button(this, "🔖 Bookmarks", settings.theme) {
            showBookmarks = true; render()
        }
        val clearBtn = Ui.button(this, "🧹 Clear", settings.theme) {
            if (showBookmarks) {
                Stores.saveBookmarks(this@HistoryActivity, emptyList())
            } else {
                Stores.saveHistory(this@HistoryActivity, emptyList())
            }
            render()
        }
        listOf(historyBtn, bookmarksBtn, clearBtn).forEach {
            it.layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f,
            ).apply { rightMargin = Ui.dp(this@HistoryActivity, 8) }
        }
        tabsRow.addView(historyBtn); tabsRow.addView(bookmarksBtn); tabsRow.addView(clearBtn)
        root.addView(tabsRow)

        searchInput = EditText(this).apply {
            hint = "⌕  Search history & bookmarks"
            isSingleLine = true
            background = Ui.rounded(this@HistoryActivity, Ui.raised(settings.theme),
                com.xanforge.forgebrowser.core.UiDesign.RADIUS_PILL, Ui.stroke(settings.theme))
            setPadding(Ui.dp(this@HistoryActivity, 16), Ui.dp(this@HistoryActivity, 12),
                Ui.dp(this@HistoryActivity, 16), Ui.dp(this@HistoryActivity, 12))
            setTextColor(Ui.text(settings.theme))
            setHintTextColor(Ui.muted(settings.theme))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) = render()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        root.addView(searchInput)

        listView = ListView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f,
            )
            setBackgroundColor(Ui.bg(settings.theme))
            divider = null
        }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            val url = currentUrls.getOrNull(position) ?: return@setOnItemClickListener
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .setData(android.net.Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
            finish()
        }
        listView.setOnItemLongClickListener { _, _, position, _ ->
            val url = currentUrls.getOrNull(position) ?: return@setOnItemLongClickListener true
            AlertDialog.Builder(this)
                .setTitle(url)
                .setItems(arrayOf("Open", "Delete")) { _, which ->
                    if (which == 0) {
                        listView.performItemClick(null, position, position.toLong())
                    } else {
                        if (showBookmarks) {
                            Stores.saveBookmarks(
                                this,
                                Stores.bookmarks(this).filterNot { it.url == url },
                            )
                        } else {
                            Stores.saveHistory(
                                this,
                                Stores.history(this).filterNot { it.url == url },
                            )
                        }
                        Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
                        render()
                    }
                }
                .show()
            true
        }
        root.addView(listView)
        root.addView(Ui.smallLabel(this, "Tap to open · long-press to delete", settings.theme))
        setContentView(root)
        render()
    }

    private fun render() {
        val query = searchInput.text.toString()
        val fmt = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
        val rows: List<Pair<String, String>> = if (showBookmarks) {
            Stores.bookmarks(this)
                .filter {
                    query.isBlank() || it.title.lowercase().contains(query.lowercase()) ||
                        it.url.lowercase().contains(query.lowercase())
                }
                .map { "🔖 ${it.title}\n${it.url}" to it.url }
        } else {
            HistoryRules.search(Stores.history(this), query)
                .map { "${it.title}\n${it.url} · ${fmt.format(Date(it.visitedAtMs))}" to it.url }
        }
        currentUrls = rows.map { it.second }
        adapter.clear()
        adapter.addAll(
            if (rows.isEmpty()) {
                com.xanforge.forgebrowser.core.UiDesign
                    .emptyState(if (showBookmarks) "bookmarks" else "history")
                    .let { listOf("${it.icon}  ${it.title}\n\n${it.body}") }
            } else rows.map { it.first },
        )
        adapter.notifyDataSetChanged()
    }

    companion object {
        const val EXTRA_OPEN_URL = "open_url"
    }
}
