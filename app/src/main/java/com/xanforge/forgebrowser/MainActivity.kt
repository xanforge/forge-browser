package com.xanforge.forgebrowser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.xanforge.forgebrowser.core.AdBlock
import com.xanforge.forgebrowser.core.AppSettingsModel
import com.xanforge.forgebrowser.core.BookmarkRules
import com.xanforge.forgebrowser.core.DialRules
import com.xanforge.forgebrowser.core.DownloadHeaders
import com.xanforge.forgebrowser.core.FileNames
import com.xanforge.forgebrowser.core.HistoryEntry
import com.xanforge.forgebrowser.core.HistoryRules
import com.xanforge.forgebrowser.core.MediaCandidate
import com.xanforge.forgebrowser.core.MediaSniffer
import com.xanforge.forgebrowser.core.MediaSource
import com.xanforge.forgebrowser.core.MediaType
import com.xanforge.forgebrowser.core.MonetizationConfig
import com.xanforge.forgebrowser.core.ReaderText
import com.xanforge.forgebrowser.core.RssParser
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Forge Browser shell v0.2: Phoenix-style downloader/status/home +
 * Titanium-style privacy/reader/controls, in a lightweight WebView app.
 *
 * Always-on video detection: whenever playable media is detected —
 * network requests, DOM scanning, og:video — a floating download
 * button appears with a count badge.
 *
 * Boundary: only media the page openly serves. No DRM circumvention,
 * no signature-cipher cracking, no login/paywall bypass, no YouTube
 * downloading (Google policy — same as Phoenix). Protected streams
 * are labelled honestly in the picker.
 */
class MainActivity : Activity() {

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0
    private lateinit var settings: AppSettingsModel

    private lateinit var root: LinearLayout
    private lateinit var toolbar: LinearLayout
    private lateinit var addressBar: EditText
    private lateinit var tabButton: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var webContainer: FrameLayout
    private lateinit var downloadFab: Button
    private lateinit var findBar: LinearLayout
    private lateinit var findInput: EditText
    private var homeView: ScrollView? = null

    private val activeTab: BrowserTab get() = tabs[activeTabIndex]
    private val theme get() = settings.theme

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Prefs.settings(this)
        DownloadEngine.init(this)
        CookieManager.getInstance().setAcceptCookie(settings.cookiesEnabled)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
        }
        buildUi()
        val startUrl = intent?.dataString
        when {
            startUrl != null -> openTab(startUrl)
            settings.restoreSession && Stores.session(this).isNotEmpty() -> {
                Stores.session(this).take(10).forEach { tabs += BrowserTab(url = it) }
                switchToTab(0)
            }
            else -> openTab(BrowserTab.HOME_URL)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { openTab(it) }
    }

    override fun onResume() {
        super.onResume()
        val fresh = Prefs.settings(this)
        if (fresh != settings) {
            settings = fresh
            applyChromeTheme()
            tabs.forEach { it.webView?.let { wv -> applyWebSettings(wv) } }
            if (activeTab.isHome) showHome()
        }
    }

    override fun onPause() {
        saveSession()
        super.onPause()
    }

    private fun saveSession() {
        if (!settings.restoreSession) return
        Stores.saveSession(
            this,
            tabs.filter { !it.incognito }.map { it.webView?.url ?: it.url },
        )
    }

    // ---------- UI construction ----------

    private fun toolButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        minWidth = 0
        minimumWidth = 0
        setPadding(Ui.dp(this@MainActivity, 8), 8, Ui.dp(this@MainActivity, 8), 8)
        setTextColor(Ui.text(theme))
        setBackgroundColor(Color.TRANSPARENT)
        setOnClickListener { onClick() }
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 8, 8, 8)
        }
        toolbar.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 36), Ui.dp(this@MainActivity, 36))
            contentDescription = "Forge Browser home"
            setOnClickListener { loadAddress(BrowserTab.HOME_URL) }
        })
        toolbar.addView(toolButton("‹") { activeTab.webView?.goBack() })
        toolbar.addView(toolButton("›") { activeTab.webView?.goForward() })
        toolbar.addView(toolButton("↻") {
            if (activeTab.isHome) showHome() else activeTab.webView?.reload()
        })

        addressBar = EditText(this).apply {
            hint = getString(R.string.address_hint)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    loadAddress(text.toString())
                    true
                } else false
            }
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) selectAll()
            }
        }
        toolbar.addView(addressBar)

        tabButton = toolButton("1") { showTabPicker() }
        toolbar.addView(tabButton)
        toolbar.addView(toolButton("⬇") {
            startActivity(Intent(this, DownloadsActivity::class.java))
        })
        toolbar.addView(toolButton("⋮") { showMenu() })

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }

        findInput = EditText(this).apply {
            hint = "Find in page"
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, _, _ -> doFind(true); true }
        }
        findBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            addView(findInput)
            addView(toolButton("↑") { doFind(false) })
            addView(toolButton("↓") { doFind(true) })
            addView(toolButton("✕") {
                visibility = View.GONE
                activeTab.webView?.clearMatches()
            })
        }

        webContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f,
            )
        }

        downloadFab = Button(this).apply {
            text = "⬇"
            textSize = 20f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Ui.ORANGE)
                setStroke(4, Color.rgb(22, 22, 26))
            }
            visibility = View.GONE
            setOnClickListener { showMediaPicker(activeTab.detectedMedia) }
        }

        root.addView(toolbar)
        root.addView(progressBar)
        root.addView(findBar)
        root.addView(webContainer)
        setContentView(root)
        applyChromeTheme()
    }

    private fun applyChromeTheme() {
        val incognito = tabs.getOrNull(activeTabIndex)?.incognito == true
        val barColor = if (incognito) Ui.incognitoBg() else Ui.surface(theme)
        toolbar.setBackgroundColor(barColor)
        findBar.setBackgroundColor(barColor)
        root.setBackgroundColor(Ui.bg(theme))
        addressBar.setTextColor(if (incognito) Color.WHITE else Ui.text(theme))
        addressBar.setHintTextColor(Ui.muted(theme))
        findInput.setTextColor(if (incognito) Color.WHITE else Ui.text(theme))
        window.statusBarColor = barColor
        window.navigationBarColor = barColor
    }

    // ---------- Navigation / tabs ----------

    private fun loadAddress(input: String) {
        val url = resolveAddressInput(input, settings)
        loadUrlInActiveTab(url)
    }

    private fun loadUrlInActiveTab(url: String) {
        val tab = activeTab
        tab.url = url
        tab.detectedMedia = emptyList()
        updateFab()
        if (url == BrowserTab.HOME_URL) {
            addressBar.setText("")
            showHome()
            return
        }
        hideHome()
        val webView = tab.webView ?: createWebView(tab).also { tab.webView = it }
        attachWebView(webView)
        if (settings.doNotTrack) {
            webView.loadUrl(url, mapOf("DNT" to "1"))
        } else {
            webView.loadUrl(url)
        }
        addressBar.setText(url)
    }

    private fun openTab(url: String, incognito: Boolean = false) {
        tabs += BrowserTab(url = url, incognito = incognito)
        switchToTab(tabs.lastIndex)
        if (incognito) {
            Toast.makeText(
                this,
                "Incognito tab: no history or session saved. Cookies are shared by WebView and cleared when you close the last incognito tab.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun switchToTab(index: Int) {
        activeTabIndex = index.coerceIn(0, tabs.lastIndex)
        val tab = activeTab
        tabButton.text = tabs.size.toString()
        applyChromeTheme()
        if (tab.isHome) {
            addressBar.setText("")
            showHome()
        } else {
            hideHome()
            val webView = tab.webView ?: createWebView(tab).also { tab.webView = it }
            attachWebView(webView)
            addressBar.setText(webView.url ?: tab.url)
            if (webView.url == null) loadUrlInActiveTab(tab.url)
        }
        updateFab()
        saveSession()
    }

    private fun attachWebView(webView: WebView) {
        (webView.parent as? ViewGroup)?.removeView(webView)
        webContainer.removeAllViews()
        webContainer.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        attachFab()
    }

    private fun attachFab() {
        (downloadFab.parent as? ViewGroup)?.removeView(downloadFab)
        val fabSize = Ui.dp(this, 64)
        val margin = Ui.dp(this, 16)
        webContainer.addView(
            downloadFab,
            FrameLayout.LayoutParams(fabSize, fabSize).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                setMargins(margin, margin, margin, margin)
            },
        )
    }

    private fun showTabPicker() {
        val titles = tabs.mapIndexed { i, tab ->
            val marker = if (i == activeTabIndex) "● " else ""
            val lock = if (tab.incognito) "🕶 " else ""
            "$marker$lock${tab.title.ifBlank { tab.url }}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Tabs (${tabs.size})")
            .setItems(titles) { _, which -> switchToTab(which) }
            .setPositiveButton("New tab") { _, _ -> openTab(BrowserTab.HOME_URL) }
            .setNeutralButton("🕶 Incognito") { _, _ -> openTab(BrowserTab.HOME_URL, incognito = true) }
            .setNegativeButton("Close tab") { _, _ -> closeActiveTab() }
            .show()
    }

    private fun closeActiveTab() {
        val removed = tabs.removeAt(activeTabIndex)
        removed.webView?.destroy()
        if (removed.incognito && tabs.none { it.incognito }) {
            // WebView cookies are global; clearing on last incognito exit
            // is the honest isolation we can offer.
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
        }
        if (tabs.isEmpty()) {
            openTab(BrowserTab.HOME_URL)
            return
        }
        switchToTab(activeTabIndex.coerceAtMost(tabs.lastIndex))
    }

    // ---------- Home page (Phoenix-style speed dial + headlines) ----------

    private fun hideHome() {
        homeView?.let { (it.parent as? ViewGroup)?.removeView(it) }
        homeView = null
    }

    private fun showHome() {
        hideHome()
        webContainer.removeAllViews()
        val column = Ui.column(this, theme).apply {
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 24),
                Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 24))
        }
        column.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 84), Ui.dp(this@MainActivity, 84)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        })
        column.addView(TextView(this).apply {
            text = "Forge Browser"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Ui.text(theme))
        })
        column.addView(TextView(this).apply {
            text = "Fast downloads · status saver · ad-block · private"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Ui.muted(theme))
            setPadding(0, 4, 0, Ui.dp(this@MainActivity, 16))
        })

        val search = EditText(this).apply {
            hint = "Search with ${settings.searchEngine.label} or type a web address"
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setTextColor(Ui.text(theme))
            setHintTextColor(Ui.muted(theme))
            setOnEditorActionListener { _, _, _ -> loadAddress(text.toString()); true }
        }
        column.addView(search)

        // Speed dial grid
        val dials = Stores.dials(this)
        val grid = GridLayout(this).apply {
            columnCount = 4
            setPadding(0, Ui.dp(this@MainActivity, 16), 0, Ui.dp(this@MainActivity, 8))
        }
        for (dial in dials) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(6, 10, 6, 10)
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
                addView(TextView(this@MainActivity).apply {
                    text = dial.title.take(1).uppercase()
                    textSize = 22f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Ui.ORANGE)
                    }
                    layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 52), Ui.dp(this@MainActivity, 52))
                })
                addView(TextView(this@MainActivity).apply {
                    text = dial.title
                    textSize = 12f
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setTextColor(Ui.text(theme))
                })
                setOnClickListener { loadUrlInActiveTab(dial.url) }
                setOnLongClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle(dial.title)
                        .setMessage(dial.url)
                        .setPositiveButton("Remove shortcut") { _, _ ->
                            Stores.saveDials(this@MainActivity, DialRules.remove(dials, dial.url))
                            showHome()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                    true
                }
            }
            grid.addView(cell)
        }
        column.addView(grid)
        column.addView(Ui.button(this, "＋ Add shortcut") { promptAddDial() })

        // Bookmarks row
        val bookmarks = Stores.bookmarks(this)
        if (bookmarks.isNotEmpty()) {
            column.addView(Ui.label(this, "🔖 Bookmarks", theme))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (bm in bookmarks.take(12)) {
                row.addView(Ui.button(this, bm.title.take(18)) { loadUrlInActiveTab(bm.url) })
            }
            column.addView(HorizontalScrollView(this).apply { addView(row) })
        }

        // Quick actions
        column.addView(Ui.label(this, "Quick actions", theme))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Ui.button(this, "💬 Status Saver") {
            startActivity(Intent(this, StatusSaverActivity::class.java))
        })
        actions.addView(Ui.button(this, "⬇ Downloads") {
            startActivity(Intent(this, DownloadsActivity::class.java))
        })
        actions.addView(Ui.button(this, "📁 Files") {
            startActivity(Intent(this, FilesActivity::class.java))
        })
        column.addView(HorizontalScrollView(this).apply { addView(actions) })

        // Headlines (RSS, cached, fail-graceful)
        column.addView(Ui.label(this, "📰 Headlines", theme))
        val headlinesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(headlinesBox)
        renderHeadlines(headlinesBox, Prefs.cachedHeadlines(this))
        fetchHeadlines(headlinesBox)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.bg(theme))
            addView(column)
        }
        homeView = scroll
        webContainer.addView(
            scroll,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        attachFab()
        updateFab()
    }

    private fun renderHeadlines(box: LinearLayout, cached: String) {
        box.removeAllViews()
        val items = cached.lines().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size >= 2) parts[0] to parts[1] else null
        }
        if (items.isEmpty()) {
            box.addView(Ui.smallLabel(this, "Loading headlines… (needs internet)", theme))
            return
        }
        for ((title, link) in items.take(10)) {
            box.addView(TextView(this).apply {
                text = "• $title"
                textSize = 15f
                setTextColor(Ui.text(theme))
                setPadding(Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 8),
                    Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 8))
                setOnClickListener { loadUrlInActiveTab(link) }
            })
        }
    }

    private fun fetchHeadlines(box: LinearLayout) {
        Thread {
            val all = mutableListOf<Pair<String, String>>()
            for ((_, feed) in RssParser.FEEDS) {
                try {
                    val conn = (URL(feed).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 8000
                        setRequestProperty("User-Agent", "ForgeBrowser/0.2 (Android)")
                    }
                    if (conn.responseCode in 200..299) {
                        val xml = conn.inputStream.bufferedReader().use { it.readText() }
                        all += RssParser.parse(xml, 6).map { it.title to it.link }
                    }
                } catch (e: Exception) {
                    // Offline / feed down: cached headlines stay.
                }
                if (all.size >= 10) break
            }
            if (all.isNotEmpty()) {
                val text = all.take(10).joinToString("\n") { "${it.first}\t${it.second}" }
                Prefs.saveHeadlines(this, text)
                runOnUiThread { if (homeView != null) renderHeadlines(box, text) }
            }
        }.start()
    }

    private fun promptAddDial() {
        val input = EditText(this).apply { hint = "https://example.com" }
        AlertDialog.Builder(this)
            .setTitle("Add shortcut")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val url = resolveAddressInput(input.text.toString(), settings)
                if (url != BrowserTab.HOME_URL) {
                    Stores.saveDials(
                        this,
                        DialRules.add(Stores.dials(this), url, AdBlock.hostOf(url)),
                    )
                    showHome()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- Menu (Titanium-style controls) ----------

    private fun showMenu() {
        val tab = activeTab
        val url = tab.webView?.url ?: tab.url
        val bookmarked = BookmarkRules.isBookmarked(Stores.bookmarks(this), url)
        val host = AdBlock.hostOf(url)
        val allowlisted = AdBlock.isAllowlisted(host, settings.adBlockAllowlist)
        val items = arrayOf(
            if (bookmarked) "🔖 Remove bookmark" else "🔖 Bookmark this page",
            "🕘 History & bookmarks",
            "💬 WhatsApp Status Saver",
            "📁 File manager",
            "⬇ Downloads",
            "🕶 New incognito tab",
            "🔍 Find in page",
            "📖 Reader mode",
            "🌐 Translate page",
            "↗ Share page",
            "📋 Copy link",
            "📌 Add shortcut to home screen",
            if (settings.desktopMode) "📱 Mobile site" else "🖥 Desktop site",
            if (settings.dataSaver) "⚡ Data saver: ON" else "⚡ Data saver: OFF",
            "🛡 Ad-block: ${if (settings.adBlockEnabled) "ON" else "OFF"} · ${tab.blockedOnPage} blocked here · ${settings.blockedCount} total",
            if (allowlisted) "✅ Ads allowed on $host (tap to block)" else "🚫 Block ads on $host (tap to allow)",
            "🧹 Clear browsing data",
            "⭐ Forge Pro",
            "⚙ Settings",
        )
        AlertDialog.Builder(this)
            .setTitle("Forge Browser")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> toggleBookmark(url)
                    1 -> startActivity(Intent(this, HistoryActivity::class.java)
                        .putExtra(HistoryActivity.EXTRA_OPEN_URL, true))
                    2 -> startActivity(Intent(this, StatusSaverActivity::class.java))
                    3 -> startActivity(Intent(this, FilesActivity::class.java))
                    4 -> startActivity(Intent(this, DownloadsActivity::class.java))
                    5 -> openTab(BrowserTab.HOME_URL, incognito = true)
                    6 -> {
                        findBar.visibility = View.VISIBLE
                        findInput.requestFocus()
                    }
                    7 -> openReader()
                    8 -> translatePage(url)
                    9 -> shareText(url)
                    10 -> copyText(url)
                    11 -> pinShortcut(url, tab.title)
                    12 -> updateSettings(settings.copy(desktopMode = !settings.desktopMode), reload = true)
                    13 -> updateSettings(settings.copy(dataSaver = !settings.dataSaver), reload = true)
                    14 -> updateSettings(settings.copy(adBlockEnabled = !settings.adBlockEnabled), reload = true)
                    15 -> {
                        updateSettings(settings.withAllowlistToggled(host), reload = true)
                    }
                    16 -> showClearData()
                    17 -> showProUpsell()
                    18 -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }
            .show()
    }

    private fun updateSettings(newSettings: AppSettingsModel, reload: Boolean = false) {
        settings = newSettings
        Prefs.save(this, settings)
        CookieManager.getInstance().setAcceptCookie(settings.cookiesEnabled)
        DownloadEngine.queue.wifiOnly = settings.wifiOnlyDownloads
        tabs.forEach { it.webView?.let { wv -> applyWebSettings(wv) } }
        applyChromeTheme()
        if (reload && !activeTab.isHome) activeTab.webView?.reload()
        if (activeTab.isHome) showHome()
    }

    private fun toggleBookmark(url: String) {
        if (url == BrowserTab.HOME_URL) return
        val updated = BookmarkRules.toggle(
            Stores.bookmarks(this), url, activeTab.title, System.currentTimeMillis(),
        )
        Stores.saveBookmarks(this, updated)
        Toast.makeText(
            this,
            if (BookmarkRules.isBookmarked(updated, url)) "Bookmarked" else "Bookmark removed",
            Toast.LENGTH_SHORT,
        ).show()
    }

    private fun doFind(forward: Boolean) {
        val query = findInput.text.toString()
        if (query.isBlank()) return
        activeTab.webView?.findAllAsync(query)
        if (!forward) activeTab.webView?.findNext(false)
    }

    private fun openReader() {
        val webView = activeTab.webView
        if (webView == null || activeTab.isHome) {
            Toast.makeText(this, "Open an article first", Toast.LENGTH_SHORT).show()
            return
        }
        webView.evaluateJavascript(ReaderText.EXTRACT_JS) { result ->
            val raw = runCatching {
                JSONTokener(result).nextValue() as? String
            }.getOrNull().orEmpty()
            val parts = raw.split("\n@@FORGE@@\n", limit = 2)
            val title = parts.getOrElse(0) { activeTab.title }
            val body = ReaderText.clean(parts.getOrElse(1) { "" })
            if (body.length < 200) {
                Toast.makeText(this, "No readable article found on this page", Toast.LENGTH_LONG).show()
            } else {
                startActivity(
                    Intent(this, ReaderActivity::class.java)
                        .putExtra(ReaderActivity.EXTRA_TITLE, title)
                        .putExtra(ReaderActivity.EXTRA_BODY, body)
                        .putExtra(ReaderActivity.EXTRA_URL, webView.url),
                )
            }
        }
    }

    private fun translatePage(url: String) {
        if (url == BrowserTab.HOME_URL) return
        val encoded = URLEncoder.encode(url, "UTF-8")
        loadUrlInActiveTab(
            "https://translate.google.com/translate?sl=auto&tl=en&u=$encoded",
        )
    }

    private fun shareText(text: String) {
        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                },
                "Share",
            ),
        )
    }

    private fun copyText(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Forge Browser", text))
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
    }

    private fun pinShortcut(url: String, title: String) {
        if (url == BrowserTab.HOME_URL) return
        val sm = getSystemService(ShortcutManager::class.java)
        if (sm == null || !sm.isRequestPinShortcutSupported) {
            Toast.makeText(this, "Home-screen shortcuts not supported by your launcher", Toast.LENGTH_LONG).show()
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(packageName)
        }
        val info = ShortcutInfo.Builder(this, "forge-" + url.hashCode())
            .setShortLabel(title.ifBlank { AdBlock.hostOf(url) }.take(20))
            .setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        sm.requestPinShortcut(info, null)
    }

    private fun showClearData() {
        val items = arrayOf("History", "Cache", "Cookies & site data", "Everything")
        AlertDialog.Builder(this)
            .setTitle("Clear browsing data")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> Stores.saveHistory(this, emptyList())
                    1 -> tabs.forEach { it.webView?.clearCache(true) }
                    2 -> {
                        CookieManager.getInstance().removeAllCookies(null)
                        WebStorage.getInstance().deleteAllData()
                    }
                    3 -> {
                        Stores.saveHistory(this, emptyList())
                        tabs.forEach { it.webView?.clearCache(true) }
                        CookieManager.getInstance().removeAllCookies(null)
                        WebStorage.getInstance().deleteAllData()
                    }
                }
                Toast.makeText(this, "Cleared: ${items[which]}", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    // ---------- Media detection (kept from v0.2 held build) ----------

    private fun onMediaDetected(tab: BrowserTab, candidates: List<MediaCandidate>) {
        if (candidates.isEmpty()) return
        val merged = MediaSniffer.merge(tab.detectedMedia, candidates)
            .filter { it.isPlayableMedia }
            .take(40)
        if (merged.size == tab.detectedMedia.size &&
            merged.map { it.url } == tab.detectedMedia.map { it.url }
        ) return
        tab.detectedMedia = merged
        if (tab.id == activeTab.id) runOnUiThread { updateFab() }
    }

    private fun updateFab() {
        if (tabs.isEmpty()) return
        val count = if (activeTab.isHome) 0 else activeTab.detectedMedia.count { it.isPlayableMedia }
        if (count == 0) {
            downloadFab.visibility = View.GONE
        } else {
            downloadFab.visibility = View.VISIBLE
            downloadFab.text = if (count > 1) "⬇$count" else "⬇"
            downloadFab.textSize = if (count > 9) 14f else 18f
        }
    }

    private fun headersFor(tab: BrowserTab, mediaUrl: String, userAgent: String? = null): DownloadHeaders {
        val pageUrl = tab.webView?.url ?: tab.url
        val cookie = if (settings.cookiesEnabled) {
            CookieManager.getInstance().getCookie(mediaUrl)
                ?: CookieManager.getInstance().getCookie(pageUrl)
        } else null
        return DownloadHeaders(
            referer = DownloadHeaders.refererFor(pageUrl),
            userAgent = userAgent ?: tab.webView?.settings?.userAgentString,
            cookie = cookie,
        )
    }

    /** Enqueue internally, or hand off to an external download manager. */
    private fun startDownload(url: String, suggestedName: String?, tab: BrowserTab) {
        if (settings.externalDownloadManager) {
            try {
                startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                        "Download with",
                    ),
                )
                return
            } catch (e: Exception) {
                Toast.makeText(this, "No external download manager found — using Forge", Toast.LENGTH_LONG).show()
            }
        }
        val task = DownloadEngine.enqueue(url, suggestedName, headersFor(tab, url))
        Toast.makeText(this, "Downloading ${task.fileName}", Toast.LENGTH_SHORT).show()
    }

    // ---------- WebView ----------

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyWebSettings(webView: WebView) {
        webView.settings.apply {
            javaScriptEnabled = settings.javaScriptEnabled
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            loadsImagesAutomatically = !(settings.blockImages || settings.dataSaver)
            blockNetworkImage = settings.blockImages || settings.dataSaver
            textZoom = settings.textZoomPercent
            userAgentString = if (settings.desktopMode) {
                AppSettingsModel.DESKTOP_UA
            } else {
                WebSettings.getDefaultUserAgent(this@MainActivity)
            }
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = !settings.popupsBlocked
        }
        CookieManager.getInstance().setAcceptCookie(settings.cookiesEnabled)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, settings.cookiesEnabled)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(tab: BrowserTab): WebView {
        val webView = WebView(this)
        applyWebSettings(webView)
        if (tab.incognito) {
            webView.settings.cacheMode = WebSettings.LOAD_NO_CACHE
            webView.settings.saveFormData = false
        }
        webView.addJavascriptInterface(MediaBridge(tab), "ForgeMedia")
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (tab.id == activeTab.id) {
                    progressBar.progress = newProgress
                    progressBar.visibility =
                        if (newProgress in 1..99) View.VISIBLE else View.GONE
                }
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) tab.title = title
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?,
            ): Boolean {
                if (settings.popupsBlocked && !isUserGesture) {
                    Toast.makeText(this@MainActivity, "Pop-up blocked", Toast.LENGTH_SHORT).show()
                    return false
                }
                val newTab = BrowserTab(url = BrowserTab.HOME_URL, incognito = tab.incognito)
                tabs += newTab
                val newWebView = createWebView(newTab)
                newTab.webView = newWebView
                val transport = resultMsg?.obj as? WebView.WebViewTransport
                transport?.webView = newWebView
                resultMsg?.sendToTarget()
                switchToTab(tabs.lastIndex)
                return true
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val uri = request.url
                val scheme = uri.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") return false
                if (scheme == "forge-retry") {
                    view.loadUrl(tab.url)
                    return true
                }
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                    true
                } catch (e: Exception) {
                    true
                }
            }

            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                val url = request.url.toString()
                // Ad/tracker blocking (Phoenix/Titanium style).
                if (AdBlock.shouldBlock(
                        url, view.url, settings.adBlockEnabled,
                        settings.adBlockAllowlist, request.isForMainFrame,
                    )
                ) {
                    tab.blockedOnPage++
                    Prefs.bumpBlocked(this@MainActivity)
                    settings = settings.copy(blockedCount = settings.blockedCount + 1)
                    return WebResourceResponse(
                        "text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)),
                    )
                }
                // Media network detection (X/TikTok/FB/IG/YouTube CDNs).
                val accept = request.requestHeaders["Accept"]
                val candidate = MediaSniffer.classify(
                    url,
                    contentType = accept?.takeIf {
                        it.startsWith("video/") || it.startsWith("audio/") ||
                            it.contains("mpegurl") || it.contains("dash+xml")
                    },
                    source = MediaSource.NETWORK,
                )
                if (candidate != null && candidate.isPlayableMedia) {
                    onMediaDetected(tab, listOf(candidate))
                }
                return null
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                tab.url = url
                tab.detectedMedia = emptyList()
                tab.blockedOnPage = 0
                if (tab.id == activeTab.id) runOnUiThread {
                    addressBar.setText(url)
                    updateFab()
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                tab.url = url
                if (tab.id == activeTab.id) addressBar.setText(url)
                if (!tab.incognito && url.startsWith("http")) {
                    val entries = HistoryRules.add(
                        Stores.history(this@MainActivity),
                        HistoryEntry(url, tab.title.ifBlank { url }, System.currentTimeMillis()),
                    )
                    Stores.saveHistory(this@MainActivity, entries)
                }
                saveSession()
                injectPageHelpers(view)
                injectMediaScanner(view)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (!request.isForMainFrame) return
                val failedUrl = request.url.toString()
                val html = """
                    <html><body style="font-family:sans-serif;background:#16161a;color:#eee;
                    padding:32px;text-align:center">
                    <h2>⚠ Page failed to load</h2>
                    <p>${error.description}</p>
                    <p style="word-break:break-all;color:#aaa">$failedUrl</p>
                    <p>Check your connection, then:</p>
                    <a href="forge-retry://retry" style="color:#ff7a1a;font-size:20px">↻ Retry</a>
                    </body></html>
                """.trimIndent()
                view.loadDataWithBaseURL("forge-retry://", html, "text/html", "utf-8", null)
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError,
            ) {
                // Never silently proceed past a certificate problem.
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("⚠ Certificate problem")
                    .setMessage(
                        "The security certificate for ${error.url} is not trusted " +
                            "(error ${error.primaryError}). Continuing could expose " +
                            "your data. Go back unless you fully trust this site.",
                    )
                    .setPositiveButton("Go back") { _, _ -> handler.cancel() }
                    .setNegativeButton("Continue anyway") { _, _ -> handler.proceed() }
                    .setOnCancelListener { handler.cancel() }
                    .show()
            }
        }
        webView.setDownloadListener { url, _, contentDisposition, mimeType, _ ->
            val name = FileNames.fromContentDisposition(contentDisposition)
                ?: FileNames.fromUrl(url, extensionHint = mimeType?.substringAfterLast('/'))
            startDownload(url, name, tab)
        }
        // Long-press context menu on links/images.
        webView.setOnLongClickListener {
            val hit = webView.hitTestResult
            val extra = hit.extra
            if (extra.isNullOrBlank()) return@setOnLongClickListener false
            val isImage = hit.type == WebView.HitTestResult.IMAGE_TYPE ||
                hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
            val items = if (isImage) {
                arrayOf("⬇ Download image", "↗ Share image link", "📋 Copy image link", "🖼 Open image")
            } else {
                arrayOf("Open link", "Open in new tab", "🕶 Open in incognito tab", "📋 Copy link", "↗ Share link", "⬇ Download link")
            }
            AlertDialog.Builder(this)
                .setTitle(extra.take(80))
                .setItems(items) { _, which ->
                    when (items[which]) {
                        "⬇ Download image", "⬇ Download link" ->
                            startDownload(extra, FileNames.fromUrl(extra), tab)
                        "↗ Share image link", "↗ Share link" -> shareText(extra)
                        "📋 Copy image link", "📋 Copy link" -> copyText(extra)
                        "🖼 Open image", "Open link" -> loadUrlInActiveTab(extra)
                        "Open in new tab" -> openTab(extra, incognito = tab.incognito)
                        "🕶 Open in incognito tab" -> openTab(extra, incognito = true)
                    }
                }
                .show()
            true
        }
        return webView
    }

    private fun injectPageHelpers(webView: WebView) {
        val dnt = if (settings.doNotTrack) {
            "try{Object.defineProperty(navigator,'doNotTrack',{get:function(){return '1';}});}catch(e){}"
        } else ""
        val saver = if (settings.dataSaver) {
            """
            try{document.querySelectorAll('video,audio').forEach(function(m){
              m.preload='none'; m.removeAttribute('autoplay');
              if(!m.paused && m.dataset.forgeUser!== '1') m.pause();
            });}catch(e){}
            """.trimIndent()
        } else ""
        if (dnt.isNotEmpty() || saver.isNotEmpty()) {
            webView.evaluateJavascript("(function(){$dnt$saver})();", null)
        }
    }

    private fun injectMediaScanner(webView: WebView) {
        val script = """
            (function() {
              if (window.__forgeScanner) { window.__forgeScan(); return; }
              window.__forgeScanner = true;
              window.__forgeScan = function() {
                var urls = [];
                try {
                  document.querySelectorAll('video, audio, source').forEach(function(el) {
                    var u = el.currentSrc || el.src;
                    if (u && u.indexOf('blob:') !== 0) urls.push(u);
                  });
                  document.querySelectorAll(
                    'meta[property="og:video"],meta[property="og:video:url"],' +
                    'meta[property="og:video:secure_url"],meta[name="twitter:player:stream"]'
                  ).forEach(function(m) { if (m.content) urls.push(m.content); });
                  performance.getEntriesByType('resource').forEach(function(r) {
                    urls.push(r.name);
                  });
                } catch (e) {}
                if (urls.length) ForgeMedia.onMedia(urls.join('\n'));
              };
              window.__forgeScan();
              try {
                new MutationObserver(function() { window.__forgeScan(); })
                  .observe(document.documentElement, {childList: true, subtree: true});
              } catch (e) {}
              setInterval(window.__forgeScan, 3000);
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    inner class MediaBridge(private val tab: BrowserTab) {
        @JavascriptInterface
        fun onMedia(joinedUrls: String) {
            val candidates = MediaSniffer.detect(joinedUrls.lines(), MediaSource.DOM)
                .filter { it.isPlayableMedia }
            onMediaDetected(tab, candidates)
        }
    }

    private fun showMediaPicker(candidates: List<MediaCandidate>) {
        val playable = candidates.filter { it.isPlayableMedia }
        if (playable.isEmpty()) {
            Toast.makeText(
                this,
                "No downloadable video found on this page yet — press play, then try again",
                Toast.LENGTH_LONG,
            ).show()
            return
        }
        val labels = playable.map { candidate ->
            val kind = when (candidate.type) {
                MediaType.VIDEO -> "Video"
                MediaType.AUDIO -> "Audio"
                MediaType.STREAM_HLS -> "Stream (HLS)"
                MediaType.STREAM_DASH -> "Stream (DASH)"
                else -> "File"
            }
            val platform = candidate.platform?.let { " · $it" } ?: ""
            val quality = candidate.qualityLabel?.let { " · $it" } ?: ""
            val note = candidate.note?.let { "\n⚠ $it" } ?: ""
            "$kind$platform$quality · ${FileNames.fromUrl(candidate.url)}$note"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("⬇ Download media (${playable.size})")
            .setItems(labels) { _, which ->
                val candidate = playable[which]
                if (!candidate.downloadable) {
                    Toast.makeText(
                        this,
                        candidate.note ?: "This stream can't be saved as a file",
                        Toast.LENGTH_LONG,
                    ).show()
                    return@setItems
                }
                val suggested = if (candidate.type == MediaType.STREAM_HLS) {
                    FileNames.fromUrl(candidate.url).substringBeforeLast('.') + ".ts"
                } else null
                startDownload(candidate.url, suggested, activeTab)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showProUpsell() {
        val benefits = """
            Free (current): browsing, video download button, status saver,
            ad-block, reader mode, ${MonetizationConfig.FREE_MAX_CONCURRENT} downloads at once.

            Forge Pro adds:
            • Up to ${MonetizationConfig.PRO_MAX_CONCURRENT} downloads at once
            • Media quality picker
            • HLS stream downloads (open streams)
            • Wi-Fi / off-peak download scheduling
            • No ads

            Planned price: ${MonetizationConfig.PRO_PRICE_PLACEHOLDER}
            Pro is not on sale yet.
        """.trimIndent()
        AlertDialog.Builder(this)
            .setTitle("⭐ Forge Pro")
            .setMessage(benefits)
            .setPositiveButton("Join the waitlist") { _, _ ->
                Toast.makeText(this, "Pro is coming soon — thanks for the interest!", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (findBar.visibility == View.VISIBLE) {
            findBar.visibility = View.GONE
            activeTab.webView?.clearMatches()
            return
        }
        val webView = activeTab.webView
        if (!activeTab.isHome && webView != null && webView.canGoBack()) {
            webView.goBack()
        } else if (!activeTab.isHome) {
            loadAddress(BrowserTab.HOME_URL)
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        saveSession()
        tabs.forEach { it.webView?.destroy() }
        super.onDestroy()
    }
}
