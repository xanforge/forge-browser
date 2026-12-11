package com.xanforge.forgebrowser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import com.xanforge.forgebrowser.core.FileNames
import com.xanforge.forgebrowser.core.MediaCandidate
import com.xanforge.forgebrowser.core.MediaSniffer
import com.xanforge.forgebrowser.core.MediaType
import com.xanforge.forgebrowser.core.MonetizationConfig

/**
 * MVP browser shell: address/search bar, basic tabs, back/forward/reload,
 * download interception, and a media-sniffer button that lists media the
 * current page openly serves.
 *
 * UI is built programmatically to keep the scaffold dependency-free
 * (no AndroidX); a designed UI is a roadmap item, not an MVP blocker.
 */
class MainActivity : Activity() {

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0

    private lateinit var addressBar: EditText
    private lateinit var tabButton: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var webContainer: FrameLayout

    private val activeTab: BrowserTab
        get() = tabs[activeTabIndex]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DownloadEngine.init(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 8, 8, 8)
        }

        fun toolButton(label: String, onClick: () -> Unit) = Button(this).apply {
            text = label
            minWidth = 0
            setPadding(16, 8, 16, 8)
            setOnClickListener { onClick() }
        }

        toolbar.addView(toolButton("‹") { activeTab.webView?.goBack() })
        toolbar.addView(toolButton("›") { activeTab.webView?.goForward() })
        toolbar.addView(toolButton("↻") { activeTab.webView?.reload() })

        addressBar = EditText(this).apply {
            hint = getString(R.string.address_hint)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    loadAddress(text.toString())
                    true
                } else {
                    false
                }
            }
        }
        toolbar.addView(addressBar)

        tabButton = toolButton("1") { showTabPicker() }
        toolbar.addView(tabButton)
        toolbar.addView(toolButton("⬇") {
            startActivity(Intent(this, DownloadsActivity::class.java))
        })
        toolbar.addView(toolButton("🎬") { sniffMedia() })
        toolbar.addView(toolButton("⭐") { showProUpsell() })

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = android.view.View.GONE
        }

        webContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
        }

        root.addView(toolbar)
        root.addView(progressBar)
        root.addView(webContainer)
        setContentView(root)

        val startUrl = intent?.dataString ?: BrowserTab.HOME_URL
        openTab(startUrl)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { openTab(it) }
    }

    private fun loadAddress(input: String) {
        val url = resolveAddressInput(input)
        activeTab.url = url
        activeTab.webView?.loadUrl(url)
    }

    private fun openTab(url: String) {
        tabs += BrowserTab(url = url)
        switchToTab(tabs.lastIndex)
    }

    private fun switchToTab(index: Int) {
        activeTabIndex = index
        val tab = activeTab
        val webView = tab.webView ?: createWebView(tab).also { tab.webView = it }
        webContainer.removeAllViews()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webContainer.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        addressBar.setText(tab.url)
        tabButton.text = tabs.size.toString()
        if (webView.url == null) webView.loadUrl(tab.url)
    }

    private fun showTabPicker() {
        val titles = tabs.mapIndexed { i, tab ->
            val marker = if (i == activeTabIndex) "● " else ""
            "$marker${tab.title.ifBlank { tab.url }}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Tabs")
            .setItems(titles) { _, which -> switchToTab(which) }
            .setPositiveButton("New tab") { _, _ -> openTab(BrowserTab.HOME_URL) }
            .setNegativeButton("Close tab") { _, _ -> closeActiveTab() }
            .show()
    }

    private fun closeActiveTab() {
        if (tabs.size == 1) {
            activeTab.webView?.loadUrl(BrowserTab.HOME_URL)
            return
        }
        val removed = tabs.removeAt(activeTabIndex)
        removed.webView?.destroy()
        switchToTab(activeTabIndex.coerceAtMost(tabs.lastIndex))
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(tab: BrowserTab): WebView {
        val webView = WebView(this)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            // Do not let pages autoplay media and burn data.
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        webView.addJavascriptInterface(MediaBridge(), "ForgeMedia")
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (tab.id == activeTab.id) {
                    progressBar.progress = newProgress
                    progressBar.visibility =
                        if (newProgress in 1..99) android.view.View.VISIBLE
                        else android.view.View.GONE
                }
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) tab.title = title
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val scheme = request.url.scheme?.lowercase()
                // Keep http(s) in the browser; hand other schemes (tel:,
                // mailto:, intent:) to the system.
                if (scheme == "http" || scheme == "https") return false
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, request.url))
                    true
                } catch (e: Exception) {
                    true
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                tab.url = url
                if (tab.id == activeTab.id) addressBar.setText(url)
            }
        }
        webView.setDownloadListener { url, _, contentDisposition, mimeType, _ ->
            val name = FileNames.fromContentDisposition(contentDisposition)
                ?: FileNames.fromUrl(url, extensionHint = mimeType?.substringAfterLast('/'))
            val task = DownloadEngine.enqueue(url, name)
            Toast.makeText(
                this,
                "Downloading ${task.fileName}",
                Toast.LENGTH_SHORT,
            ).show()
        }
        return webView
    }

    /** Collects resource URLs from the page and lists downloadable media. */
    private fun sniffMedia() {
        val webView = activeTab.webView ?: return
        val script = """
            (function() {
              var urls = [];
              try {
                performance.getEntriesByType('resource').forEach(function(r){ urls.push(r.name); });
              } catch (e) {}
              document.querySelectorAll('video, audio, source, a[href]').forEach(function(el) {
                var u = el.currentSrc || el.src || el.href;
                if (u) urls.push(u);
              });
              ForgeMedia.onMedia(urls.join('\n'));
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    inner class MediaBridge {
        @JavascriptInterface
        fun onMedia(joinedUrls: String) {
            val candidates = MediaSniffer.detect(joinedUrls.lines())
            runOnUiThread { showMediaPicker(candidates) }
        }
    }

    private fun showMediaPicker(candidates: List<MediaCandidate>) {
        if (candidates.isEmpty()) {
            Toast.makeText(this, "No downloadable media found on this page", Toast.LENGTH_SHORT)
                .show()
            return
        }
        val labels = candidates.map { candidate ->
            val kind = when (candidate.type) {
                MediaType.VIDEO -> "Video"
                MediaType.AUDIO -> "Audio"
                MediaType.STREAM_HLS -> "Stream (HLS)"
                MediaType.IMAGE -> "Image"
                MediaType.DOCUMENT -> "Document"
                MediaType.ARCHIVE -> "Archive"
                MediaType.APP -> "App"
                MediaType.OTHER -> "File"
            }
            "$kind · ${FileNames.fromUrl(candidate.url)}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Media on this page")
            .setItems(labels) { _, which ->
                val candidate = candidates[which]
                if (candidate.type == MediaType.STREAM_HLS) {
                    Toast.makeText(
                        this,
                        "HLS streams are not downloadable yet (roadmap)",
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    val task = DownloadEngine.enqueue(candidate.url)
                    Toast.makeText(
                        this,
                        "Downloading ${task.fileName}",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            .show()
    }

    /**
     * Forge Pro upsell surface. There is no payment flow yet — the button
     * is honest about that instead of faking a checkout. See
     * MONETIZATION.md for what has to exist before Pro can be sold.
     */
    private fun showProUpsell() {
        val config = MonetizationConfig()
        val benefits = """
            Free (current): browsing, media sniffer,
            ${MonetizationConfig.FREE_MAX_CONCURRENT} downloads at once, pause/resume.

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
                Toast.makeText(
                    this,
                    "Pro is coming soon — thanks for the interest!",
                    Toast.LENGTH_LONG,
                ).show()
            }
            .setNegativeButton("Not now", null)
            .show()
        check(!config.isPro) { "Default build must ship as the free tier" }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val webView = activeTab.webView
        if (webView != null && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        tabs.forEach { it.webView?.destroy() }
        super.onDestroy()
    }
}
