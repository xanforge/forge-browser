package com.xanforge.forgebrowser

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.webkit.CookieManager
import android.webkit.WebStorage
import com.xanforge.forgebrowser.core.AppSettingsModel
import com.xanforge.forgebrowser.core.AppTheme
import com.xanforge.forgebrowser.core.SearchEngine
import com.xanforge.forgebrowser.core.REWARDS_REQUIRED
import com.xanforge.forgebrowser.core.formatPassRemaining

/** All toggles in one place (Titanium-style appearance/privacy settings). */
class SettingsActivity : Activity() {

    private lateinit var settings: AppSettingsModel
    private val theme get() = settings.theme

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Prefs.settings(this)
        title = "Settings"
        render()
    }

    private fun save() {
        Prefs.save(this, settings)
        DownloadEngine.queue.wifiOnly = settings.wifiOnlyDownloads
    }

    private fun render() {
        Ui.styleList(this, theme)
        val column = Ui.column(this, theme).apply {
            setPadding(Ui.dp(this@SettingsActivity, 16), Ui.dp(this@SettingsActivity, 10),
                Ui.dp(this@SettingsActivity, 16), Ui.dp(this@SettingsActivity, 24))
        }
        column.addView(Ui.label(this, "⚙ Settings", theme, 24f))

        fun section(title: String) {
            column.addView(Ui.sectionHeader(this, title, theme))
        }

        fun toggle(label: String, desc: String, value: Boolean, onChange: (Boolean) -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Ui.dp(this@SettingsActivity, 12), Ui.dp(this@SettingsActivity, 6),
                    Ui.dp(this@SettingsActivity, 12), Ui.dp(this@SettingsActivity, 6))
            }
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@SettingsActivity).apply {
                    text = label; textSize = 16f; setTextColor(Ui.text(theme))
                })
                if (desc.isNotEmpty()) addView(TextView(this@SettingsActivity).apply {
                    text = desc; textSize = 13f; setTextColor(Ui.muted(theme))
                })
            }
            row.addView(texts)
            row.addView(Switch(this).apply {
                isChecked = value
                setOnCheckedChangeListener { _, checked -> onChange(checked); save() }
            })
            column.addView(row)
        }

        fun chooser(label: String, current: String, options: List<String>, onPick: (Int) -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Ui.dp(this@SettingsActivity, 12), Ui.dp(this@SettingsActivity, 10),
                    Ui.dp(this@SettingsActivity, 12), Ui.dp(this@SettingsActivity, 10))
                addView(TextView(this@SettingsActivity).apply {
                    text = label; textSize = 16f; setTextColor(Ui.text(theme))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(TextView(this@SettingsActivity).apply {
                    text = current; textSize = 15f; setTextColor(Ui.ORANGE)
                })
                setOnClickListener {
                    AlertDialog.Builder(this@SettingsActivity)
                        .setTitle(label)
                        .setItems(options.toTypedArray()) { _, which ->
                            onPick(which); save(); render()
                        }
                        .show()
                }
            }
            column.addView(row)
        }

        section("Browsing")
        chooser(
            "Search engine", settings.searchEngine.label,
            SearchEngine.entries.map { it.label },
        ) { settings = settings.copy(searchEngine = SearchEngine.entries[it]) }
        chooser(
            "Theme", settings.theme.label,
            AppTheme.entries.map { it.label },
        ) { settings = settings.copy(theme = AppTheme.entries[it]) }
        chooser(
            "Text size", "${settings.textZoomPercent}%",
            listOf("85%", "100%", "115%", "130%", "150%"),
        ) { settings = settings.copy(textZoomPercent = listOf(85, 100, 115, 130, 150)[it]) }
        toggle("Desktop site", "Request desktop pages (desktop user-agent)",
            settings.desktopMode) { settings = settings.copy(desktopMode = it) }
        toggle("Restore tabs on launch", "Reopen last session's tabs (never incognito)",
            settings.restoreSession) { settings = settings.copy(restoreSession = it) }
        toggle("Force dark web pages", "Darken websites that have no dark mode",
            settings.forceDarkWeb) { settings = settings.copy(forceDarkWeb = it) }
        toggle("Zoom controls", "Show +/- zoom buttons on pages",
            settings.zoomControls) { settings = settings.copy(zoomControls = it) }
        toggle("Omnibox suggestions", "Suggest history, bookmarks and shortcuts as you type",
            settings.omniboxSuggestions) { settings = settings.copy(omniboxSuggestions = it) }
        toggle("Search suggestions", "Fetch live suggestions from your search engine " +
            "(typed text is sent to that engine)",
            settings.searchSuggestions) { settings = settings.copy(searchSuggestions = it) }

        section("Downloads")
        toggle("External download manager",
            "Send downloads to another app (e.g. 1DM) instead of Forge",
            settings.externalDownloadManager) {
            settings = settings.copy(externalDownloadManager = it)
        }
        toggle("Wi-Fi only downloads", "Pause downloads on mobile data",
            settings.wifiOnlyDownloads) { settings = settings.copy(wifiOnlyDownloads = it) }

        section("Data saver (lite mode)")
        column.addView(Ui.smallLabel(
            this,
            "Honest lite mode: blocks images/autoplay locally. Forge has no " +
                "compression proxy, so it does not claim Phoenix-style 90% savings.",
            theme,
        ))
        toggle("Data saver", "Block images + stop media autoplay/preload",
            settings.dataSaver) { settings = settings.copy(dataSaver = it) }
        toggle("Block images", "Never load page images",
            settings.blockImages) { settings = settings.copy(blockImages = it) }
        toggle("JavaScript", "Turn off for maximum lite/privacy (breaks many sites)",
            settings.javaScriptEnabled) { settings = settings.copy(javaScriptEnabled = it) }

        section("Privacy & security")
        toggle("Ad & tracker blocker",
            "Bundled blocklist · ${settings.blockedCount} blocked so far",
            settings.adBlockEnabled) { settings = settings.copy(adBlockEnabled = it) }
        if (settings.adBlockAllowlist.isNotEmpty()) {
            column.addView(Ui.smallLabel(
                this,
                "Ads allowed on: ${settings.adBlockAllowlist.joinToString(", ")}",
                theme,
            ))
            column.addView(Ui.button(this, "Clear ad-block allowlist", theme) {
                settings = settings.copy(adBlockAllowlist = emptySet())
                save(); render()
            })
        }
        toggle("Block pop-ups", "Stop sites opening unsolicited windows",
            settings.popupsBlocked) { settings = settings.copy(popupsBlocked = it) }
        toggle("Cookies", "Allow sites to store cookies",
            settings.cookiesEnabled) {
            settings = settings.copy(cookiesEnabled = it)
            CookieManager.getInstance().setAcceptCookie(it)
        }
        toggle("Do Not Track", "Send DNT: 1 header + navigator signal where possible",
            settings.doNotTrack) { settings = settings.copy(doNotTrack = it) }
        toggle("Deceptive-site warnings",
            "On-device checks for phishing tricks (@ URLs, fake brand domains). " +
                "Not Google Safe Browsing.",
            settings.safeBrowsing) { settings = settings.copy(safeBrowsing = it) }
        column.addView(Ui.smallLabel(
            this,
            "🔑 Passwords: Forge stores no passwords. Android Autofill is " +
                "enabled, so your password manager (Google, Bitwarden…) can " +
                "fill logins. A built-in vault needs a proper crypto design " +
                "and is on the roadmap, not faked.",
            theme,
        ))

        section("Ads & download pass")
        val pass = Prefs.downloadPass(this)
        val nowMs = System.currentTimeMillis()
        column.addView(Ui.smallLabel(
            this,
            when {
                Prefs.isPro(this) ->
                    "⭐ Forge Pro: downloads always unlocked, no ads."
                pass.passActive(nowMs) ->
                    "⬇ Download pass active — " +
                        "${formatPassRemaining(pass.passRemainingMs(nowMs))}. " +
                        "After it expires, watch $REWARDS_REQUIRED short ads to renew."
                else ->
                    "🔒 Downloads locked (${pass.progressLabel()}). Tap the " +
                        "download button and watch $REWARDS_REQUIRED short ads " +
                        "to unlock for 24 hours. Free tier shows banner/" +
                        "interstitial ads; Pro removes all ads."
            },
            theme,
        ))
        column.addView(Ui.button(
            this,
            if (Prefs.proWaitlist(this)) "⭐ Forge Pro — interest saved ✓"
            else "⭐ Forge Pro (coming soon, not on sale)",
            theme,
        ) {
            val nowInterested = !Prefs.proWaitlist(this)
            Prefs.saveProWaitlist(this, nowInterested)
            Toast.makeText(
                this,
                if (nowInterested) {
                    "Interest saved on this phone only. Pro will remove " +
                        "all ads; no payment is taken yet."
                } else "Interest removed.",
                Toast.LENGTH_LONG,
            ).show()
            render()
        })
        if (AdsManager.privacyOptionsRequired(this)) {
            column.addView(Ui.button(this, "🔐 Ad privacy options", theme) {
                AdsManager.showPrivacyOptions(this)
            })
        }

        section("App lock")
        val pinSet = Prefs.pinHash(this) != null
        column.addView(Ui.smallLabel(
            this,
            if (pinSet) "🔒 PIN lock is ON. Forge asks for your PIN on open."
            else "Set a 4–8 digit PIN to lock Forge on open. Only a hash is stored.",
            theme,
        ))
        column.addView(Ui.button(
            this, if (pinSet) "🔑 Change PIN" else "🔑 Set PIN", theme,
        ) { promptPin() })
        if (pinSet) {
            column.addView(Ui.button(this, "🔓 Remove PIN", theme) {
                Prefs.savePin(this, null, Prefs.pinSalt(this))
                Toast.makeText(this, "PIN removed", Toast.LENGTH_SHORT).show()
                render()
            })
        }

        section("Data")
        column.addView(Ui.smallLabel(
            this,
            "Choose exactly what to clear — history, cookies, cache, " +
                "download history and more. Unticked items are kept.",
            theme,
        ))
        column.addView(Ui.button(this, "🧹 Clear browsing data…", theme, primary = true) {
            ClearDataDialog.show(this, theme) {
                // No live WebViews here; cacheDir is cleared by the dialog.
            }
        })

        section("Diagnostics")
        val crashCount = CrashLog.count(this)
        val lastCrash = CrashLog.last(this)
        column.addView(Ui.smallLabel(
            this,
            if (lastCrash == null) {
                "No crashes recorded. If Forge ever force-stops, the " +
                    "details will appear here so they can be reported."
            } else {
                "$crashCount crash(es) recorded. Last crash:\n\n$lastCrash"
            },
            theme,
        ))
        if (lastCrash != null) {
            column.addView(Ui.button(this, "📋 Copy crash log", theme) {
                val cm = getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(
                    android.content.ClipData.newPlainText("Forge crash log", lastCrash),
                )
                Toast.makeText(this, "Crash log copied", Toast.LENGTH_SHORT).show()
            })
            column.addView(Ui.button(this, "🧹 Clear crash log", theme) {
                CrashLog.clear(this)
                render()
            })
        }

        section("About")
        column.addView(Ui.smallLabel(
            this,
            "Forge Browser " + BuildConfig.VERSION_NAME + " by XanForge. AdMob ads + Chrome-parity pack + Phoenix-style downloader + " +
                "status saver, Titanium-style privacy/reader controls. " +
                "Chrome extensions need a Chromium fork and are on the roadmap, " +
                "not faked here. YouTube/DRM downloads are not offered " +
                "(Google policy, same as Phoenix).",
            theme,
        ))

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.bg(theme))
            addView(column)
        })
    }

    private fun promptPin() {
        val input = android.widget.EditText(this).apply {
            hint = "4–8 digit PIN"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle("🔑 Set PIN")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val pin = input.text.toString().trim()
                if (!com.xanforge.forgebrowser.core.PinLock.isValidPin(pin)) {
                    Toast.makeText(this, "PIN must be 4–8 digits", Toast.LENGTH_LONG).show()
                } else {
                    val salt = System.currentTimeMillis().toString()
                    Prefs.savePin(
                        this,
                        com.xanforge.forgebrowser.core.PinLock.hash(pin, salt),
                        salt,
                    )
                    Toast.makeText(this, "🔒 PIN lock on", Toast.LENGTH_SHORT).show()
                    render()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
