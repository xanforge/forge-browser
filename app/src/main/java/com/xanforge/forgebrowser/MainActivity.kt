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
import android.app.PictureInPictureParams
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.print.PrintManager
import android.speech.RecognizerIntent
import android.util.Rational
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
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
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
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
import com.xanforge.forgebrowser.core.ClearDataRules
import com.xanforge.forgebrowser.core.ClearRange
import com.xanforge.forgebrowser.core.ClearCategory
import android.widget.CheckBox
import android.widget.RadioButton
import android.widget.RadioGroup
import com.xanforge.forgebrowser.core.ClosedTab
import com.xanforge.forgebrowser.core.ClosedTabRules
import com.xanforge.forgebrowser.core.DownloadWhen
import com.xanforge.forgebrowser.core.MediaType
import com.xanforge.forgebrowser.core.Omnibox
import com.xanforge.forgebrowser.core.QrCode
import com.xanforge.forgebrowser.core.ReadingListRules
import com.xanforge.forgebrowser.core.SiteSettings
import com.xanforge.forgebrowser.core.SiteSettingsRules
import com.xanforge.forgebrowser.core.Suggestion
import com.xanforge.forgebrowser.core.UrlRisk
import com.xanforge.forgebrowser.core.RouteAction
import com.xanforge.forgebrowser.core.UrlRouter
import com.xanforge.forgebrowser.core.HeavySite
import com.xanforge.forgebrowser.core.UrlSafety
import com.xanforge.forgebrowser.core.downloadMayStart
import com.xanforge.forgebrowser.core.MonetizationConfig
import com.xanforge.forgebrowser.core.ProOffer
import com.xanforge.forgebrowser.core.REWARDS_REQUIRED
import com.xanforge.forgebrowser.core.bannerVisible
import com.xanforge.forgebrowser.core.formatPassRemaining
import com.xanforge.forgebrowser.core.ReaderText
import com.xanforge.forgebrowser.core.RssParser
import com.xanforge.forgebrowser.core.FeedCache
import com.xanforge.forgebrowser.core.FeedItem
import com.xanforge.forgebrowser.core.FeedParser
import com.xanforge.forgebrowser.core.FeedSources
import com.xanforge.forgebrowser.core.UiDesign
import com.xanforge.forgebrowser.core.Converter
import com.xanforge.forgebrowser.core.DataSaverMeter
import com.xanforge.forgebrowser.core.GestureNav
import com.xanforge.forgebrowser.core.PersonalGreeting
import com.xanforge.forgebrowser.core.PinLock
import com.xanforge.forgebrowser.core.PrivacyScore
import com.xanforge.forgebrowser.core.SiteStats
import com.xanforge.forgebrowser.core.Summarizer
import com.xanforge.forgebrowser.core.formatBytes
import com.xanforge.forgebrowser.core.AccentThemes
import com.xanforge.forgebrowser.core.Expense
import com.xanforge.forgebrowser.core.ExpenseTracker
import com.xanforge.forgebrowser.core.Habit
import com.xanforge.forgebrowser.core.HabitTracker
import com.xanforge.forgebrowser.core.PriceItem
import com.xanforge.forgebrowser.core.PriceTracker
import android.graphics.Typeface
import android.content.res.ColorStateList
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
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
    private lateinit var omnibox: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private var bottomButtons: List<Button> = emptyList()
    private lateinit var backButton: Button
    private lateinit var forwardButton: Button
    private lateinit var loadingOverlay: LinearLayout
    private lateinit var loadingLabel: TextView
    private var loadingForTabId: String? = null
    private var feedTab: String = "For you"
    private var currentPage: String = "home" // home | tools | me | web
    private lateinit var tabCountButton: Button
    private lateinit var addressBar: EditText
    private lateinit var tabButton: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var webContainer: FrameLayout
    private lateinit var downloadFab: Button
    private lateinit var findBar: LinearLayout
    private lateinit var findInput: EditText
    private lateinit var lockButton: Button
    private lateinit var suggestionsList: ListView
    private lateinit var suggestionsAdapter: ArrayAdapter<String>
    private var currentSuggestions: List<Suggestion> = emptyList()
    private var closedTabs: List<ClosedTab> = emptyList()
    private var suppressSuggestions = false
    private var pinUnlocked = false
    private var gestureStartX = 0f
    private var gestureStartY = 0f
    private var splitMode = false

    private companion object {
        const val REQUEST_VOICE = 41
        const val REQUEST_DEFAULT_BROWSER = 42
        const val REQUEST_FILE_CHOOSER = 43
    }
    private var homeView: ScrollView? = null
    private var homeBanner: com.google.android.gms.ads.AdView? = null
    private var adsReadyHandled = false
    private var pendingDownload: (() -> Unit)? = null
    private val blockedSession = java.util.concurrent.atomic.AtomicInteger(0)
    private var recoveringHome = false
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private val seenCompletedIds = mutableSetOf<String>()
    private val downloadListener: () -> Unit = {
        runOnUiThread { onDownloadsChanged() }
    }

    private val activeTab: BrowserTab get() = tabs[activeTabIndex]
    private val theme get() = settings.theme

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Prefs.settings(this)
        AccentThemes.byName(Prefs.accentName(this)).let {
            Ui.ORANGE = it.start; Ui.AMBER = it.end
        }
        closedTabs = Stores.closedTabs(this)
        DownloadEngine.init(this)
        CookieManager.getInstance().setAcceptCookie(settings.cookiesEnabled)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
        }
        buildUi()
        // UMP consent first; ads only initialise/load if canRequestAds.
        AdsManager.initWithConsent(this) {
            if (!adsReadyHandled) {
                adsReadyHandled = true
                if (::settings.isInitialized && tabs.isNotEmpty() && activeTab.isHome) {
                    showHome() // now with banner slot filled
                }
            }
        }
        seenCompletedIds += DownloadEngine.queue.all()
            .filter { it.state == com.xanforge.forgebrowser.core.DownloadState.COMPLETED }
            .map { it.id }
        DownloadEngine.addListener(downloadListener)
        val startUrl = intent?.dataString
            ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
                ?.let { Regex("https?://\\S+").find(it)?.value }
        when {
            startUrl != null -> openTab(startUrl)
            settings.restoreSession && Stores.session(this).isNotEmpty() -> {
                Stores.session(this).take(10).forEach { tabs += BrowserTab(url = it) }
                switchToTab(0)
            }
            else -> openTab(BrowserTab.HOME_URL)
        }
        handleWidgetIntent(intent)
        checkPinLock()
    }

    private fun handleWidgetIntent(intent: Intent?) {
        when (intent?.action) {
            ForgeWidget.ACTION_STATUS ->
                startActivity(Intent(this, StatusSaverActivity::class.java))
            ForgeWidget.ACTION_DOWNLOADS ->
                startActivity(Intent(this, DownloadsActivity::class.java))
            ForgeWidget.ACTION_INCOGNITO -> openTab(BrowserTab.HOME_URL, incognito = true)
            ForgeWidget.ACTION_SEARCH -> {
                currentPage = "home"; showHome()
                addressBar.requestFocus()
            }
        }
    }

    /** PIN / app lock: ask once per process when a PIN is set. */
    private fun checkPinLock() {
        val hash = Prefs.pinHash(this) ?: return
        if (pinUnlocked) return
        val input = EditText(this).apply {
            hint = "PIN"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle("🔒 Forge is locked")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("Unlock") { _, _ ->
                if (PinLock.verify(input.text.toString().trim(),
                        Prefs.pinSalt(this), hash)) {
                    pinUnlocked = true
                } else {
                    Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show()
                    checkPinLock()
                }
            }
            .setNegativeButton("Exit") { _, _ -> finish() }
            .show()
    }

    /** Edge-swipe gesture navigation on web pages. */
    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                gestureStartX = event.x; gestureStartY = event.y
            }
            android.view.MotionEvent.ACTION_UP -> {
                if (tabs.isNotEmpty() && !activeTab.isHome) {
                    when (GestureNav.decide(
                        gestureStartX, event.x, event.y - gestureStartY,
                        resources.displayMetrics.widthPixels,
                        edgePx = Ui.dp(this, 28).toFloat(),
                        minSwipePx = Ui.dp(this, 72).toFloat(),
                    )) {
                        GestureNav.Action.BACK -> goBackInApp()
                        GestureNav.Action.FORWARD ->
                            activeTab.webView?.let { if (it.canGoForward()) it.goForward() }
                        GestureNav.Action.NONE -> Unit
                    }
                }
            }
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWidgetIntent(intent)
        val url = intent.dataString
            ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                ?.let { Regex("https?://\\S+").find(it)?.value }
        url?.let { openTab(it) }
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
        if (::settings.isInitialized) {
            val blocked = blockedSession.getAndSet(0)
            if (blocked > 0) settings = settings.copy(blockedCount = settings.blockedCount + blocked)
            Prefs.save(this, settings)
        }
        saveSession()
        super.onPause()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            // Shed background WebViews before Android kills the process:
            // X/Facebook-class pages are the usual OOM trigger.
            trimBackgroundWebViews(keep = 1)
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        trimBackgroundWebViews(keep = 1)
    }

    /** Destroy WebViews of non-active tabs beyond [keep] total live. */
    private fun trimBackgroundWebViews(keep: Int) {
        var live = tabs.count { it.webView != null }
        if (live <= keep) return
        for (tab in tabs) {
            if (live <= keep) break
            if (tab.id == tabs.getOrNull(activeTabIndex)?.id) continue
            val wv = tab.webView ?: continue
            tab.webView = null
            runCatching {
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.destroy()
            }
            live--
        }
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
        textSize = 17f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        minWidth = 0
        minimumWidth = 0
        minHeight = Ui.dp(this@MainActivity, 44)
        setPadding(Ui.dp(this@MainActivity, 6), 4, Ui.dp(this@MainActivity, 6), 4)
        setTextColor(Ui.text(theme))
        background = Ui.rounded(this@MainActivity, Color.TRANSPARENT, UiDesign.RADIUS_PILL)
        Ui.addPressScale(this)
        setOnClickListener { onClick() }
    }

    /** Bottom-bar action: icon over tiny label, equal weight. */
    private fun bottomButton(icon: String, label: String, onClick: () -> Unit) =
        Button(this).apply {
            text = "$icon\n$label"
            textSize = 11f
            setLineSpacing(0f, 1.05f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            minWidth = 0; minimumWidth = 0
            setPadding(2, Ui.dp(this@MainActivity, 5), 2, Ui.dp(this@MainActivity, 5))
            setTextColor(Ui.muted(theme))
            background = Ui.rounded(this@MainActivity, Color.TRANSPARENT, UiDesign.RADIUS_CHIP)
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f,
            )
            Ui.addPressScale(this)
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
            setPadding(
                Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 8),
                Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 8),
            )
            elevation = Ui.dp(this@MainActivity, 2).toFloat()
        }
        toolbar.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@MainActivity, 34), Ui.dp(this@MainActivity, 34),
            ).apply { rightMargin = Ui.dp(this@MainActivity, 6) }
            contentDescription = "Forge Browser home"
            Ui.addPressScale(this)
            setOnClickListener { loadAddress(BrowserTab.HOME_URL) }
        })
        // Always-visible in-app Back (never rely on the phone button).
        backButton = Button(this).apply {
            text = "‹"
            textSize = 26f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            contentDescription = "Back"
            minWidth = 0; minimumWidth = 0
            setPadding(0, 0, 0, Ui.dp(this@MainActivity, 4))
            setTextColor(Color.WHITE)
            background = Ui.emberGradient(this@MainActivity, UiDesign.RADIUS_PILL)
            elevation = Ui.dp(this@MainActivity, 3).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@MainActivity, 44), Ui.dp(this@MainActivity, 44),
            ).apply { rightMargin = Ui.dp(this@MainActivity, 6) }
            Ui.addPressScale(this)
            setOnClickListener { goBackInApp() }
        }
        toolbar.addView(backButton)
        forwardButton = toolButton("›") {
            val wv = activeTab.webView
            if (wv != null && wv.canGoForward()) wv.goForward()
        }.apply {
            textSize = 22f
            contentDescription = "Forward"
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@MainActivity, 36), Ui.dp(this@MainActivity, 44),
            )
        }
        toolbar.addView(forwardButton)

        addressBar = EditText(this).apply {
            hint = getString(R.string.address_hint)
            isSingleLine = true
            textSize = 15f
            background = null
            setPadding(0, 0, 0, 0)
            imeOptions = EditorInfo.IME_ACTION_GO
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    loadAddress(text.toString())
                    true
                } else false
            }
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) selectAll() else hideSuggestions()
                applyChromeTheme()
            }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(t: android.text.Editable?) {
                    if (!suppressSuggestions && hasFocus()) updateSuggestions(t?.toString().orEmpty())
                }
                override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, n: Int) {}
                override fun onTextChanged(c: CharSequence?, a: Int, b: Int, n: Int) {}
            })
        }
        lockButton = toolButton("🔥") { showSiteInfo() }
        // Omnibox pill: lock · address · voice, raised surface + stroke,
        // ember ring while focused (see applyChromeTheme).
        omnibox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                Ui.dp(this@MainActivity, 6), 0,
                Ui.dp(this@MainActivity, 6), 0,
            )
            layoutParams = LinearLayout.LayoutParams(
                0, Ui.dp(this@MainActivity, UiDesign.OMNIBOX_HEIGHT), 1f,
            )
            addView(lockButton)
            addView(addressBar)
            addView(toolButton("🎤") { startVoiceSearch() })
        }
        toolbar.addView(omnibox)
        tabCountButton = Button(this).apply {
            text = "1"
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            contentDescription = "Tabs"
            minWidth = 0; minimumWidth = 0
            setPadding(0, 0, 0, 0)
            setTextColor(Ui.text(theme))
            background = Ui.rounded(this@MainActivity, Ui.raised(theme),
                UiDesign.RADIUS_CHIP, Ui.stroke(theme))
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@MainActivity, 40), Ui.dp(this@MainActivity, 40),
            ).apply { leftMargin = Ui.dp(this@MainActivity, 8) }
            Ui.addPressScale(this)
            setOnClickListener { showTabPicker() }
        }
        toolbar.addView(tabCountButton)
        toolbar.addView(toolButton("⬇") {
            startActivity(Intent(this, DownloadsActivity::class.java))
        })

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.INVISIBLE
            progressTintList = ColorStateList.valueOf(Ui.ORANGE)
            progressBackgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 3),
            )
        }

        findInput = EditText(this).apply {
            hint = "Find in page"
            background = null
            textSize = 15f
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, _, _ -> doFind(true); true }
        }
        findBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 4),
                Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 4))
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
            setBackgroundColor(Ui.bg(theme))
        }
        // Full-area loading overlay: one themed surface covers the whole
        // content area while a page loads, so the screen can never split
        // into a dark top half / blank bottom half before first paint.
        loadingLabel = TextView(this).apply {
            text = "Loading…"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Ui.muted(theme))
            setPadding(Ui.dp(this@MainActivity, 24), Ui.dp(this@MainActivity, 16),
                Ui.dp(this@MainActivity, 24), 0)
        }
        loadingOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Ui.bg(theme))
            visibility = View.GONE
            isClickable = true
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.mipmap.ic_launcher)
                layoutParams = LinearLayout.LayoutParams(
                    Ui.dp(this@MainActivity, 64), Ui.dp(this@MainActivity, 64),
                ).apply { gravity = Gravity.CENTER_HORIZONTAL }
            })
            addView(ProgressBar(this@MainActivity).apply {
                indeterminateTintList = ColorStateList.valueOf(Ui.ORANGE)
                layoutParams = LinearLayout.LayoutParams(
                    Ui.dp(this@MainActivity, 36), Ui.dp(this@MainActivity, 36),
                ).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = Ui.dp(this@MainActivity, 18)
                }
            })
            addView(loadingLabel)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

        downloadFab = Button(this).apply {
            text = "⬇"
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = Ui.emberGradient(this@MainActivity, UiDesign.RADIUS_PILL)
            elevation = Ui.dp(this@MainActivity, UiDesign.ELEV_FLOATING).toFloat()
            if (Build.VERSION.SDK_INT >= 28) outlineSpotShadowColor = Ui.ORANGE
            visibility = View.GONE
            Ui.addPressScale(this)
            setOnClickListener { onDownloadButtonTapped() }
        }

        suggestionsAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        suggestionsList = ListView(this).apply {
            adapter = suggestionsAdapter
            visibility = View.GONE
            divider = null
            setPadding(Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 4),
                Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 320),
            )
            setOnItemClickListener { _, _, pos, _ ->
                val suggestion = currentSuggestions.getOrNull(pos) ?: return@setOnItemClickListener
                hideSuggestions()
                loadUrlInActiveTab(suggestion.url)
            }
        }
        // Bottom bar (thumb reach): back · forward · home · tabs · menu.
        tabButton = bottomButton("▦", "Tabs") { showTabPicker() }
        bottomButtons = listOf(
            bottomButton("⌂", "Home") { currentPage = "home"; loadAddress(BrowserTab.HOME_URL) },
            bottomButton("🧰", "Tools") { showTools() },
            tabButton,
            bottomButton("👤", "Me") { showMe() },
            bottomButton("⋮", "Menu") { showMenu() },
        )
        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 6), Ui.dp(this@MainActivity, 4),
                Ui.dp(this@MainActivity, 6), Ui.dp(this@MainActivity, 6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this@MainActivity, UiDesign.BOTTOM_BAR_HEIGHT),
            )
            elevation = Ui.dp(this@MainActivity, 6).toFloat()
            bottomButtons.forEach { addView(it) }
        }
        root.addView(toolbar)
        root.addView(Ui.divider(this, theme).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, Ui.dp(this@MainActivity, 1)),
            )
        })
        root.addView(suggestionsList)
        root.addView(progressBar)
        root.addView(findBar)
        root.addView(webContainer)
        root.addView(Ui.divider(this, theme).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, Ui.dp(this@MainActivity, 1)),
            )
        })
        root.addView(bottomBar)
        setContentView(root)
        applyChromeTheme()
    }

    /** In-app back: page history first, then home. Always visible. */
    private fun goBackInApp() {
        if (tabs.isEmpty()) return
        val wv = activeTab.webView
        when {
            activeTab.isHome -> Unit // already home; button stays visible
            wv != null && wv.canGoBack() -> wv.goBack()
            else -> loadAddress(BrowserTab.HOME_URL)
        }
        updateNavButtons()
    }

    private fun updateNavButtons() {
        if (!::backButton.isInitialized || tabs.isEmpty()) return
        val wv = tabs.getOrNull(activeTabIndex)?.webView
        val canBack = tabs.getOrNull(activeTabIndex)?.isHome == false
        backButton.alpha = if (canBack) 1f else 0.45f
        if (::forwardButton.isInitialized) {
            forwardButton.alpha =
                if (wv != null && wv.canGoForward()) 1f else 0.35f
        }
    }

    /** Show the full-area loading overlay for [tab] until first paint. */
    private fun showLoading(tab: BrowserTab, url: String) {
        if (!::loadingOverlay.isInitialized) return
        loadingForTabId = tab.id
        val host = AdBlock.hostOf(url).ifBlank { url }
        loadingLabel.text = "Loading $host…"
        (loadingOverlay.parent as? ViewGroup)?.removeView(loadingOverlay)
        webContainer.addView(loadingOverlay)
        loadingOverlay.bringToFront()
        loadingOverlay.alpha = 1f
        loadingOverlay.visibility = View.VISIBLE
        attachFab()
    }

    private fun hideLoading() {
        if (!::loadingOverlay.isInitialized) return
        if (loadingOverlay.visibility != View.VISIBLE) return
        loadingForTabId = null
        loadingOverlay.animate().alpha(0f)
            .setDuration(UiDesign.ANIM_FADE_MS)
            .withEndAction {
                loadingOverlay.visibility = View.GONE
                loadingOverlay.alpha = 1f
                (loadingOverlay.parent as? ViewGroup)?.removeView(loadingOverlay)
            }.start()
    }

    private fun applyChromeTheme() {
        if (!::toolbar.isInitialized) return
        val incognito = tabs.getOrNull(activeTabIndex)?.incognito == true
        val barColor = if (incognito) Ui.incognitoBg() else Ui.bg(theme)
        if (incognito) toolbar.setBackgroundColor(barColor)
        else toolbar.background = Ui.pageGradient(theme)
        findBar.setBackgroundColor(if (incognito) Ui.incognitoBg() else Ui.surface(theme))
        root.setBackgroundColor(Ui.bg(theme))
        if (::bottomBar.isInitialized) {
            bottomBar.background = if (incognito) {
                Ui.rounded(this, Ui.incognitoSurface(), 0)
            } else {
                Ui.glass(this, theme, 0)
            }
            bottomBar.elevation = Ui.dp(this, UiDesign.ELEV_FLOATING).toFloat()
            // Premium bottom nav: selected item gets an ember pill.
            val activeIdx = when (currentPage) {
                "tools" -> 1; "me" -> 3; else -> 0
            }
            bottomButtons.forEachIndexed { i, btn ->
                val selected = i == activeIdx && !incognito
                btn.setTextColor(
                    when {
                        incognito -> Color.WHITE
                        selected -> Ui.ORANGE
                        else -> Ui.muted(theme)
                    },
                )
                btn.typeface = Typeface.create(
                    "sans-serif-medium",
                    if (selected) Typeface.BOLD else Typeface.NORMAL,
                )
                btn.background = if (selected) {
                    Ui.rounded(this, Ui.emberSoft(theme), UiDesign.RADIUS_PILL)
                } else {
                    Ui.rounded(this, Color.TRANSPARENT, UiDesign.RADIUS_PILL)
                }
            }
        }
        if (::omnibox.isInitialized) {
            val focused = ::addressBar.isInitialized && addressBar.hasFocus()
            omnibox.background = when {
                incognito -> Ui.rounded(this, Ui.incognitoSurface(), UiDesign.RADIUS_PILL)
                focused -> Ui.rounded(this, Ui.raised(theme),
                    UiDesign.RADIUS_PILL, Ui.ORANGE)
                else -> Ui.glass(this, theme, UiDesign.RADIUS_PILL)
            }
            omnibox.elevation = Ui.dp(
                this, if (focused) UiDesign.ELEV_RAISED else UiDesign.ELEV_CARD,
            ).toFloat()
            if (Build.VERSION.SDK_INT >= 28) {
                omnibox.outlineSpotShadowColor = Ui.ORANGE
            }
        }
        if (::suggestionsList.isInitialized) {
            suggestionsList.setBackgroundColor(Ui.surface(theme))
        }
        if (::webContainer.isInitialized) {
            webContainer.setBackgroundColor(
                if (incognito) Ui.incognitoBg() else Ui.bg(theme),
            )
        }
        if (::loadingOverlay.isInitialized) {
            loadingOverlay.setBackgroundColor(
                if (incognito) Ui.incognitoBg() else Ui.bg(theme),
            )
            loadingLabel.setTextColor(
                if (incognito) Color.WHITE else Ui.muted(theme),
            )
        }
        updateNavButtons()
        addressBar.setTextColor(if (incognito) Color.WHITE else Ui.text(theme))
        addressBar.setHintTextColor(Ui.muted(theme))
        findInput.setTextColor(if (incognito) Color.WHITE else Ui.text(theme))
        findInput.setHintTextColor(Ui.muted(theme))
        window.statusBarColor = barColor
        window.navigationBarColor =
            if (incognito) Ui.incognitoSurface() else Ui.surface(theme)
        if (Build.VERSION.SDK_INT >= 23) {
            var flags = window.decorView.systemUiVisibility
            val lightBars = !incognito && !Ui.isDark(theme)
            flags = if (lightBars) {
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            } else {
                flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            }
            window.decorView.systemUiVisibility = flags
        }
    }

    // ---------- Navigation / tabs ----------

    private fun loadAddress(input: String) {
        val url = resolveAddressInput(input, settings)
        loadUrlInActiveTab(url)
    }

    private fun loadUrlInActiveTab(url: String, safetyChecked: Boolean = false) {
        try {
            loadUrlInActiveTabUnsafe(url, safetyChecked)
        } catch (t: Throwable) {
            // v0.3.3: Exception-only guards missed Errors (OOM etc.) —
            // tapping the X tile still force-stopped on the user's phone.
            CrashLog.record(this, "loadUrlInActiveTab($url)", t)
            recoverToHome()
            // If the phone's WebView itself is broken, every site fails
            // the same way — offer the external-browser escape hatch.
            runCatching {
                AlertDialog.Builder(this)
                    .setTitle("Page couldn't open")
                    .setMessage(
                        "Forge recovered to home. The error was saved in " +
                            "Settings > Diagnostics. You can also open this " +
                            "link in another browser app.",
                    )
                    .setPositiveButton("Open in other browser") { _, _ ->
                        runCatching {
                            startActivity(
                                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)),
                            )
                        }
                    }
                    .setNegativeButton("Stay in Forge", null)
                    .show()
            }
        }
    }

    private fun recoverToHome() {
        if (recoveringHome) return
        recoveringHome = true
        try {
            val tab = tabs.getOrNull(activeTabIndex) ?: return
            tab.url = BrowserTab.HOME_URL
            tab.detectedMedia = emptyList()
            addressBar.setText("")
            showHome()
        } catch (t: Throwable) {
            CrashLog.record(this, "recoverToHome", t)
        } finally {
            recoveringHome = false
        }
    }

    private fun loadUrlInActiveTabUnsafe(url: String, safetyChecked: Boolean = false) {
        val tab = activeTab
        if (!safetyChecked && settings.safeBrowsing && url.startsWith("http")) {
            val verdict = UrlSafety.assess(url)
            val host = AdBlock.hostOf(url)
            if (verdict.risk == UrlRisk.DANGEROUS && tab.safetyApprovedHost != host) {
                showSafetyWarning(url, verdict.reasons)
                return
            }
        }
        tab.url = url
        tab.detectedMedia = emptyList()
        updateFab()
        if (url == BrowserTab.HOME_URL) {
            hideLoading()
            addressBar.setText("")
            showHome()
            updateNavButtons()
            return
        }
        hideHome()
        showLoading(tab, url)
        trimBackgroundWebViews(keep = 3)
        val webView = tab.webView ?: createWebView(tab).also { tab.webView = it }
        // Heavy sites get the mobile UA + settled-page injection even
        // in desktop mode (desktop X bundle OOMs low-RAM phones).
        applyWebSettings(webView, url)
        attachWebView(webView)
        val doNotTrack = settings.doNotTrack
        webView.post {
            try {
                if (doNotTrack) {
                    webView.loadUrl(url, mapOf("DNT" to "1"))
                } else {
                    webView.loadUrl(url)
                }
            } catch (t: Throwable) {
                CrashLog.record(this@MainActivity, "webView.loadUrl($url)", t)
                recoverToHome()
            }
        }
        addressBar.setText(url)
        updateLockIcon()
    }

    /** Speed-dial/bookmark click: defensive — a bad shortcut must never crash. */
    private fun loadShortcut(url: String) {
        try {
            if (UrlRouter.isLoadableShortcut(url)) {
                loadUrlInActiveTab(url)
            } else {
                // Non-web shortcut (intent/app scheme): route it, don't load raw.
                handleExternalUrl(url)
            }
        } catch (t: Throwable) {
            CrashLog.record(this, "loadShortcut($url)", t)
            Toast.makeText(this, "Couldn't open that shortcut", Toast.LENGTH_LONG).show()
            recoverToHome()
        }
    }

    /** Open a web URL in Forge: downloadable files download in-app. */
    private fun openInForge(url: String) {
        if (UrlRouter.isDownloadUrl(url)) {
            startDownload(url, FileNames.fromUrl(url), activeTab)
        } else {
            loadUrlInActiveTab(url)
        }
    }

    /** Hand a non-web URL to another app, with web fallback + feedback. */
    private fun handleExternalUrl(url: String) {
        val decision = UrlRouter.decide(url)
        try {
            when (decision.action) {
                RouteAction.INTENT_WITH_FALLBACK -> {
                    // Defence in depth: even if routing changes, a
                    // browser package or web target never leaves Forge.
                    val webTarget = UrlRouter.intentWebTarget(url)
                        ?: decision.fallbackUrl
                    if (UrlRouter.isBrowserPackage(UrlRouter.intentPackage(url)) ||
                        (UrlRouter.intentPackage(url) == null &&
                            webTarget != null)
                    ) {
                        if (webTarget != null) openInForge(webTarget)
                        else Toast.makeText(
                            this, "Staying in Forge", Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                        intent.addCategory(Intent.CATEGORY_BROWSABLE)
                        intent.component = null
                        intent.selector = null
                        intent.setPackage(null)
                        startActivity(intent)
                    }
                }
                RouteAction.EXTERNAL_APP ->
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                RouteAction.LOAD_IN_WEBVIEW ->
                    openInForge(decision.fallbackUrl ?: url)
                RouteAction.RETRY -> activeTab.webView?.loadUrl(activeTab.url)
                RouteAction.IGNORE_SILENT -> Unit
                RouteAction.IGNORE_WITH_NOTICE ->
                    Toast.makeText(this, decision.notice, Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            // App not installed / not launchable: web fallback or honest toast.
            val fallback = decision.fallbackUrl
            if (!fallback.isNullOrBlank()) {
                loadUrlInActiveTab(fallback)
            } else {
                Toast.makeText(
                    this, "That app isn't installed on this phone",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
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
        tabButton.text = "▦ ${tabs.size}\nTabs"
        if (::tabCountButton.isInitialized) tabCountButton.text = tabs.size.toString()
        applyChromeTheme()
        if (tab.isHome) {
            addressBar.setText("")
            showHome()
        } else {
            hideHome()
            val webView = tab.webView ?: createWebView(tab).also { tab.webView = it }
            attachWebView(webView)
            suppressSuggestions = true
            addressBar.setText(webView.url ?: tab.url)
            suppressSuggestions = false
            if (webView.url == null) loadUrlInActiveTab(tab.url)
        }
        updateFab()
        updateLockIcon()
        updateNavButtons()
        saveSession()
    }

    private fun attachWebView(webView: WebView) {
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.setBackgroundColor(Ui.bg(theme))
        webContainer.setBackgroundColor(Ui.bg(theme))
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

    /** Tab carousel: swipeable premium cards, tap to switch. */
    private fun showTabPicker() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 12),
                Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 12))
        }
        lateinit var dialog: AlertDialog
        tabs.forEachIndexed { i, tab ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = if (i == activeTabIndex) {
                    Ui.emberGradient(this@MainActivity, 20)
                } else {
                    Ui.card(this@MainActivity, theme, 20)
                }
                elevation = Ui.dp(this@MainActivity, UiDesign.ELEV_RAISED).toFloat()
                setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 16),
                    Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 16))
                layoutParams = LinearLayout.LayoutParams(
                    Ui.dp(this@MainActivity, 190), Ui.dp(this@MainActivity, 230),
                ).apply { rightMargin = Ui.dp(this@MainActivity, 12) }
            }
            val fg = if (i == activeTabIndex) Color.WHITE else Ui.text(theme)
            card.addView(TextView(this).apply {
                text = (if (tab.incognito) "🕶 " else "🌐 ") +
                    tab.title.ifBlank { "Home" }
                textSize = 16f; maxLines = 3
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(fg)
            })
            card.addView(TextView(this).apply {
                text = tab.url
                textSize = 11.5f; maxLines = 3
                setTextColor(if (i == activeTabIndex) Color.argb(220, 255, 255, 255)
                    else Ui.muted(theme))
                setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
            })
            card.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
            })
            card.addView(TextView(this).apply {
                text = if (i == activeTabIndex) "● Current tab" else "Tap to open"
                textSize = 12f; setTextColor(fg)
            })
            Ui.addPressScale(card)
            Ui.springIn(card, i)
            card.setOnClickListener { dialog.dismiss(); splitMode = false; switchToTab(i) }
            card.setOnLongClickListener {
                dialog.dismiss()
                if (tabs.size > 1) {
                    activeTabIndex = i; closeActiveTab()
                }
                true
            }
            row.addView(card)
        }
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = Ui.card(this@MainActivity, theme, 20)
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@MainActivity, 150), Ui.dp(this@MainActivity, 230),
            )
            addView(TextView(this@MainActivity).apply {
                text = "＋"; textSize = 36f; gravity = Gravity.CENTER
                setTextColor(Ui.ORANGE)
            })
            addView(TextView(this@MainActivity).apply {
                text = "New tab"; gravity = Gravity.CENTER
                setTextColor(Ui.text(theme))
            })
            Ui.addPressScale(this)
            setOnClickListener { dialog.dismiss(); openTab(BrowserTab.HOME_URL) }
        })
        val scroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
        dialog = AlertDialog.Builder(this)
            .setTitle("Tabs (${tabs.size}) · long-press card to close")
            .setView(scroll)
            .setPositiveButton("⧉ Split tabs") { _, _ -> toggleSplitTabs() }
            .setNeutralButton("More…") { _, _ -> showTabActions() }
            .setNegativeButton("Close", null)
            .create()
        dialog.show()
    }

    private fun showTabActions() {
        val items = arrayOf(
            "🕶 New incognito tab",
            "⧉ Duplicate tab",
            "🏷 Tab group…",
            "↩ Recently closed (${closedTabs.size})",
            "✕ Close all tabs",
        )
        AlertDialog.Builder(this)
            .setTitle("Tab actions")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> openTab(BrowserTab.HOME_URL, incognito = true)
                    1 -> openTab(
                        activeTab.webView?.url ?: activeTab.url,
                        incognito = activeTab.incognito,
                    )
                    2 -> promptTabGroup()
                    3 -> showRecentlyClosed()
                    4 -> closeAllTabs()
                }
            }
            .show()
    }

    private fun promptTabGroup() {
        val input = EditText(this).apply {
            hint = "Group name (empty = no group)"
            setText(activeTab.group.orEmpty())
        }
        AlertDialog.Builder(this)
            .setTitle("Tab group")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                activeTab.group = input.text.toString().trim().ifBlank { null }
                Toast.makeText(
                    this,
                    activeTab.group?.let { "Tab in group \"$it\"" } ?: "Tab ungrouped",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showRecentlyClosed() {
        if (closedTabs.isEmpty()) {
            Toast.makeText(this, "No recently closed tabs", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = closedTabs.map { "${it.title}\n${it.url}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Recently closed")
            .setItems(labels) { _, which ->
                val tab = closedTabs[which]
                closedTabs = closedTabs.filterNot { it.url == tab.url }
                Stores.saveClosedTabs(this, closedTabs)
                openTab(tab.url)
            }
            .show()
    }

    private fun closeAllTabs() {
        tabs.filter { !it.incognito }.forEach { tab ->
            closedTabs = ClosedTabRules.push(
                closedTabs,
                ClosedTab(tab.webView?.url ?: tab.url, tab.title, System.currentTimeMillis()),
            )
        }
        Stores.saveClosedTabs(this, closedTabs)
        val hadIncognito = tabs.any { it.incognito }
        tabs.forEach { it.webView?.destroy() }
        tabs.clear()
        if (hadIncognito) {
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
        }
        openTab(BrowserTab.HOME_URL)
    }

    private fun closeActiveTab() {
        val removed = tabs.removeAt(activeTabIndex)
        if (!removed.incognito) {
            closedTabs = ClosedTabRules.push(
                closedTabs,
                ClosedTab(
                    removed.webView?.url ?: removed.url,
                    removed.title,
                    System.currentTimeMillis(),
                ),
            )
            Stores.saveClosedTabs(this, closedTabs)
        }
        removed.webView?.destroy()
        if (removed.incognito && tabs.none { it.incognito }) {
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
        // Don't destroy the AdView synchronously inside a tile click:
        // pause + detach now, destroy after navigation settles.
        val banner = homeBanner
        homeBanner = null
        if (banner != null) {
            runCatching { banner.pause() }
            runCatching { (banner.parent as? ViewGroup)?.removeView(banner) }
            banner.postDelayed({ runCatching { banner.destroy() } }, 2_000L)
        }
        homeView?.let { (it.parent as? ViewGroup)?.removeView(it) }
        homeView = null
    }


    // ---------- Tools & Me pages (Phoenix-style grouped cards) ----------

    private fun pageScroll(column: LinearLayout) {
        hideHome()
        hideLoading()
        webContainer.removeAllViews()
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.bg(theme))
            isVerticalScrollBarEnabled = false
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
        applyChromeTheme()
    }

    private fun pageColumn(title: String): LinearLayout {
        val column = Ui.column(this, theme).apply {
            setPadding(Ui.dp(this@MainActivity, UiDesign.SPACE_PAGE),
                Ui.dp(this@MainActivity, 10),
                Ui.dp(this@MainActivity, UiDesign.SPACE_PAGE),
                Ui.dp(this@MainActivity, 28))
        }
        column.addView(TextView(this).apply {
            text = title
            textSize = UiDesign.TYPE_DISPLAY
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Ui.text(theme))
            setPadding(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 10),
                0, Ui.dp(this@MainActivity, 6))
        })
        column.addView(View(this).apply {
            background = Ui.emberGradient(this@MainActivity, UiDesign.RADIUS_PILL)
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@MainActivity, 44), Ui.dp(this@MainActivity, 4),
            ).apply {
                leftMargin = Ui.dp(this@MainActivity, 4)
                bottomMargin = Ui.dp(this@MainActivity, 6)
            }
        })
        return column
    }

    /** One grouped card containing rows (icon, label, value, chevron). */
    private fun groupedCard(
        rows: List<Triple<String, String, String>>,
        onRow: (Int) -> Unit,
    ): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.card(this@MainActivity, theme, UiDesign.RADIUS_CARD)
            elevation = Ui.dp(this@MainActivity, UiDesign.ELEV_CARD).toFloat()
            setPadding(Ui.dp(this@MainActivity, 6), Ui.dp(this@MainActivity, 6),
                Ui.dp(this@MainActivity, 6), Ui.dp(this@MainActivity, 6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = Ui.dp(this@MainActivity, 6) }
        }
        rows.forEachIndexed { i, (icon, label, value) ->
            if (i > 0) card.addView(Ui.divider(this, theme).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, Ui.dp(this@MainActivity, 1)),
                ).apply {
                    leftMargin = Ui.dp(this@MainActivity, 52)
                    topMargin = 0; bottomMargin = 0
                }
            })
            card.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Ui.dp(this@MainActivity, 10), Ui.dp(this@MainActivity, 13),
                    Ui.dp(this@MainActivity, 10), Ui.dp(this@MainActivity, 13))
                addView(TextView(this@MainActivity).apply {
                    text = icon; textSize = 19f; gravity = Gravity.CENTER
                    background = Ui.rounded(this@MainActivity, Ui.emberSoft(theme),
                        UiDesign.RADIUS_CHIP)
                    layoutParams = LinearLayout.LayoutParams(
                        Ui.dp(this@MainActivity, 40), Ui.dp(this@MainActivity, 40),
                    ).apply { rightMargin = Ui.dp(this@MainActivity, 12) }
                })
                addView(TextView(this@MainActivity).apply {
                    text = label; textSize = 15.5f
                    setTextColor(Ui.text(theme))
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f,
                    )
                })
                if (value.isNotBlank()) addView(TextView(this@MainActivity).apply {
                    text = value; textSize = 13f; setTextColor(Ui.muted(theme))
                    setPadding(0, 0, Ui.dp(this@MainActivity, 6), 0)
                })
                addView(TextView(this@MainActivity).apply {
                    text = "›"; textSize = 20f; setTextColor(Ui.muted(theme))
                })
                Ui.addPressScale(this)
                setOnClickListener { onRow(i) }
            })
        }
        Ui.fadeIn(card)
        return card
    }

    private fun toolGridCard(
        icon: String, label: String, count: String, onClick: () -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = Ui.pressable(this@MainActivity, theme, UiDesign.RADIUS_TILE)
        elevation = Ui.dp(this@MainActivity, UiDesign.ELEV_CARD).toFloat()
        setPadding(6, Ui.dp(this@MainActivity, 16), 6, Ui.dp(this@MainActivity, 12))
        layoutParams = GridLayout.LayoutParams().apply {
            width = 0
            columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            setMargins(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4),
                Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4))
        }
        addView(TextView(this@MainActivity).apply {
            text = icon; textSize = 24f; gravity = Gravity.CENTER
            background = Ui.rounded(this@MainActivity, Ui.emberSoft(theme),
                UiDesign.RADIUS_PILL)
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@MainActivity, 52), Ui.dp(this@MainActivity, 52),
            )
            setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        })
        addView(TextView(this@MainActivity).apply {
            text = label; textSize = 12.5f; gravity = Gravity.CENTER; maxLines = 1
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Ui.text(theme))
            setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0)
        })
        addView(TextView(this@MainActivity).apply {
            text = count; textSize = 11f; gravity = Gravity.CENTER
            setTextColor(Ui.muted(theme))
        })
        Ui.addPressScale(this)
        setOnClickListener { onClick() }
    }

    private fun showTools() {
        currentPage = "tools"
        val column = pageColumn("🧰 Tools")
        val downloads = DownloadEngine.queue.all().size
        val bookmarks = Stores.bookmarks(this).size
        val history = Stores.history(this).size
        val reading = Stores.readingList(this).size

        column.addView(Ui.sectionHeader(this, "Everyday tools", theme))
        val grid = GridLayout(this).apply { columnCount = 3 }
        grid.addView(toolGridCard("💬", "Status Saver", "WhatsApp") {
            startActivity(Intent(this, StatusSaverActivity::class.java))
        })
        grid.addView(toolGridCard("⬇", "Downloads", "$downloads files") {
            startActivity(Intent(this, DownloadsActivity::class.java))
        })
        grid.addView(toolGridCard("📁", "File manager", "Browse") {
            startActivity(Intent(this, FilesActivity::class.java))
        })
        grid.addView(toolGridCard("🎵", "Music", "Downloads") {
            startActivity(Intent(this, DownloadsActivity::class.java))
        })
        grid.addView(toolGridCard("🔖", "Bookmarks", "$bookmarks saved") {
            startActivity(Intent(this, HistoryActivity::class.java))
        })
        grid.addView(toolGridCard("📚", "Reading list", "$reading saved") {
            showReadingList()
        })
        column.addView(grid)

        // Premium: privacy shield + data meter + smart tools.
        val privacy = PrivacyScore.compute(settings)
        column.addView(Ui.sectionHeader(this, "✨ Premium", theme))
        column.addView(groupedCard(listOf(
            Triple("🛡", "Privacy shield", "${privacy.score}/100 · ${privacy.grade}"),
            Triple("⚡", "Data saver meter",
                DataSaverMeter.label(settings.blockedCount, settings.dataSaver)),
            Triple("🧹", "One-tap clean", "Cache only"),
            Triple("📚", "Offline reading", "$reading saved"),
            Triple("📖", "Novel reader", "Paste text"),
            Triple("🔁", "Converter", "Units + currency"),
            Triple("📋", "Clipboard", "${Prefs.clips(this).size} saved"),
            Triple("📊", "Site usage", "Est. data"),
            Triple("🕶", "Incognito", "Private tab"),
        )) { i ->
            when (i) {
                0 -> showPrivacyShield()
                1 -> {
                    updateSettings(settings.copy(dataSaver = !settings.dataSaver))
                    Toast.makeText(this,
                        "Data saver ${if (settings.dataSaver) "ON" else "OFF"} · " +
                            DataSaverMeter.label(settings.blockedCount, settings.dataSaver),
                        Toast.LENGTH_LONG).show()
                    showTools()
                }
                2 -> oneTapClean()
                3 -> showReadingList()
                4 -> promptNovelReader()
                5 -> showConverter()
                6 -> showClipboard()
                7 -> showSiteStats()
                8 -> openTab(BrowserTab.HOME_URL, incognito = true)
            }
        })

        column.addView(Ui.sectionHeader(this, "🧰 Local tools", theme))
        val priceCount = PriceTracker.decode(Prefs.localTool(this, "prices")).size
        val expenses = ExpenseTracker.decode(Prefs.localTool(this, "expenses"))
        val habits = HabitTracker.decode(Prefs.localTool(this, "habits"))
        val today = HabitTracker.todayEpochDay()
        column.addView(groupedCard(listOf(
            Triple("🏷", "Price tracker", "$priceCount items"),
            Triple("💼", "Job alerts", "Remote RSS"),
            Triple("📈", "Crypto & forex", "Live"),
            Triple("💸", "Expense tracker",
                "₦${"%,.0f".format(ExpenseTracker.monthTotal(expenses, System.currentTimeMillis()))} this month"),
            Triple("🔥", "Habit streaks",
                habits.maxOfOrNull { it.streak(today) }?.let { "best $it days" } ?: "Start"),
            Triple("🎨", "Accent theme", AccentThemes.byName(Prefs.accentName(this)).name),
            Triple("↗", "Share Forge", "Invite"),
        )) { i ->
            when (i) {
                0 -> showPriceTracker()
                1 -> showJobAlerts()
                2 -> showCryptoForex()
                3 -> showExpenses()
                4 -> showHabits()
                5 -> showAccentThemes()
                6 -> shareForge()
            }
        })
        column.addView(Ui.sectionHeader(this, "🔜 Coming soon", theme))
        column.addView(groupedCard(listOf(
            Triple("☁", "Cloud sync", "Coming soon"),
            Triple("🧩", "Extensions", "Coming soon"),
            Triple("🤖", "AI chat", "Coming soon"),
        )) { i ->
            val msg = listOf(
                "Cloud sync needs accounts + a server. Not faked — " +
                    "your data stays on this phone until it ships properly.",
                "Chrome extensions need a Chromium fork. On the roadmap, " +
                    "not faked here.",
                "AI chat needs a model provider + keys. Smart summary " +
                    "already works on-device; full chat is coming soon.",
            )[i]
            AlertDialog.Builder(this)
                .setTitle("🔜 Coming soon")
                .setMessage(msg)
                .setPositiveButton("Got it", null)
                .show()
        })

        column.addView(Ui.sectionHeader(this, "🧹 Junk clean", theme))
        column.addView(groupedCard(listOf(
            Triple("🗂", "Cached images & files", "Free space"),
            Triple("🕘", "Browsing history", "$history pages"),
            Triple("🍪", "Cookies & site data", ""),
            Triple("⬇", "Download history", "$downloads items"),
            Triple("🧹", "Clear browsing data…", "Choose"),
        )) { showClearData() })

        column.addView(Ui.sectionHeader(this, "Protection", theme))
        column.addView(groupedCard(listOf(
            Triple("🛡", "Ad & tracker blocker",
                if (settings.adBlockEnabled) "${settings.blockedCount} blocked" else "Off"),
            Triple("🕶", "Incognito tab", "Private"),
            Triple("📉", "Data saver", if (settings.dataSaver) "On" else "Off"),
            Triple("⚙", "All settings", ""),
        )) { i ->
            when (i) {
                1 -> openTab(BrowserTab.HOME_URL, incognito = true)
                else -> startActivity(Intent(this, SettingsActivity::class.java))
            }
        })
        pageScroll(column)
    }

    private fun showMe() {
        currentPage = "me"
        val column = pageColumn("👤 Me")
        val pass = Prefs.downloadPass(this)
        val nowMs = System.currentTimeMillis()

        // Profile card (anonymous brand, no real photo/name).
        val profile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.emberGradient(this@MainActivity, 24)
            elevation = Ui.dp(this@MainActivity, UiDesign.ELEV_RAISED).toFloat()
            setPadding(Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 18),
                Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 18))
        }
        profile.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@MainActivity, 58), Ui.dp(this@MainActivity, 58),
            ).apply { rightMargin = Ui.dp(this@MainActivity, 14) }
        })
        val profileText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        profileText.addView(TextView(this).apply {
            text = "Blxkhearted Xvn"
            textSize = 19f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        profileText.addView(TextView(this).apply {
            text = when {
                Prefs.isPro(this@MainActivity) -> "★ Forge Pro · no ads"
                pass.passActive(nowMs) ->
                    "Download pass · ${formatPassRemaining(pass.passRemainingMs(nowMs))} left"
                else -> "Free · downloads ${pass.progressLabel()}"
            }
            textSize = 13f
            setTextColor(Color.argb(235, 255, 255, 255))
        })
        profile.addView(profileText)
        Ui.fadeIn(profile)
        column.addView(profile)

        column.addView(Ui.sectionHeader(this, "My stuff", theme))
        column.addView(groupedCard(listOf(
            Triple("🔖", "Favourites", "${Stores.bookmarks(this).size}"),
            Triple("🕘", "History", "${Stores.history(this).size}"),
            Triple("⬇", "My downloads", "${DownloadEngine.queue.all().size}"),
            Triple("📚", "Reading list", "${Stores.readingList(this).size}"),
        )) { i ->
            when (i) {
                2 -> startActivity(Intent(this, DownloadsActivity::class.java))
                3 -> showReadingList()
                else -> startActivity(Intent(this, HistoryActivity::class.java))
            }
        })

        column.addView(Ui.sectionHeader(this, "My feeds", theme))
        column.addView(groupedCard(listOf(
            Triple("📰", "My news", ""),
            Triple("⚽", "Football", ""),
            Triple("📖", "Novels", ""),
            Triple("🎵", "Music", ""),
        )) { i ->
            when (i) {
                0 -> { feedTab = "For you"; currentPage = "home"; showHome() }
                1 -> { feedTab = "Football"; currentPage = "home"; showHome() }
                2 -> { feedTab = "Novel"; currentPage = "home"; showHome() }
                else -> startActivity(Intent(this, DownloadsActivity::class.java))
            }
        })

        column.addView(Ui.sectionHeader(this, "Settings", theme))
        column.addView(groupedCard(listOf(
            Triple("🌐", "Browsing", settings.searchEngine.label),
            Triple("🎨", "Appearance", settings.theme.label),
            Triple("🔐", "Privacy & data", ""),
            Triple("🧹", "Clear browsing data…", "Choose"),
            Triple("ℹ", "About Forge Browser", "v" + BuildConfig.VERSION_NAME),
        )) { i ->
            if (i == 3) showClearData()
            else startActivity(Intent(this, SettingsActivity::class.java))
        })
        pageScroll(column)
    }


    private fun showHome() {
        hideHome()
        webContainer.removeAllViews()
        var section = 0
        val column = Ui.column(this, theme).apply {
            setPadding(Ui.dp(this@MainActivity, UiDesign.SPACE_PAGE),
                Ui.dp(this@MainActivity, 14),
                Ui.dp(this@MainActivity, UiDesign.SPACE_PAGE),
                Ui.dp(this@MainActivity, 28))
        }

        currentPage = "home"
        // Slim Phoenix-style header: greeting + pass chip only.
        // (The top rounded search pill is the omnibox in the toolbar.)
        val pass = Prefs.downloadPass(this)
        val nowMs = System.currentTimeMillis()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 6),
                Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 2))
        }
        val greetBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f,
            )
        }
        greetBox.addView(TextView(this).apply {
            text = PersonalGreeting.headline(java.util.Calendar.getInstance()
                .get(java.util.Calendar.HOUR_OF_DAY))
            textSize = 21f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Ui.text(theme))
        })
        greetBox.addView(TextView(this).apply {
            text = PersonalGreeting.subtitle(
                settings.blockedCount,
                DownloadEngine.queue.all().count { it.state.isActive },
                Stores.readingList(this@MainActivity).size,
            )
            textSize = 12.5f
            setTextColor(Ui.muted(theme))
            setPadding(0, Ui.dp(this@MainActivity, 2), 0, 0)
        })
        header.addView(greetBox)
        header.addView(TextView(this).apply {
            text = when {
                Prefs.isPro(this@MainActivity) -> "★ Pro"
                pass.passActive(nowMs) ->
                    "⬇ ${formatPassRemaining(pass.passRemainingMs(nowMs))}"
                else -> "⬇ ${pass.progressLabel()}"
            }
            textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Ui.ORANGE)
            background = Ui.rounded(this@MainActivity, Ui.emberSoft(theme),
                UiDesign.RADIUS_PILL)
            setPadding(Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 7),
                Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 7))
            if (!Prefs.isPro(this@MainActivity) && !pass.passActive(nowMs)) {
                Ui.addPressScale(this)
                setOnClickListener { onDownloadButtonTapped() }
            }
        })
        Ui.fadeIn(header, section++)
        column.addView(header)

        // Quick access tiles (brand logos in cards) + add tile.
        
        val dials = Stores.dials(this)
        if (dials.isEmpty()) {
            column.addView(Ui.emptyState(this, "shortcuts", theme,
                cta = "＋ Add shortcut") { promptAddDial() })
        } else {
            val grid = GridLayout(this).apply { columnCount = 5 }
            for (dial in dials) {
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(2, Ui.dp(this@MainActivity, 10), 2, Ui.dp(this@MainActivity, 6))
                    layoutParams = GridLayout.LayoutParams().apply {
                        width = 0
                        columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                        setMargins(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4),
                            Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4))
                    }
                    addView(FrameLayout(this@MainActivity).apply {
                        background = Ui.surfaceGradient(this@MainActivity, theme,
                            UiDesign.RADIUS_PILL)
                        elevation = Ui.dp(this@MainActivity, UiDesign.ELEV_CARD).toFloat()
                        layoutParams = LinearLayout.LayoutParams(
                            Ui.dp(this@MainActivity, 56), Ui.dp(this@MainActivity, 56),
                        )
                        addView(BrandLogoView(this@MainActivity, dial.url, dial.title).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                Ui.dp(this@MainActivity, 40), Ui.dp(this@MainActivity, 40),
                                Gravity.CENTER,
                            )
                        })
                    })
                    addView(TextView(this@MainActivity).apply {
                        text = dial.title
                        textSize = 11.5f
                        gravity = Gravity.CENTER
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setTextColor(Ui.text(theme))
                        setPadding(2, Ui.dp(this@MainActivity, 7), 2, 0)
                    })
                    Ui.addPressScale(this)
                    setOnClickListener { loadShortcut(dial.url) }
                    setOnLongClickListener {
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle(dial.title)
                            .setMessage(dial.url)
                            .setPositiveButton("Remove shortcut") { _, _ ->
                                Stores.saveDials(this@MainActivity,
                                    DialRules.remove(dials, dial.url))
                                showHome()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                        true
                    }
                }
                grid.addView(cell)
            }
            // Add-shortcut tile completes the grid.
            grid.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(2, Ui.dp(this@MainActivity, 10), 2, Ui.dp(this@MainActivity, 6))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4),
                        Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4))
                }
                addView(TextView(this@MainActivity).apply {
                    text = "＋"; textSize = 24f; gravity = Gravity.CENTER
                    setTextColor(Ui.ORANGE)
                    background = Ui.rounded(this@MainActivity, Ui.emberSoft(theme),
                        UiDesign.RADIUS_PILL, Ui.stroke(theme))
                    layoutParams = LinearLayout.LayoutParams(
                        Ui.dp(this@MainActivity, 56), Ui.dp(this@MainActivity, 56),
                    )
                })
                addView(TextView(this@MainActivity).apply {
                    text = "Add"; textSize = 12f; gravity = Gravity.CENTER
                    setTextColor(Ui.text(theme))
                    setPadding(2, Ui.dp(this@MainActivity, 7), 2, 0)
                })
                Ui.addPressScale(this)
                setOnClickListener { promptAddDial() }
            })
            Ui.fadeIn(grid, section++)
            column.addView(grid)
        }

        // Feed tabs (Phoenix underline selector).
        val tabsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(this@MainActivity, 18), 0, 0)
        }
        for (tabName in UiDesign.FEED_TABS) {
            val selected = tabName == feedTab
            tabsRow.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f,
                )
                addView(TextView(this@MainActivity).apply {
                    text = tabName
                    textSize = 13.5f
                    gravity = Gravity.CENTER
                    maxLines = 1
                    typeface = Typeface.create("sans-serif-medium",
                        if (selected) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(if (selected) Ui.ORANGE else Ui.muted(theme))
                    if (selected) background = Ui.rounded(
                        this@MainActivity, Ui.emberSoft(theme), UiDesign.RADIUS_PILL)
                    setPadding(2, Ui.dp(this@MainActivity, 8), 2, Ui.dp(this@MainActivity, 8))
                })
                addView(View(this@MainActivity).apply {
                    background = if (selected) {
                        Ui.emberGradient(this@MainActivity, UiDesign.RADIUS_PILL)
                    } else {
                        Ui.rounded(this@MainActivity, Ui.stroke(theme), UiDesign.RADIUS_PILL)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(this@MainActivity, if (selected) 3 else 1),
                    )
                })
                Ui.addPressScale(this)
                setOnClickListener {
                    if (feedTab != tabName) { feedTab = tabName; showHome() }
                }
            })
        }
        column.addView(tabsRow)

        val showVideos = feedTab == "For you" || feedTab == "Short video"
        val showNews = feedTab != "Short video"
        if (showVideos) {
            val videosBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            column.addView(Ui.sectionHeader(this, "🎬 Short videos", theme,
                action = "↻ Refresh") {
                loadFeedSection(videosBox, isVideo = true, force = true)
            })
            column.addView(videosBox)
            loadFeedSection(videosBox, isVideo = true, force = false)
        }
        if (showNews) {
            val newsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            column.addView(Ui.sectionHeader(this,
                if (feedTab == "For you") "📰 News" else "📰 $feedTab", theme,
                action = "↻ Refresh") {
                loadFeedSection(newsBox, isVideo = false, force = true)
            })
            column.addView(newsBox)
            loadFeedSection(newsBox, isVideo = false, force = false)
        }

        // Adaptive banner on home only (free tier, after consent).
        // Never over browsing content or the download FAB.
        if (bannerVisible(Prefs.isPro(this), AdsManager.canRequestAds)) {
            column.addView(Ui.smallLabel(this, "Ad", theme))
            val banner = AdsManager.bannerView(this)
            homeBanner = banner
            column.addView(banner)
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.bg(theme))
            isVerticalScrollBarEnabled = false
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

    // ---------- Home feeds: news + short videos (real RSS/Atom) ----------

    private val thumbCache = android.util.LruCache<String, Bitmap>(24)
    private val feedFetching = mutableSetOf<String>()

    private fun loadFeedSection(box: LinearLayout, isVideo: Boolean, force: Boolean) {
        val key = if (isVideo) "feed_videos" else "feed_news"
        val (cachedText, fetchedAt) = Prefs.feedCache(this, key)
        val cached = FeedCache.decode(cachedText)
        val now = System.currentTimeMillis()
        renderFeed(box, cached, isVideo, fetchedAt, loading = false, error = null)
        if (!force && !FeedSources.isStale(fetchedAt, now)) return
        synchronized(feedFetching) {
            if (!feedFetching.add(key)) return
        }
        renderFeed(box, cached, isVideo, fetchedAt, loading = true, error = null)
        Thread {
            val sources = if (isVideo) FeedSources.VIDEOS else FeedSources.NEWS
            val all = mutableListOf<FeedItem>()
            for ((source, feedUrl) in sources) {
                try {
                    val conn = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 7000
                        readTimeout = 7000
                        setRequestProperty("User-Agent", "ForgeBrowser/0.3 (Android)")
                    }
                    if (conn.responseCode in 200..299) {
                        val xml = conn.inputStream.bufferedReader().use { it.readText() }
                        all += FeedParser.parse(xml, source, limit = 8)
                    }
                } catch (t: Throwable) {
                    // One dead feed must not kill the section.
                }
            }
            synchronized(feedFetching) { feedFetching.remove(key) }
            val merged = FeedCache.merge(all, cap = if (isVideo) 16 else 24)
            runOnUiThread {
                if (homeView == null) return@runOnUiThread
                if (merged.isNotEmpty()) {
                    val fetchedNow = System.currentTimeMillis()
                    Prefs.saveFeedCache(this, key, FeedCache.encode(merged), fetchedNow)
                    renderFeed(box, merged, isVideo, fetchedNow, loading = false, error = null)
                } else {
                    renderFeed(
                        box, cached, isVideo, fetchedAt, loading = false,
                        error = "Couldn't refresh — check your connection",
                    )
                }
            }
        }.start()
    }

    private fun renderFeed(
        box: LinearLayout,
        items: List<FeedItem>,
        isVideo: Boolean,
        fetchedAtMs: Long,
        loading: Boolean,
        error: String?,
    ) {
        box.removeAllViews()
        val now = System.currentTimeMillis()
        val status = when {
            loading && items.isEmpty() -> "Loading… (needs internet)"
            loading -> "Updating…"
            error != null && items.isNotEmpty() ->
                "$error · showing saved ${FeedSources.relativeTime(fetchedAtMs, now)}"
            error != null -> error
            fetchedAtMs > 0L -> "Updated ${FeedSources.relativeTime(fetchedAtMs, now)}"
            else -> ""
        }
        if (status.isNotEmpty()) {
            box.addView(Ui.smallLabel(this, status, theme))
        }
        if (items.isEmpty()) {
            if (!loading) {
                box.addView(Ui.emptyState(
                    this, if (isVideo) "videos" else "news", theme,
                    cta = "↻ Retry",
                ) { loadFeedSection(box, isVideo, force = true) })
            } else {
                // Skeleton cards while first load runs.
                repeat(3) { i ->
                    box.addView(View(this).apply {
                        background = Ui.card(this@MainActivity, theme, UiDesign.RADIUS_TILE)
                        alpha = 0.55f
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            Ui.dp(this@MainActivity, if (isVideo) 120 else 76),
                        ).apply { bottomMargin = Ui.dp(this@MainActivity, 10) }
                        Ui.shimmer(this)
                    })
                }
            }
            return
        }
        val visible = if (isVideo) items else items.filter {
            UiDesign.feedMatches(feedTab, it.title, it.source)
        }
        if (visible.isEmpty()) {
            box.addView(Ui.emptyState(this, "news", theme, cta = "↻ Refresh") {
                loadFeedSection(box, isVideo = false, force = true)
            })
            return
        }
        if (isVideo) {
            // 2-column video card grid (Phoenix clean layout).
            val grid = GridLayout(this).apply { columnCount = 2 }
            for (item in visible.take(16)) {
                val card = videoCard(item)
                card.layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4),
                        Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 8))
                }
                grid.addView(card)
            }
            box.addView(grid)
        } else {
            for (item in visible.take(20)) box.addView(newsRow(item))
        }
    }

    private fun thumbView(url: String?, widthDp: Int, heightDp: Int): ImageView {
        val image = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@MainActivity, widthDp), Ui.dp(this@MainActivity, heightDp),
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = Ui.rounded(this@MainActivity, Ui.raised(theme), 12)
            clipToOutline = true
        }
        if (url.isNullOrBlank()) return image
        thumbCache.get(url)?.let {
            image.setImageBitmap(it)
            return image
        }
        Thread {
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("User-Agent", "ForgeBrowser/0.3 (Android)")
                }
                if (conn.responseCode in 200..299) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    val bounds = android.graphics.BitmapFactory.Options().apply {
                        inJustDecodeBounds = true
                    }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= 320) sample *= 2
                    val opts = android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = sample
                    }
                    val bitmap = android.graphics.BitmapFactory
                        .decodeByteArray(bytes, 0, bytes.size, opts)
                    if (bitmap != null) {
                        thumbCache.put(url, bitmap)
                        runOnUiThread { image.setImageBitmap(bitmap) }
                    }
                }
            } catch (t: Throwable) {
                // Thumbnail is decoration; the card still works without it.
            }
        }.start()
        return image
    }

    private fun newsRow(item: FeedItem): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.pressable(this@MainActivity, theme, UiDesign.RADIUS_TILE)
            elevation = Ui.dp(this@MainActivity, UiDesign.ELEV_CARD).toFloat()
            setPadding(
                Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 10),
                Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 10),
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = Ui.dp(this@MainActivity, 10) }
            Ui.addPressScale(this)
            setOnClickListener { loadShortcut(item.link) }
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f,
            ).apply { rightMargin = Ui.dp(this@MainActivity, 12) }
            addView(TextView(this@MainActivity).apply {
                text = item.title
                textSize = 15f
                maxLines = 3
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setLineSpacing(0f, 1.2f)
                setTextColor(Ui.text(theme))
            })
            val meta = listOf(
                item.source,
                FeedSources.relativeTime(item.publishedMs, System.currentTimeMillis()),
            ).filter { it.isNotBlank() }.joinToString(" · ")
            addView(TextView(this@MainActivity).apply {
                text = meta
                textSize = 12f
                setTextColor(Ui.muted(theme))
            })
        }
        row.addView(texts)
        row.addView(thumbView(item.thumbnailUrl, 104, 72))
        return row
    }

    private fun videoCard(item: FeedItem): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.pressable(this@MainActivity, theme, UiDesign.RADIUS_TILE)
            elevation = Ui.dp(this@MainActivity, UiDesign.ELEV_CARD).toFloat()
            clipToOutline = true
            setPadding(Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 8),
                Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                rightMargin = Ui.dp(this@MainActivity, 12)
                bottomMargin = Ui.dp(this@MainActivity, 8)
            }
            Ui.addPressScale(this)
            setOnClickListener { loadShortcut(item.link) }
        }
        val thumbFrame = FrameLayout(this)
        thumbFrame.addView(thumbView(item.thumbnailUrl, 150, 84).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 84),
            )
        })
        thumbFrame.addView(TextView(this).apply {
            text = "▶"
            textSize = 20f
            background = Ui.rounded(this@MainActivity,
                Color.argb(170, 0, 0, 0), UiDesign.RADIUS_PILL)
            setPadding(Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 8),
                Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 8))
            setTextColor(Color.WHITE)
            setShadowLayer(6f, 0f, 0f, Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            )
        })
        FeedSources.formatDuration(item.durationSec)?.let { duration ->
            thumbFrame.addView(TextView(this).apply {
                text = duration
                textSize = 11f
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.argb(180, 0, 0, 0))
                setPadding(6, 2, 6, 2)
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.END,
                )
            })
        }
        card.addView(thumbFrame)
        card.addView(TextView(this).apply {
            text = item.title
            textSize = 13f
            maxLines = 2
            setTextColor(Ui.text(theme))
            setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0)
        })
        val meta = listOf(
            item.source,
            FeedSources.relativeTime(item.publishedMs, System.currentTimeMillis()),
        ).filter { it.isNotBlank() }.joinToString(" · ")
        card.addView(TextView(this).apply {
            text = meta
            textSize = 11f
            maxLines = 1
            setTextColor(Ui.muted(theme))
        })
        return card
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

    // ---------- Local tools ----------

    private fun fetchText(url: String): String? = runCatching {
        val conn = (java.net.URL(url).openConnection()
            as java.net.HttpURLConnection).apply {
            connectTimeout = 8000; readTimeout = 8000
            setRequestProperty("User-Agent", "ForgeBrowser/0.3 (Android)")
        }
        if (conn.responseCode in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else null
    }.getOrNull()

    private fun showPriceTracker() {
        val items = PriceTracker.decode(Prefs.localTool(this, "prices"))
        val labels = (listOf("➕ Add item to track") + items.map {
            val hit = if (it.hitTarget) " 🎯" else ""
            "🏷 ${it.name}$hit\nTarget ${it.targetPrice} · Last ${it.lastPrice}"
        }).toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("🏷 Price tracker")
            .setItems(labels) { _, which ->
                if (which == 0) promptAddPrice(items)
                else {
                    val item = items[which - 1]
                    AlertDialog.Builder(this)
                        .setTitle(item.name)
                        .setMessage(
                            "Target: ${item.targetPrice}\nLast seen: ${item.lastPrice}\n" +
                                "Open the page to check the live price, then update it here.",
                        )
                        .setPositiveButton("Open page") { _, _ -> loadShortcut(item.url) }
                        .setNeutralButton("Update price") { _, _ ->
                            promptUpdatePrice(items, which - 1)
                        }
                        .setNegativeButton("Remove") { _, _ ->
                            Prefs.saveLocalTool(this, "prices",
                                PriceTracker.encode(items - item))
                            showPriceTracker()
                        }
                        .show()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun promptAddPrice(items: List<PriceItem>) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val name = EditText(this).apply { hint = "Item name" }
        val url = EditText(this).apply { hint = "Product URL" }
        val target = EditText(this).apply {
            hint = "Target price"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        box.addView(name); box.addView(url); box.addView(target)
        AlertDialog.Builder(this)
            .setTitle("🏷 Track a price")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                if (name.text.isBlank() || url.text.isBlank()) {
                    Toast.makeText(this, "Name + URL needed", Toast.LENGTH_SHORT).show()
                } else {
                    Prefs.saveLocalTool(this, "prices", PriceTracker.encode(
                        items + PriceItem(
                            name.text.toString().trim(),
                            resolveAddressInput(url.text.toString(), settings),
                            target.text.toString().toDoubleOrNull() ?: 0.0,
                        ),
                    ))
                    showPriceTracker()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun promptUpdatePrice(items: List<PriceItem>, index: Int) {
        val input = EditText(this).apply {
            hint = "Current price"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        AlertDialog.Builder(this)
            .setTitle("Update price")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val price = input.text.toString().toDoubleOrNull() ?: return@setPositiveButton
                val updated = items.mapIndexed { i, item ->
                    if (i == index) item.copy(
                        lastPrice = price, checkedMs = System.currentTimeMillis())
                    else item
                }
                Prefs.saveLocalTool(this, "prices", PriceTracker.encode(updated))
                if (updated[index].hitTarget) {
                    Toast.makeText(this, "🎯 Target price hit!", Toast.LENGTH_LONG).show()
                }
                showPriceTracker()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showJobAlerts() {
        Toast.makeText(this, "Loading remote jobs…", Toast.LENGTH_SHORT).show()
        Thread {
            val feeds = listOf(
                "RemoteOK" to "https://remoteok.com/remote-jobs.rss",
                "We Work Remotely" to
                    "https://weworkremotely.com/categories/remote-programming-jobs.rss",
            )
            val jobs = mutableListOf<Pair<String, String>>()
            for ((source, url) in feeds) {
                val xml = fetchText(url) ?: continue
                for (h in RssParser.parse(xml, 12)) {
                    jobs += ("💼 ${h.title} · $source" to h.link)
                }
            }
            runOnUiThread {
                if (jobs.isEmpty()) {
                    Toast.makeText(
                        this, "Couldn't load jobs — check connection",
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("💼 Remote job alerts")
                        .setItems(jobs.map { it.first }.toTypedArray()) { _, which ->
                            loadShortcut(jobs[which].second)
                        }
                        .setNegativeButton("Close", null)
                        .show()
                }
            }
        }.start()
    }

    private fun showCryptoForex() {
        Toast.makeText(this, "Loading rates…", Toast.LENGTH_SHORT).show()
        Thread {
            val lines = mutableListOf<String>()
            // Crypto: CoinGecko public API (no key).
            fetchText(
                "https://api.coingecko.com/api/v3/simple/price" +
                    "?ids=bitcoin,ethereum,solana&vs_currencies=usd",
            )?.let { json ->
                fun price(id: String): String? =
                    Regex("\"$id\"\\s*:\\s*\\{\"usd\"\\s*:\\s*([0-9.]+)")
                        .find(json)?.groupValues?.get(1)
                price("bitcoin")?.let { lines += "₿ BTC  \$$it" }
                price("ethereum")?.let { lines += "Ξ ETH  \$$it" }
                price("solana")?.let { lines += "◎ SOL  \$$it" }
            }
            // Forex: open.er-api.com public rates (USD base).
            fetchText("https://open.er-api.com/v6/latest/USD")?.let { json ->
                fun rate(code: String): String? =
                    Regex("\"$code\"\\s*:\\s*([0-9.]+)")
                        .find(json)?.groupValues?.get(1)
                rate("NGN")?.let { lines += "💵 USD/NGN  ₦$it" }
                rate("EUR")?.let { lines += "💶 USD/EUR  €$it" }
                rate("GBP")?.let { lines += "💷 USD/GBP  £$it" }
            }
            runOnUiThread {
                AlertDialog.Builder(this)
                    .setTitle("📈 Crypto & forex")
                    .setMessage(
                        if (lines.isEmpty()) {
                            "Couldn't load rates — check connection and retry."
                        } else {
                            lines.joinToString("\n") +
                                "\n\nLive public APIs (CoinGecko, ExchangeRate-API). " +
                                "Not financial advice."
                        },
                    )
                    .setPositiveButton("↻ Refresh") { _, _ -> showCryptoForex() }
                    .setNegativeButton("Close", null)
                    .show()
            }
        }.start()
    }

    private fun showExpenses() {
        val items = ExpenseTracker.decode(Prefs.localTool(this, "expenses"))
        val now = System.currentTimeMillis()
        val summary = "This month: ₦${"%,.0f".format(
            ExpenseTracker.monthTotal(items, now))} · " +
            "All time: ₦${"%,.0f".format(ExpenseTracker.total(items))}\n" +
            ExpenseTracker.byCategory(items).entries
                .joinToString("\n") { "${it.key}: ₦${"%,.0f".format(it.value)}" }
        val labels = (listOf("➕ Add expense") + items.takeLast(20).reversed().map {
            "💸 ${it.label} · ₦${"%,.0f".format(it.amount)} · ${it.category}"
        }).toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("💸 Expense tracker")
            .setMessage(summary)
            .setItems(labels) { _, which ->
                if (which == 0) promptAddExpense(items)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun promptAddExpense(items: List<Expense>) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val label = EditText(this).apply { hint = "What for?" }
        val amount = EditText(this).apply {
            hint = "Amount ₦"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        box.addView(label); box.addView(amount)
        AlertDialog.Builder(this)
            .setTitle("💸 Add expense")
            .setView(box)
            .setPositiveButton("Category →") { _, _ ->
                val amt = amount.text.toString().toDoubleOrNull()
                if (label.text.isBlank() || amt == null) {
                    Toast.makeText(this, "Label + amount needed", Toast.LENGTH_SHORT).show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Category")
                        .setItems(ExpenseTracker.CATEGORIES.toTypedArray()) { _, which ->
                            Prefs.saveLocalTool(this, "expenses",
                                ExpenseTracker.encode(items + Expense(
                                    label.text.toString().trim(), amt,
                                    ExpenseTracker.CATEGORIES[which],
                                    System.currentTimeMillis(),
                                )))
                            showExpenses()
                        }
                        .show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showHabits() {
        val habits = HabitTracker.decode(Prefs.localTool(this, "habits"))
        val today = HabitTracker.todayEpochDay()
        val labels = (listOf("➕ New habit") + habits.map {
            val done = if (it.checkedOn(today)) "✓" else "○"
            "$done ${it.name} · 🔥 ${it.streak(today)} day streak"
        }).toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("🔥 Habit streaks (tap to check in)")
            .setItems(labels) { _, which ->
                if (which == 0) {
                    val input = EditText(this).apply { hint = "Habit name" }
                    AlertDialog.Builder(this)
                        .setTitle("New habit")
                        .setView(input)
                        .setPositiveButton("Save") { _, _ ->
                            if (input.text.isNotBlank()) {
                                Prefs.saveLocalTool(this, "habits",
                                    HabitTracker.encode(
                                        habits + Habit(input.text.toString().trim())))
                                showHabits()
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                } else {
                    val updated = habits.mapIndexed { i, h ->
                        if (i == which - 1) h.toggle(today) else h
                    }
                    Prefs.saveLocalTool(this, "habits", HabitTracker.encode(updated))
                    showHabits()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showAccentThemes() {
        AlertDialog.Builder(this)
            .setTitle("🎨 Accent theme")
            .setItems(AccentThemes.ALL.map { it.name }.toTypedArray()) { _, which ->
                val accent = AccentThemes.ALL[which]
                Prefs.saveAccentName(this, accent.name)
                Ui.ORANGE = accent.start; Ui.AMBER = accent.end
                Toast.makeText(this, "${accent.name} applied", Toast.LENGTH_SHORT).show()
                recreate()
            }
            .show()
    }

    private fun shareForge() {
        // Honest invite: no referral rewards program exists yet.
        shareText(
            "🔥 Forge Browser — download videos, save WhatsApp statuses, " +
                "block ads, browse fast on any phone.\n" +
                "Get it: https://xanforge.github.io/forge-browser.html",
        )
    }

    // ---------- Premium helpers ----------

    private fun showPrivacyShield() {
        val r = PrivacyScore.compute(settings)
        AlertDialog.Builder(this)
            .setTitle("🛡 Privacy shield ${r.score}/100")
            .setMessage(
                "${r.grade}\n\n" +
                    "Ad blocker: ${if (settings.adBlockEnabled) "on" else "off"} · " +
                    "${settings.blockedCount} blocked total\n" +
                    "Safe browsing: ${if (settings.safeBrowsing) "on" else "off"}\n" +
                    "Popups: ${if (settings.popupsBlocked) "blocked" else "allowed"}\n" +
                    "Do Not Track: ${if (settings.doNotTrack) "on" else "off"}" +
                    if (r.tips.isEmpty()) "" else
                        "\n\nTo improve:\n" + r.tips.joinToString("\n") { "• $it" },
            )
            .setPositiveButton("Settings") { _, _ ->
                startActivity(Intent(this, SettingsActivity::class.java))
            }
            .setNegativeButton("Close", null)
            .show()
    }

    /** One-tap clean: cache only — history/cookies need the picker. */
    private fun oneTapClean() {
        Thread {
            var freed = 0L
            fun clearDir(dir: File?) {
                dir?.listFiles()?.forEach { f ->
                    freed += if (f.isDirectory) {
                        f.walkBottomUp().sumOf { it.length() }
                    } else f.length()
                    f.deleteRecursively()
                }
            }
            clearDir(cacheDir)
            clearDir(externalCacheDir)
            runOnUiThread {
                tabs.forEach { it.webView?.clearCache(true) }
                Toast.makeText(
                    this,
                    "🧹 Cleaned ≈${formatBytes(freed)} cache. " +
                        "History/cookies untouched — use Clear data to choose.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }.start()
    }

    private fun promptNovelReader() {
        val input = EditText(this).apply {
            hint = "Paste novel / article text…"
            minLines = 6
        }
        AlertDialog.Builder(this)
            .setTitle("📖 Novel reader")
            .setView(input)
            .setPositiveButton("Read") { _, _ ->
                val body = ReaderText.clean(input.text.toString())
                if (body.length < 50) {
                    Toast.makeText(this, "Paste more text first", Toast.LENGTH_SHORT).show()
                } else {
                    startActivity(
                        Intent(this, ReaderActivity::class.java)
                            .putExtra(ReaderActivity.EXTRA_TITLE, "Novel")
                            .putExtra(ReaderActivity.EXTRA_BODY, body),
                    )
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showConverter() {
        val kinds = Converter.Kind.entries
        AlertDialog.Builder(this)
            .setTitle("🔁 Converter")
            .setItems(kinds.map { it.label }.toTypedArray() +
                arrayOf("Currency (your rate)")) { _, which ->
                if (which < kinds.size) promptConvert(kinds[which])
                else promptCurrency()
            }
            .show()
    }

    private fun promptConvert(kind: Converter.Kind) {
        val units = Converter.units(kind)
        val input = EditText(this).apply {
            hint = "Value in ${units.first()}"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or
                android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
        }
        AlertDialog.Builder(this)
            .setTitle("🔁 ${kind.label} (${units.first()} → …)")
            .setView(input)
            .setPositiveButton("Convert") { _, _ ->
                val value = input.text.toString().toDoubleOrNull()
                if (value == null) {
                    Toast.makeText(this, "Enter a number", Toast.LENGTH_SHORT).show()
                } else {
                    val lines = units.drop(1).mapNotNull { to ->
                        Converter.convert(kind, value, units.first(), to)
                            ?.let { "$value ${units.first()} = ${"%.4g".format(it)} $to" }
                    }
                    AlertDialog.Builder(this)
                        .setTitle("🔁 ${kind.label}")
                        .setMessage(lines.joinToString("\n"))
                        .setPositiveButton("Done", null)
                        .show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun promptCurrency() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val amount = EditText(this).apply {
            hint = "Amount (e.g. USD)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        val rate = EditText(this).apply {
            hint = "Your rate (e.g. ₦ per $1) — no fake live rates"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        box.addView(amount); box.addView(rate)
        AlertDialog.Builder(this)
            .setTitle("💱 Currency converter")
            .setView(box)
            .setPositiveButton("Convert") { _, _ ->
                val a = amount.text.toString().toDoubleOrNull()
                val r = rate.text.toString().toDoubleOrNull()
                if (a == null || r == null) {
                    Toast.makeText(this, "Enter amount + rate", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(
                        this, "≈ ${"%,.2f".format(Converter.currency(a, r))}",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showClipboard() {
        val cm = getSystemService(android.content.ClipboardManager::class.java)
        val current = cm?.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        val clips = Prefs.clips(this)
        val items = (listOf("➕ Save current clipboard") +
            clips.map { "📋 " + it.take(60) }).toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("📋 Clipboard (manual saves only)")
            .setItems(items) { _, which ->
                if (which == 0) {
                    if (current.isBlank()) {
                        Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                    } else {
                        Prefs.saveClips(this,
                            (listOf(current.replace("\n", " ")) + clips).distinct())
                        Toast.makeText(this, "Saved clip", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    cm?.setPrimaryClip(
                        android.content.ClipData.newPlainText("Forge", clips[which - 1]))
                    Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showSiteStats() {
        val visits = Prefs.siteVisits(this).entries
            .sortedByDescending { it.value }.take(15)
        val body = if (visits.isEmpty()) {
            "Browse a few sites first — Forge counts visits per site."
        } else {
            visits.joinToString("\n") { (host, count) ->
                "$host · $count visits · ≈${formatBytes(SiteStats.estimatedBytes(count))}"
            } + "\n\nEstimate only (≈1.8 MB/page). Android does not expose " +
                "exact per-site data/battery to browsers, so Forge does not fake it."
        }
        AlertDialog.Builder(this)
            .setTitle("📊 Site usage (estimate)")
            .setMessage(body)
            .setPositiveButton("Done", null)
            .show()
    }

    /** On-device extractive summary of the current page. */
    private fun summarizePage() {
        val webView = activeTab.webView
        if (webView == null || activeTab.isHome) {
            Toast.makeText(this, "Open an article first", Toast.LENGTH_SHORT).show()
            return
        }
        webView.evaluateJavascript(ReaderText.EXTRACT_JS) { result ->
            val raw = runCatching {
                JSONTokener(result).nextValue() as? String
            }.getOrNull().orEmpty()
            val body = ReaderText.clean(raw.split("\n@@FORGE@@\n", limit = 2)
                .getOrElse(1) { "" })
            val points = Summarizer.summarize(body)
            AlertDialog.Builder(this)
                .setTitle("✨ Smart summary (on-device)")
                .setMessage(
                    if (points.isEmpty()) "No readable article found on this page."
                    else points.joinToString("\n\n") { "• $it" } +
                        "\n\nExtractive summary computed on your phone — no cloud AI.",
                )
                .setPositiveButton("Copy") { _, _ ->
                    copyText(points.joinToString("\n"))
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    /** Split tabs: active + next tab side by side (toggle). */
    private fun toggleSplitTabs() {
        if (splitMode) {
            splitMode = false
            switchToTab(activeTabIndex)
            Toast.makeText(this, "Split off", Toast.LENGTH_SHORT).show()
            return
        }
        if (tabs.size < 2) {
            Toast.makeText(this, "Open a second tab first", Toast.LENGTH_LONG).show()
            return
        }
        val otherIndex = (activeTabIndex + 1) % tabs.size
        val other = tabs[otherIndex]
        val otherWeb = other.webView ?: createWebView(other).also { other.webView = it; if (it.url == null && !other.isHome) it.loadUrl(other.url) }
        hideHome(); hideLoading()
        webContainer.removeAllViews()
        val split = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        val activeWeb = activeTab.webView ?: createWebView(activeTab).also { activeTab.webView = it }
        (activeWeb.parent as? ViewGroup)?.removeView(activeWeb)
        (otherWeb.parent as? ViewGroup)?.removeView(otherWeb)
        split.addView(activeWeb, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        split.addView(View(this).apply {
            setBackgroundColor(Ui.ORANGE)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 2),
                ViewGroup.LayoutParams.MATCH_PARENT)
        })
        split.addView(otherWeb, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        webContainer.addView(split)
        splitMode = true
        attachFab()
        Toast.makeText(this, "⧉ Split tabs — tap again in menu to exit",
            Toast.LENGTH_LONG).show()
    }

    // ---------- Menu (Chrome + Phoenix + Titanium controls) ----------

    private fun showMenu() {
        val tab = activeTab
        val url = tab.webView?.url ?: tab.url
        val bookmarked = BookmarkRules.isBookmarked(Stores.bookmarks(this), url)
        val host = AdBlock.hostOf(url)
        val allowlisted = AdBlock.isAllowlisted(host, settings.adBlockAllowlist)
        val items = arrayOf(
            if (bookmarked) "🔖 Remove bookmark" else "🔖 Bookmark this page",
            "📑 Save for later",
            "📚 Reading list",
            "💾 Save page offline",
            "🗂 Saved pages (offline)",
            "🕘 History & bookmarks",
            "↩ Recently closed tabs",
            "💬 WhatsApp Status Saver",
            "📁 File manager",
            "⬇ Downloads",
            "🕶 New incognito tab",
            "⧉ Duplicate tab",
            "🔍 Find in page",
            "📖 Reader mode",
            "✨ Smart summary (on-device)",
            "⧉ Split tabs",
            "🛡 Privacy shield",
            "🌐 Translate page",
            "↗ Share page",
            "🔳 Share via QR code",
            "📸 Screenshot page",
            "✏️ Screenshot + annotate",
            "🎤 Voice search",
            "🖨 Print / Save as PDF",
            "📺 Picture-in-picture video",
            "📋 Copy link",
            "📌 Add shortcut to home screen",
            "🔒 Site info & settings",
            if (settings.desktopMode) "📱 Mobile site" else "🖥 Desktop site",
            if (settings.dataSaver) "⚡ Data saver: ON" else "⚡ Data saver: OFF",
            "🛡 Ad-block: ${if (settings.adBlockEnabled) "ON" else "OFF"} · ${tab.blockedOnPage} blocked here · ${settings.blockedCount} total",
            if (allowlisted) "✅ Ads allowed on $host (tap to block)" else "🚫 Block ads on $host (tap to allow)",
            "🏠 Set as default browser",
            "🧹 Clear browsing data",
            "⭐ Forge Pro",
            "⚙ Settings",
        )
        AlertDialog.Builder(this)
            .setTitle("Forge Browser")
            .setItems(items) { _, which ->
                when (items[which]) {
                    "🔖 Remove bookmark", "🔖 Bookmark this page" -> toggleBookmark(url)
                    "📑 Save for later" -> saveForLater(url)
                    "📚 Reading list" -> showReadingList()
                    "💾 Save page offline" -> savePageOffline()
                    "🗂 Saved pages (offline)" -> showSavedPages()
                    "🕘 History & bookmarks" -> startActivity(
                        Intent(this, HistoryActivity::class.java)
                            .putExtra(HistoryActivity.EXTRA_OPEN_URL, true),
                    )
                    "↩ Recently closed tabs" -> showRecentlyClosed()
                    "💬 WhatsApp Status Saver" ->
                        startActivity(Intent(this, StatusSaverActivity::class.java))
                    "📁 File manager" -> startActivity(Intent(this, FilesActivity::class.java))
                    "⬇ Downloads" -> startActivity(Intent(this, DownloadsActivity::class.java))
                    "🕶 New incognito tab" -> openTab(BrowserTab.HOME_URL, incognito = true)
                    "⧉ Duplicate tab" -> openTab(url, incognito = tab.incognito)
                    "🔍 Find in page" -> {
                        findBar.visibility = View.VISIBLE
                        findInput.requestFocus()
                    }
                    "📖 Reader mode" -> openReader()
                    "✨ Smart summary (on-device)" -> summarizePage()
                    "⧉ Split tabs" -> toggleSplitTabs()
                    "🛡 Privacy shield" -> showPrivacyShield()
                    "🌐 Translate page" -> translatePage(url)
                    "↗ Share page" -> shareText(url)
                    "🔳 Share via QR code" -> shareViaQr(url)
                    "📸 Screenshot page" -> screenshotPage()
                    "✏️ Screenshot + annotate" -> screenshotPage(annotate = true)
                    "🎤 Voice search" -> startVoiceSearch()
                    "🖨 Print / Save as PDF" -> printPage()
                    "📺 Picture-in-picture video" -> enterPip()
                    "📋 Copy link" -> copyText(url)
                    "📌 Add shortcut to home screen" -> pinShortcut(url, tab.title)
                    "🔒 Site info & settings" -> showSiteInfo()
                    "📱 Mobile site", "🖥 Desktop site" ->
                        updateSettings(settings.copy(desktopMode = !settings.desktopMode), reload = true)
                    "⚡ Data saver: ON", "⚡ Data saver: OFF" ->
                        updateSettings(settings.copy(dataSaver = !settings.dataSaver), reload = true)
                    "🏠 Set as default browser" -> requestDefaultBrowser()
                    "🧹 Clear browsing data" -> showClearData()
                    "⭐ Forge Pro" -> showProUpsell()
                    "⚙ Settings" -> startActivity(Intent(this, SettingsActivity::class.java))
                    else -> {
                        // Dynamic-label rows (ad-block counters / allowlist).
                        if (items[which].startsWith("🛡")) {
                            updateSettings(
                                settings.copy(adBlockEnabled = !settings.adBlockEnabled),
                                reload = true,
                            )
                        } else {
                            updateSettings(settings.withAllowlistToggled(host), reload = true)
                        }
                    }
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
            .setIcon(
                activeTab.favicon?.let { Icon.createWithBitmap(it) }
                    ?: Icon.createWithResource(this, R.mipmap.ic_launcher),
            )
            .setIntent(intent)
            .build()
        sm.requestPinShortcut(info, null)
    }

    private fun showClearData() {
        ClearDataDialog.show(this, theme) {
            tabs.forEach { it.webView?.clearCache(true) }
        }
    }

    // ---------- v0.3 Chrome-parity features ----------

    private fun updateLockIcon() {
        if (!::lockButton.isInitialized || tabs.isEmpty()) return
        val url = activeTab.webView?.url ?: activeTab.url
        lockButton.text = UrlSafety.lockIcon(url)
    }

    private fun hideSuggestions() {
        if (::suggestionsList.isInitialized) suggestionsList.visibility = View.GONE
    }

    private fun updateSuggestions(query: String) {
        if (!settings.omniboxSuggestions || query.isBlank()) {
            hideSuggestions()
            return
        }
        val local = Omnibox.suggestions(
            query, Stores.history(this), Stores.bookmarks(this),
            Stores.dials(this), settings,
        )
        currentSuggestions = local
        renderSuggestions()
        if (settings.searchSuggestions && !query.contains('.')) {
            val suggestUrl = Omnibox.suggestUrl(settings.searchEngine, query) ?: return
            Thread {
                val remote = runCatching {
                    val conn = (URL(suggestUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4000; readTimeout = 4000
                        setRequestProperty("User-Agent", "ForgeBrowser/0.3 (Android)")
                    }
                    if (conn.responseCode in 200..299) {
                        Omnibox.parseRemoteSuggestions(
                            conn.inputStream.bufferedReader().use { it.readText() },
                        )
                    } else emptyList()
                }.getOrDefault(emptyList())
                if (remote.isNotEmpty()) {
                    runOnUiThread {
                        if (addressBar.text.toString() == query && addressBar.hasFocus()) {
                            val remoteSuggestions = remote.map {
                                Suggestion(
                                    "🔍 $it",
                                    settings.searchUrlFor(it),
                                    com.xanforge.forgebrowser.core.SuggestionKind.SEARCH,
                                )
                            }
                            currentSuggestions =
                                (local.dropLast(1) + remoteSuggestions).distinctBy { it.url }.take(9)
                            renderSuggestions()
                        }
                    }
                }
            }.start()
        }
    }

    private fun renderSuggestions() {
        suggestionsAdapter.clear()
        suggestionsAdapter.addAll(currentSuggestions.map { s ->
            val icon = when (s.kind) {
                com.xanforge.forgebrowser.core.SuggestionKind.BOOKMARK -> "🔖"
                com.xanforge.forgebrowser.core.SuggestionKind.DIAL -> "⭐"
                com.xanforge.forgebrowser.core.SuggestionKind.HISTORY -> "🕘"
                com.xanforge.forgebrowser.core.SuggestionKind.SEARCH -> "🔍"
            }
            "$icon ${s.text}\n${s.url}"
        })
        suggestionsAdapter.notifyDataSetChanged()
        suggestionsList.visibility =
            if (currentSuggestions.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showSafetyWarning(url: String, reasons: List<String>) {
        AlertDialog.Builder(this)
            .setTitle("⛔ Deceptive site warning")
            .setMessage(
                "Forge's on-device checks flagged this address:\n\n" +
                    reasons.joinToString("\n") { "• $it" } +
                    "\n\n$url\n\nThis is a local heuristic check, not Google " +
                    "Safe Browsing. Go back unless you are sure.",
            )
            .setPositiveButton("Go back") { _, _ -> }
            .setNegativeButton("Visit anyway") { _, _ ->
                activeTab.safetyApprovedHost = AdBlock.hostOf(url)
                loadUrlInActiveTab(url, safetyChecked = true)
            }
            .show()
    }

    private fun showSiteInfo() {
        val tab = activeTab
        val url = tab.webView?.url ?: tab.url
        if (url == BrowserTab.HOME_URL) {
            Toast.makeText(this, "Forge home page — no site loaded", Toast.LENGTH_SHORT).show()
            return
        }
        val host = AdBlock.hostOf(url)
        val verdict = UrlSafety.assess(url)
        val connection = when {
            verdict.risk == UrlRisk.DANGEROUS -> "⛔ Flagged deceptive"
            url.startsWith("https://") -> "🔒 Connection is encrypted (HTTPS)"
            url.startsWith("http://") -> "⚠ Not encrypted (HTTP)"
            else -> "Local / internal page"
        }
        val reasons = if (verdict.reasons.isEmpty()) "" else
            "\n\nChecks:\n" + verdict.reasons.joinToString("\n") { "• $it" }
        AlertDialog.Builder(this)
            .setTitle(host)
            .setMessage("$connection\n\n$url$reasons")
            .setPositiveButton("Site settings") { _, _ -> showSiteSettings(host) }
            .setNeutralButton("Copy link") { _, _ -> copyText(url) }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showSiteSettings(host: String) {
        var site = SiteSettingsRules.forHost(Stores.siteSettings(this), host)
        fun label(name: String, value: Boolean?, global: Boolean): String {
            val state = when (value) {
                true -> "Allow"
                false -> "Block"
                null -> "Default (${if (global) "allow" else "block"})"
            }
            return "$name: $state"
        }
        fun render() {
            val items = arrayOf(
                label("JavaScript", site.javaScript, settings.javaScriptEnabled),
                label("Cookies", site.cookies, settings.cookiesEnabled),
                label("Images", site.images, !settings.blockImages && !settings.dataSaver),
                label("Pop-ups", site.popups, !settings.popupsBlocked),
                label("Desktop site", site.desktop, settings.desktopMode),
                "Reset site settings",
            )
            AlertDialog.Builder(this)
                .setTitle("Site settings — $host")
                .setItems(items) { _, which ->
                    fun cycle(v: Boolean?): Boolean? = when (v) {
                        null -> true; true -> false; false -> null
                    }
                    site = when (which) {
                        0 -> site.copy(javaScript = cycle(site.javaScript))
                        1 -> site.copy(cookies = cycle(site.cookies))
                        2 -> site.copy(images = cycle(site.images))
                        3 -> site.copy(popups = cycle(site.popups))
                        4 -> site.copy(desktop = cycle(site.desktop))
                        else -> SiteSettings(host)
                    }
                    Stores.saveSiteSettings(
                        this,
                        SiteSettingsRules.upsert(Stores.siteSettings(this), site),
                    )
                    activeTab.webView?.let { applyWebSettings(it) }
                    if (which < 5) render() else activeTab.webView?.reload()
                }
                .setPositiveButton("Done") { _, _ -> activeTab.webView?.reload() }
                .show()
        }
        render()
    }

    private fun saveForLater(url: String) {
        if (url == BrowserTab.HOME_URL) return
        val before = Stores.readingList(this)
        val after = ReadingListRules.add(before, url, activeTab.title, System.currentTimeMillis())
        Stores.saveReadingList(this, after)
        Toast.makeText(
            this,
            if (after.size > before.size) "Saved to reading list" else "Already in reading list",
            Toast.LENGTH_SHORT,
        ).show()
    }

    private fun showReadingList() {
        val items = Stores.readingList(this)
        if (items.isEmpty()) {
            Toast.makeText(this, "Reading list is empty — use Save for later", Toast.LENGTH_LONG).show()
            return
        }
        val labels = items.map {
            "${if (it.read) "✓" else "📑"} ${it.title}\n${it.url}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("📚 Reading list (${items.size})")
            .setItems(labels) { _, which ->
                val item = items[which]
                AlertDialog.Builder(this)
                    .setTitle(item.title)
                    .setItems(arrayOf("Open", "Mark as read", "Remove")) { _, action ->
                        when (action) {
                            0 -> {
                                Stores.saveReadingList(
                                    this, ReadingListRules.markRead(items, item.url),
                                )
                                loadUrlInActiveTab(item.url)
                            }
                            1 -> Stores.saveReadingList(
                                this, ReadingListRules.markRead(items, item.url),
                            )
                            2 -> Stores.saveReadingList(
                                this, ReadingListRules.remove(items, item.url),
                            )
                        }
                    }
                    .show()
            }
            .show()
    }

    private fun offlineDir(): File =
        File(DownloadEngine.downloadDirFor(this), "offline").apply { mkdirs() }

    private fun savePageOffline() {
        val webView = activeTab.webView
        if (webView == null || activeTab.isHome) {
            Toast.makeText(this, "Open a page first", Toast.LENGTH_SHORT).show()
            return
        }
        val name = FileNames.sanitize(
            activeTab.title.ifBlank { AdBlock.hostOf(webView.url ?: "page") },
        ).take(60) + ".mht"
        val file = File(offlineDir(), name)
        webView.saveWebArchive(file.absolutePath, false) { saved ->
            Toast.makeText(
                this,
                if (saved != null) "Saved offline: $name" else "Offline save failed",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun showSavedPages() {
        val files = offlineDir().listFiles { f -> f.extension == "mht" }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        if (files.isEmpty()) {
            Toast.makeText(this, "No saved pages yet — use Save page offline", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("🗂 Saved pages")
            .setItems(files.map { it.name }.toTypedArray()) { _, which ->
                val file = files[which]
                AlertDialog.Builder(this)
                    .setTitle(file.name)
                    .setItems(arrayOf("Open offline", "Delete")) { _, action ->
                        if (action == 0) {
                            loadUrlInActiveTab(Uri.fromFile(file).toString(), safetyChecked = true)
                        } else {
                            file.delete()
                        }
                    }
                    .show()
            }
            .show()
    }

    private fun printPage() {
        val webView = activeTab.webView
        if (webView == null || activeTab.isHome) {
            Toast.makeText(this, "Open a page first", Toast.LENGTH_SHORT).show()
            return
        }
        val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
        val jobName = activeTab.title.ifBlank { "Forge Browser page" }
        pm.print(jobName, webView.createPrintDocumentAdapter(jobName), null)
    }

    private fun shareViaQr(url: String) {
        if (url == BrowserTab.HOME_URL) return
        val matrix = QrCode.encode(url)
        if (matrix == null) {
            Toast.makeText(this, "Link too long for a QR code — use Share instead", Toast.LENGTH_LONG).show()
            return
        }
        val scale = 12
        val quiet = 4
        val px = (matrix.size + quiet * 2) * scale
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = android.graphics.Paint().apply { color = Color.BLACK }
        for (y in matrix.indices) for (x in matrix.indices) {
            if (matrix[y][x]) {
                canvas.drawRect(
                    ((x + quiet) * scale).toFloat(), ((y + quiet) * scale).toFloat(),
                    ((x + quiet + 1) * scale).toFloat(), ((y + quiet + 1) * scale).toFloat(),
                    paint,
                )
            }
        }
        val image = ImageView(this).apply {
            setImageBitmap(bitmap)
            adjustViewBounds = true
            setPadding(24, 24, 24, 24)
        }
        AlertDialog.Builder(this)
            .setTitle("🔳 Scan to open")
            .setMessage(url)
            .setView(image)
            .setPositiveButton("Share QR image") { _, _ ->
                val file = File(DownloadEngine.downloadDirFor(this), "forge-qr.png")
                FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                startActivity(
                    Intent.createChooser(FileShareProvider.shareIntent(file.name), "Share QR"),
                )
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun screenshotPage(annotate: Boolean = false) {
        val webView = activeTab.webView
        if (webView == null || activeTab.isHome || webView.width == 0) {
            Toast.makeText(this, "Open a page first", Toast.LENGTH_SHORT).show()
            return
        }
        val bitmap = Bitmap.createBitmap(webView.width, webView.height, Bitmap.Config.ARGB_8888)
        webView.draw(Canvas(bitmap))
        val name = "forge-screenshot-${System.currentTimeMillis()}.png"
        val file = File(DownloadEngine.downloadDirFor(this), name)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (annotate) {
            startActivity(
                Intent(this, AnnotateActivity::class.java)
                    .putExtra(AnnotateActivity.EXTRA_FILE, name),
            )
            return
        }
        AlertDialog.Builder(this)
            .setTitle("📸 Screenshot saved")
            .setMessage(name)
            .setPositiveButton("Share") { _, _ ->
                startActivity(
                    Intent.createChooser(FileShareProvider.shareIntent(name), "Share screenshot"),
                )
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_VOICE)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No voice recognition app on this phone", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_FILE_CHOOSER) {
            val uris = when {
                resultCode != RESULT_OK -> null
                data?.clipData != null -> Array(data.clipData!!.itemCount) {
                    data.clipData!!.getItemAt(it).uri
                }
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            }
            fileChooserCallback?.onReceiveValue(uris)
            fileChooserCallback = null
        }
        if (requestCode == REQUEST_VOICE && resultCode == RESULT_OK) {
            val spoken = data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) loadAddress(spoken)
        }
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < 26) {
            Toast.makeText(this, "Picture-in-picture needs Android 8+", Toast.LENGTH_SHORT).show()
            return
        }
        if (activeTab.isHome) {
            Toast.makeText(this, "Play a video on a page first", Toast.LENGTH_SHORT).show()
            return
        }
        // WebView HTML5 video keeps playing in the PiP window; fullscreen
        // video elements are handled by the site player itself.
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        runCatching { enterPictureInPictureMode(params) }
            .onFailure {
                Toast.makeText(this, "PiP not available on this device", Toast.LENGTH_LONG).show()
            }
    }

    private fun requestDefaultBrowser() {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                if (rm.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                    Toast.makeText(this, "Forge is already your default browser 🎉", Toast.LENGTH_LONG).show()
                } else {
                    @Suppress("DEPRECATION")
                    startActivityForResult(
                        rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER),
                        REQUEST_DEFAULT_BROWSER,
                    )
                }
                return
            }
        }
        // Older Android: open default-apps settings.
        runCatching {
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        }.onFailure {
            Toast.makeText(this, "Open Settings → Apps → Default apps → Browser", Toast.LENGTH_LONG).show()
        }
    }

    // ---------- Media detection (kept from v0.2 held build) ----------

    private fun onMediaDetected(tab: BrowserTab, candidates: List<MediaCandidate>) {
        if (candidates.isEmpty()) return
        synchronized(tab) { onMediaDetectedLocked(tab, candidates) }
    }

    private fun onMediaDetectedLocked(tab: BrowserTab, candidates: List<MediaCandidate>) {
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
        if (tabs.isEmpty() || !::downloadFab.isInitialized) return
        val count = if (activeTab.isHome) 0 else activeTab.detectedMedia.count { it.isPlayableMedia }
        if (count == 0) {
            downloadFab.visibility = View.GONE
        } else {
            val wasHidden = downloadFab.visibility != View.VISIBLE
            downloadFab.visibility = View.VISIBLE
            downloadFab.text = if (count > 1) "⬇ $count" else "⬇"
            downloadFab.textSize = if (count > 9) 14f else 18f
            if (wasHidden) {
                downloadFab.scaleX = 0.6f; downloadFab.scaleY = 0.6f
                downloadFab.alpha = 0f
                downloadFab.animate().scaleX(1f).scaleY(1f).alpha(1f)
                    .setDuration(UiDesign.ANIM_FADE_MS).start()
            }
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
    private fun startDownload(
        url: String,
        suggestedName: String?,
        tab: BrowserTab,
        when_: DownloadWhen = DownloadWhen.NOW,
    ) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            // blob:/data:/intent: must never be handed to another
            // browser; blob files arrive via DownloadBridge instead.
            Toast.makeText(
                this, "That download stays in Forge but could not be read",
                Toast.LENGTH_LONG,
            ).show()
            return
        }
        if (!downloadsUnlocked()) {
            pendingDownload = { startDownload(url, suggestedName, tab, when_) }
            showUnlockSheet()
            return
        }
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
        if (when_ == DownloadWhen.WIFI_ONLY) {
            DownloadEngine.queue.wifiOnly = true
        }
        val task = DownloadEngine.enqueue(url, suggestedName, headersFor(tab, url))
        val network = DownloadEngine.currentNetwork()
        val message = when {
            when_ == DownloadWhen.WIFI_ONLY &&
                !downloadMayStart(when_, network, settings.wifiOnlyDownloads) ->
                "Scheduled: ${task.fileName} will download on Wi-Fi"
            settings.wifiOnlyDownloads && network ==
                com.xanforge.forgebrowser.core.NetworkType.MOBILE ->
                "Queued (Wi-Fi only): ${task.fileName}"
            else -> "Downloading ${task.fileName}"
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    // ---------- WebView ----------

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyWebSettings(webView: WebView, targetUrl: String? = null) {
        val host = AdBlock.hostOf(targetUrl ?: webView.url ?: "")
        val site = if (host.isBlank()) SiteSettings("") else
            SiteSettingsRules.forHost(Stores.siteSettings(this), host)
        val js = site.javaScript ?: settings.javaScriptEnabled
        val images = site.images ?: !(settings.blockImages || settings.dataSaver)
        val desktop = site.desktop ?: settings.desktopMode
        val cookies = site.cookies ?: settings.cookiesEnabled
        webView.settings.apply {
            javaScriptEnabled = js
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = settings.zoomControls
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            loadsImagesAutomatically = images
            blockNetworkImage = !images
            textZoom = settings.textZoomPercent
            allowFileAccess = true // saved offline pages (.mht)
            allowContentAccess = true
            userAgentString = if (desktop &&
                !HeavySite.forceMobileUserAgent(targetUrl ?: webView.url ?: "")
            ) {
                AppSettingsModel.DESKTOP_UA
            } else {
                WebSettings.getDefaultUserAgent(this@MainActivity)
            }
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically =
                !(site.popups?.not() ?: settings.popupsBlocked)
            if (Build.VERSION.SDK_INT >= 29) {
                @Suppress("DEPRECATION")
                setForceDark(
                    if (settings.forceDarkWeb) WebSettings.FORCE_DARK_ON
                    else WebSettings.FORCE_DARK_OFF,
                )
            }
            if (Build.VERSION.SDK_INT >= 33) {
                setAlgorithmicDarkeningAllowed(settings.forceDarkWeb)
            }
        }
        // Android Autofill framework (password managers fill via the
        // system; Forge itself stores no credentials — see PRIVACY.md).
        if (Build.VERSION.SDK_INT >= 26) {
            webView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
        }
        CookieManager.getInstance().setAcceptCookie(cookies)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, cookies)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(tab: BrowserTab): WebView {
        val webView = WebView(this)
        // Keep the visible renderer important; let Android reclaim
        // background renderers instead of killing the whole app.
        runCatching {
            webView.setRendererPriorityPolicy(
                WebView.RENDERER_PRIORITY_IMPORTANT, true,
            )
        }
        applyWebSettings(webView)
        if (tab.incognito) {
            webView.settings.cacheMode = WebSettings.LOAD_NO_CACHE
            webView.settings.saveFormData = false
        }
        webView.addJavascriptInterface(MediaBridge(tab), "ForgeMedia")
        webView.addJavascriptInterface(DownloadBridge(tab), "ForgeDownload")
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (tab.id == activeTab.id) {
                    progressBar.progress = newProgress
                    progressBar.visibility =
                        if (newProgress in 1..99) View.VISIBLE else View.INVISIBLE
                    if (newProgress >= 100 && tab.id == activeTab.id) hideLoading()
                }
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) tab.title = title
            }

            override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
                if (icon != null) tab.favicon = icon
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
                if (transport == null || resultMsg == null) {
                    // No transport: returning true would strand the user on a
                    // blank tab and the clicked link would appear dead.
                    tabs.remove(newTab)
                    return false
                }
                transport.webView = newWebView
                resultMsg.sendToTarget()
                switchToTab(tabs.lastIndex)
                return true
            }

            // JS dialogs: without these, alert/confirm/prompt pages hang.
            override fun onJsAlert(
                view: WebView, url: String, message: String, result: JsResult,
            ): Boolean {
                AlertDialog.Builder(this@MainActivity)
                    .setMessage(message)
                    .setPositiveButton("OK") { _, _ -> result.confirm() }
                    .setOnCancelListener { result.cancel() }
                    .show()
                return true
            }

            override fun onJsConfirm(
                view: WebView, url: String, message: String, result: JsResult,
            ): Boolean {
                AlertDialog.Builder(this@MainActivity)
                    .setMessage(message)
                    .setPositiveButton("OK") { _, _ -> result.confirm() }
                    .setNegativeButton("Cancel") { _, _ -> result.cancel() }
                    .setOnCancelListener { result.cancel() }
                    .show()
                return true
            }

            override fun onJsPrompt(
                view: WebView, url: String, message: String,
                defaultValue: String?, result: JsPromptResult,
            ): Boolean {
                val input = EditText(this@MainActivity).apply {
                    setText(defaultValue.orEmpty())
                }
                AlertDialog.Builder(this@MainActivity)
                    .setMessage(message)
                    .setView(input)
                    .setPositiveButton("OK") { _, _ ->
                        result.confirm(input.text.toString())
                    }
                    .setNegativeButton("Cancel") { _, _ -> result.cancel() }
                    .setOnCancelListener { result.cancel() }
                    .show()
                return true
            }

            // File inputs: without this, upload buttons do nothing.
            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean {
                fileChooserCallback?.onReceiveValue(null)
                fileChooserCallback = filePathCallback
                val intent = runCatching { fileChooserParams.createIntent() }
                    .getOrElse {
                        Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                    }
                return try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQUEST_FILE_CHOOSER)
                    true
                } catch (e: Exception) {
                    fileChooserCallback = null
                    filePathCallback.onReceiveValue(null)
                    Toast.makeText(
                        this@MainActivity, "No file picker app found",
                        Toast.LENGTH_LONG,
                    ).show()
                    false
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback,
            ) {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Location request")
                    .setMessage("$origin wants your location. Allow?")
                    .setPositiveButton("Allow") { _, _ ->
                        callback.invoke(origin, true, false)
                    }
                    .setNegativeButton("Block") { _, _ ->
                        callback.invoke(origin, false, false)
                    }
                    .setOnCancelListener { callback.invoke(origin, false, false) }
                    .show()
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val resources = request.resources.joinToString(", ") {
                    it.substringAfterLast('.').lowercase()
                }
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Site permission")
                    .setMessage("${request.origin} wants: $resources. Allow?")
                    .setPositiveButton("Allow") { _, _ -> request.grant(request.resources) }
                    .setNegativeButton("Block") { _, _ -> request.deny() }
                    .setOnCancelListener { request.deny() }
                    .show()
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                return try {
                    overrideUrlLoading(view, request)
                } catch (t: Throwable) {
                    CrashLog.record(
                        this@MainActivity,
                        "shouldOverrideUrlLoading(${request.url})", t,
                    )
                    true
                }
            }

            private fun overrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val url = request.url.toString()
                // Download links stay in Forge: intercept file links
                // before the WebView (or an intent) can hand them to
                // Chrome/another browser.
                if (request.isForMainFrame && UrlRouter.isDownloadUrl(url)) {
                    startDownload(url, FileNames.fromUrl(url), tab)
                    return true
                }
                val decision = UrlRouter.decide(url)
                return when (decision.action) {
                    RouteAction.LOAD_IN_WEBVIEW -> {
                        // intent:// to a browser/web target: load or
                        // download the real URL here, never externally.
                        val fallback = decision.fallbackUrl
                        if (fallback != null && fallback != url) {
                            openInForge(fallback)
                            return true
                        }
                        if (request.isForMainFrame && settings.safeBrowsing &&
                            url.startsWith("http")
                        ) {
                            val verdict = UrlSafety.assess(url)
                            if (verdict.risk == UrlRisk.DANGEROUS &&
                                tab.safetyApprovedHost != AdBlock.hostOf(url)
                            ) {
                                showSafetyWarning(url, verdict.reasons)
                                return true
                            }
                        }
                        false // WebView loads it — normal link behaviour
                    }
                    RouteAction.RETRY -> {
                        view.loadUrl(tab.url)
                        true
                    }
                    RouteAction.IGNORE_SILENT -> true
                    RouteAction.IGNORE_WITH_NOTICE -> {
                        Toast.makeText(
                            this@MainActivity, decision.notice, Toast.LENGTH_LONG,
                        ).show()
                        true
                    }
                    RouteAction.EXTERNAL_APP,
                    RouteAction.INTENT_WITH_FALLBACK -> {
                        // Only hand off main-frame user navigations; subframe
                        // app-scheme loads are ad/redirect noise — ignore them
                        // instead of yanking the user into another app.
                        if (request.isForMainFrame) handleExternalUrl(url)
                        true
                    }
                }
            }

            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                return try {
                    interceptRequest(view, request)
                } catch (t: Throwable) {
                    null // never let blocking/sniffing break page loads
                }
            }

            private fun interceptRequest(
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
                    // Count in memory only: this runs on a background thread
                    // per subresource — SharedPreferences writes here caused
                    // jank/stalls on heavy pages (X/Facebook). Persisted in
                    // onPause via Prefs.save(settings).
                    tab.blockedOnPage++
                    // Atomic counter only — no settings copy / lock per
                    // subresource (X fires hundreds; that contended the UI).
                    blockedSession.incrementAndGet()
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
              try {
                tab.url = url
                tab.detectedMedia = emptyList()
                tab.blockedOnPage = 0
                if (tab.id == activeTab.id) runOnUiThread {
                    suppressSuggestions = true
                    addressBar.setText(url)
                    suppressSuggestions = false
                    showLoading(tab, url)
                    updateFab()
                    updateLockIcon()
                    updateNavButtons()
                }
              } catch (t: Throwable) {
                CrashLog.record(this@MainActivity, "onPageStarted($url)", t)
              }
            }

            override fun onPageFinished(view: WebView, url: String) {
              try {
                tab.url = url
                applyWebSettings(view) // per-site overrides for this host
                if (tab.id == activeTab.id) {
                    suppressSuggestions = true
                    addressBar.setText(url)
                    suppressSuggestions = false
                    hideLoading()
                    updateLockIcon()
                    updateNavButtons()
                }
                if (!tab.incognito && url.startsWith("http")) {
                    val title = tab.title.ifBlank { url }
                    Thread {
                        runCatching {
                            val entries = HistoryRules.add(
                                Stores.history(this@MainActivity),
                                HistoryEntry(url, title, System.currentTimeMillis()),
                            )
                            Stores.saveHistory(this@MainActivity, entries)
                            Prefs.bumpSiteVisit(
                                this@MainActivity, AdBlock.hostOf(url))
                        }
                    }.start()
                }
                saveSession()
                val delay = HeavySite.injectionDelayMs(url)
                if (delay > 0L) {
                    // Heavy SPA (X/Facebook/TikTok): let the page settle
                    // before Forge injects anything into it.
                    view.postDelayed({
                        if (view.url == url && tab.webView === view) {
                            runCatching { injectPageHelpers(view) }
                            runCatching { injectMediaScanner(view) }
                        }
                    }, delay)
                } else {
                    runCatching { injectPageHelpers(view) }
                    runCatching { injectMediaScanner(view) }
                }
              } catch (t: Throwable) {
                CrashLog.record(this@MainActivity, "onPageFinished($url)", t)
              }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (!request.isForMainFrame) return
                if (tab.id == activeTab.id) runOnUiThread { hideLoading() }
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

            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail,
            ): Boolean {
                // Heavy pages (X) can kill the renderer on low-RAM phones.
                // Without this override Android kills the whole app
                // ("force stopped"). Recover the tab instead.
                CrashLog.record(
                    this@MainActivity,
                    "onRenderProcessGone(${view.url}) didCrash=${detail.didCrash()}",
                    RuntimeException("WebView renderer gone"),
                )
                runOnUiThread {
                    val wasActive = tab.id == activeTab.id
                    (view.parent as? ViewGroup)?.removeView(view)
                    runCatching { view.destroy() }
                    tab.webView = null
                    tab.detectedMedia = emptyList()
                    Toast.makeText(
                        this@MainActivity,
                        "That page crashed and was recovered — tap to reload",
                        Toast.LENGTH_LONG,
                    ).show()
                    if (wasActive) showHome()
                }
                return true
            }

            override fun onReceivedHttpAuthRequest(
                view: WebView,
                handler: HttpAuthHandler,
                host: String,
                realm: String,
            ) {
                val user = EditText(this@MainActivity).apply { hint = "Username" }
                val pass = EditText(this@MainActivity).apply {
                    hint = "Password"
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                }
                val box = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(user); addView(pass)
                }
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Sign in to $host")
                    .setView(box)
                    .setPositiveButton("Sign in") { _, _ ->
                        handler.proceed(user.text.toString(), pass.text.toString())
                    }
                    .setNegativeButton("Cancel") { _, _ -> handler.cancel() }
                    .setOnCancelListener { handler.cancel() }
                    .show()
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
        // Intercept explicit download clicks (a[download], blob:/data:)
        // so they download inside Forge instead of escaping to Chrome.
        val dl = """
            try{
              if(!window.__forgeDl){
                window.__forgeDl=true;
                document.addEventListener('click',function(e){
                  var a=e.target&&e.target.closest?e.target.closest('a[href]'):null;
                  if(!a) return;
                  var href=a.href||'';
                  var isBlob=href.indexOf('blob:')===0||href.indexOf('data:')===0;
                  if(!a.hasAttribute('download')&&!isBlob) return;
                  e.preventDefault(); e.stopPropagation();
                  var name=a.getAttribute('download')||'';
                  if(isBlob){
                    fetch(href).then(function(r){return r.blob();}).then(function(b){
                      if(b.size>67108864){ForgeDownload.onError('File too large for in-page download');return;}
                      var fr=new FileReader();
                      fr.onload=function(){
                        var s=String(fr.result);
                        ForgeDownload.saveBase64(name,b.type||'',s.substring(s.indexOf(',')+1));
                      };
                      fr.readAsDataURL(b);
                    }).catch(function(){ForgeDownload.onError('Could not read that file in-page');});
                  } else {
                    ForgeDownload.onDownload(href,name);
                  }
                },true);
              }
            }catch(e){}
        """.trimIndent()
        webView.evaluateJavascript("(function(){$dnt$saver$dl})();", null)
    }

    private fun injectMediaScanner(webView: WebView) {
        // v0.3.2: throttled + capped. v0.3.3: heavy sites (X etc.)
        // get NO MutationObserver and a slow interval — the observer
        // on X's constantly-mutating feed still stormed low-RAM phones.
        val pageUrl = webView.url ?: ""
        val cap = HeavySite.scannerCap(pageUrl)
        val intervalMs = HeavySite.scannerIntervalMs(pageUrl)
        val observer = if (HeavySite.useMutationObserver(pageUrl)) {
            "try{new MutationObserver(function(){window.__forgeScan();})" +
                ".observe(document.documentElement,{childList:true,subtree:true});}catch(e){}"
        } else {
            ""
        }
        val script = """
            (function() {
              if (window.__forgeScanner) { window.__forgeScan(); return; }
              window.__forgeScanner = true;
              var lastSent = '';
              var pending = false;
              window.__forgeScan = function() {
                if (pending) return;
                pending = true;
                setTimeout(function() {
                  pending = false;
                  var seen = {}, urls = [];
                  function push(u) {
                    if (u && u.indexOf('blob:') !== 0 && !seen[u] && urls.length < $cap) {
                      seen[u] = 1; urls.push(u);
                    }
                  }
                  try {
                    document.querySelectorAll('video, audio, source').forEach(function(el) {
                      push(el.currentSrc || el.src);
                    });
                    document.querySelectorAll(
                      'meta[property="og:video"],meta[property="og:video:url"],' +
                      'meta[property="og:video:secure_url"],meta[name="twitter:player:stream"]'
                    ).forEach(function(m) { push(m.content); });
                  } catch (e) {}
                  var joined = urls.join('\n');
                  if (joined && joined !== lastSent) {
                    lastSent = joined;
                    ForgeMedia.onMedia(joined);
                  }
                }, 800);
              };
              window.__forgeScan();
              $observer
              setInterval(window.__forgeScan, $intervalMs);
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    inner class DownloadBridge(private val tab: BrowserTab) {
        @JavascriptInterface
        fun onDownload(url: String, name: String) {
            runOnUiThread {
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    startDownload(
                        url,
                        name.takeIf { it.isNotBlank() } ?: FileNames.fromUrl(url),
                        tab,
                    )
                }
            }
        }

        @JavascriptInterface
        fun saveBase64(name: String, mime: String, base64: String) {
            Thread {
                try {
                    val bytes = android.util.Base64.decode(
                        base64, android.util.Base64.DEFAULT,
                    )
                    if (bytes.size > 64 * 1024 * 1024) {
                        runOnUiThread {
                            Toast.makeText(
                                this@MainActivity,
                                "File too large for in-page download",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                        return@Thread
                    }
                    val ext = mime.substringAfterLast('/', "")
                        .takeIf { it.isNotBlank() && it.length <= 8 }
                    val fileName = FileNames.unique(
                        name.takeIf { it.isNotBlank() }
                            ?: "download" + if (ext != null) ".$ext" else "",
                        DownloadEngine.downloadDir().list()?.toList().orEmpty(),
                    )
                    val save = {
                        java.io.File(DownloadEngine.downloadDir(), fileName)
                            .writeBytes(bytes)
                        Toast.makeText(
                            this@MainActivity,
                            "Saved $fileName in Forge downloads",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                    runOnUiThread {
                        if (downloadsUnlocked()) save() else {
                            pendingDownload = { save() }
                            showUnlockSheet()
                        }
                    }
                } catch (t: Throwable) {
                    CrashLog.record(this@MainActivity, "blob download", t)
                    runOnUiThread {
                        Toast.makeText(
                            this@MainActivity,
                            "Download failed in Forge",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }.start()
        }

        @JavascriptInterface
        fun onError(message: String) {
            runOnUiThread {
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
            }
        }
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
                AlertDialog.Builder(this)
                    .setTitle("Download when?")
                    .setItems(
                        arrayOf(
                            "⬇ Download now",
                            "📶 Later, on Wi-Fi (save mobile data)",
                        ),
                    ) { _, choice ->
                        startDownload(
                            candidate.url, suggested, activeTab,
                            if (choice == 0) DownloadWhen.NOW else DownloadWhen.WIFI_ONLY,
                        )
                    }
                    .show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    // ---------- Rewarded download gate (3 ads = 24h pass) ----------

    private fun downloadsUnlocked(): Boolean =
        Prefs.downloadPass(this).downloadsUnlocked(
            System.currentTimeMillis(), Prefs.isPro(this),
        )

    private fun onDownloadButtonTapped() {
        if (downloadsUnlocked()) {
            showMediaPicker(activeTab.detectedMedia)
        } else {
            pendingDownload = { showMediaPicker(activeTab.detectedMedia) }
            showUnlockSheet()
        }
    }

    /**
     * Opt-in rewarded unlock sheet. Reward stated up front; only a
     * completed ad (reward callback) increments the counter. No-fill /
     * offline shows an honest retry — downloads are never permanently
     * bricked by ad failure, the user can retry when ads load.
     */
    private fun showUnlockSheet() {
        val pass = Prefs.downloadPass(this)
        val now = System.currentTimeMillis()
        if (pass.downloadsUnlocked(now, Prefs.isPro(this))) {
            pendingDownload?.invoke()
            pendingDownload = null
            return
        }
        if (!AdsManager.canRequestAds) {
            // Consent not granted (or not yet gathered): ads cannot load,
            // so say that plainly instead of looping on "no ad available".
            val builder = AlertDialog.Builder(this)
                .setTitle("🔒 Unlock downloads ${pass.progressLabel()}")
                .setMessage(
                    "Free downloads unlock by watching $REWARDS_REQUIRED " +
                        "short ads, but ad consent isn't granted yet, so " +
                        "ads can't load. Your progress " +
                        "(${pass.progressLabel()}) is saved.\n\n" +
                        "Forge Pro (${ProOffer.STATUS_LABEL.lowercase()}) " +
                        "will remove ads and this gate.",
                )
                .setPositiveButton("Try again") { _, _ ->
                    AdsManager.initWithConsent(this) { showUnlockSheet() }
                }
                .setNegativeButton("Not now", null)
            if (AdsManager.privacyOptionsRequired(this)) {
                builder.setNeutralButton("Ad privacy options") { _, _ ->
                    AdsManager.showPrivacyOptions(this)
                }
            }
            builder.show()
            return
        }
        AdsManager.preloadRewarded(applicationContext)
        AlertDialog.Builder(this)
            .setTitle("🔒 Unlock downloads ${pass.progressLabel()}")
            .setMessage(
                "Watch $REWARDS_REQUIRED short ads to unlock the download " +
                    "button for 24 hours.\n\n" +
                    "Progress: ${pass.progressLabel()} watched. " +
                    "Closing an ad early doesn't count.\n\n" +
                    "Forge Pro removes this and all ads.",
            )
            .setPositiveButton("▶ Watch ad (${pass.progressLabel()})") { _, _ ->
                AdsManager.showRewarded(
                    activity = this,
                    onRewardEarned = {
                        val updated = Prefs.downloadPass(this)
                            .onRewardEarned(System.currentTimeMillis())
                        Prefs.saveDownloadPass(this, updated)
                        if (updated.passActive(System.currentTimeMillis())) {
                            Prefs.saveLastRewardUnlockMs(
                                this, System.currentTimeMillis(),
                            )
                            Toast.makeText(
                                this,
                                "⬇ Downloads unlocked for 24 hours!",
                                Toast.LENGTH_LONG,
                            ).show()
                            val pending = pendingDownload
                            pendingDownload = null
                            if (activeTab.isHome) showHome()
                            pending?.invoke()
                        } else {
                            Toast.makeText(
                                this,
                                "Counted ${updated.progressLabel()} — " +
                                    "${REWARDS_REQUIRED - updated.rewardsEarned} to go",
                                Toast.LENGTH_LONG,
                            ).show()
                            showUnlockSheet()
                        }
                    },
                    onClosedWithoutReward = {
                        Toast.makeText(
                            this,
                            "Ad closed early — that one didn't count. " +
                                "Progress stays ${Prefs.downloadPass(this).progressLabel()}.",
                            Toast.LENGTH_LONG,
                        ).show()
                        showUnlockSheet()
                    },
                    onUnavailable = {
                        AlertDialog.Builder(this)
                            .setTitle("No ad available right now")
                            .setMessage(
                                "The ad didn't load (no fill or offline), so " +
                                    "nothing was counted. Check your connection " +
                                    "and try again in a moment — your progress " +
                                    "(${Prefs.downloadPass(this).progressLabel()}) is saved.",
                            )
                            .setPositiveButton("Retry") { _, _ -> showUnlockSheet() }
                            .setNegativeButton("Later", null)
                            .show()
                    },
                )
            }
            .setNeutralButton("⭐ Forge Pro") { _, _ -> showProUpsell() }
            .setNegativeButton("Not now", null)
            .show()
    }

    /** Interstitial (capped) after a download completes — never on open. */
    private fun onDownloadsChanged() {
        val completed = DownloadEngine.queue.all()
            .filter { it.state == com.xanforge.forgebrowser.core.DownloadState.COMPLETED }
            .map { it.id }
        val newly = completed.filter { it !in seenCompletedIds }
        seenCompletedIds += completed
        if (newly.isNotEmpty() && !isFinishing) {
            AdsManager.maybeShowInterstitial(this)
        }
    }

    private fun showProUpsell() {
        val interested = Prefs.proWaitlist(this)
        val benefits = buildString {
            append("Free (current): browsing, status saver, ad-block, ")
            append("reader mode, ${MonetizationConfig.FREE_MAX_CONCURRENT} ")
            append("downloads at once. The download button unlocks by ")
            append("watching $REWARDS_REQUIRED short ads (24-hour pass), ")
            append("and free shows banner/interstitial ads.\n\n")
            append("Forge Pro adds:\n")
            ProOffer.benefits.forEach { append("• $it\n") }
            append("\nPlanned price: ")
            append(MonetizationConfig.PRO_PRICE_PLACEHOLDER)
            append("\n${ProOffer.STATUS_LABEL}. ${ProOffer.WAITLIST_NOTE}")
            if (interested) append("\n\n✓ You're on the interest list (this phone).")
        }
        AlertDialog.Builder(this)
            .setTitle("⭐ Forge Pro")
            .setMessage(benefits)
            .setPositiveButton(
                if (interested) "Remove my interest" else "I'm interested",
            ) { _, _ ->
                Prefs.saveProWaitlist(this, !interested)
                Toast.makeText(
                    this,
                    if (interested) "Interest removed."
                    else "Saved on this phone — Pro is coming soon, " +
                        "no payment taken.",
                    Toast.LENGTH_LONG,
                ).show()
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    override fun onActionModeStarted(mode: ActionMode?) {
        super.onActionModeStarted(mode)
        val menu = mode?.menu ?: return
        fun addItem(title: String, action: (String) -> Unit) {
            val item = menu.add(Menu.NONE, Menu.NONE, Menu.NONE, title)
            item.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            item.setOnMenuItemClickListener {
                activeTab.webView?.evaluateJavascript(
                    "(function(){return window.getSelection().toString();})()",
                ) { result ->
                    val selected = runCatching {
                        JSONTokener(result).nextValue() as? String
                    }.getOrNull().orEmpty().trim()
                    if (selected.isNotEmpty()) action(selected)
                }
                mode.finish()
                true
            }
        }
        addItem("🔍 Search") { loadAddress(it) }
        addItem("🌐 Translate") {
            val q = URLEncoder.encode(it, "UTF-8")
            loadUrlInActiveTab("https://translate.google.com/?sl=auto&tl=en&text=$q&op=translate")
        }
        addItem("↗ Share") { shareText(it) }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::suggestionsList.isInitialized &&
            suggestionsList.visibility == View.VISIBLE
        ) {
            hideSuggestions()
            return
        }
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
        DownloadEngine.removeListener(downloadListener)
        homeBanner?.destroy()
        saveSession()
        tabs.forEach { it.webView?.destroy() }
        super.onDestroy()
    }
}
