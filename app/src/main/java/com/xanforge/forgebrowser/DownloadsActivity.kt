package com.xanforge.forgebrowser

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast
import com.xanforge.forgebrowser.core.DownloadState
import com.xanforge.forgebrowser.core.FileKind
import com.xanforge.forgebrowser.core.FileKinds
import com.xanforge.forgebrowser.core.formatBytes
import com.xanforge.forgebrowser.core.formatEta
import com.xanforge.forgebrowser.core.DownloadHub
import com.xanforge.forgebrowser.core.bannerVisible
import java.io.File

/**
 * Downloads list: live progress/speed/ETA, pause/resume/cancel/retry,
 * play/open/share completed files. Downloads run under a foreground
 * service, so leaving this screen (or the app) doesn't stop them.
 */
class DownloadsActivity : Activity() {

    private lateinit var listView: ListView
    private lateinit var hubLabel: android.widget.TextView
    private lateinit var adapter: ArrayAdapter<String>
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000L)
        }
    }
    private val engineListener: () -> Unit = { runOnUiThread { render() } }
    private var banner: com.google.android.gms.ads.AdView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DownloadEngine.init(this)
        val settings = Prefs.settings(this)
        Ui.styleList(this, settings.theme)
        title = getString(R.string.downloads_title)
        val root = Ui.column(this, settings.theme).apply {
            setPadding(Ui.dp(this@DownloadsActivity, 16), Ui.dp(this@DownloadsActivity, 10),
                Ui.dp(this@DownloadsActivity, 16), Ui.dp(this@DownloadsActivity, 10))
        }
        root.addView(Ui.label(this, "⬇ Download Hub", settings.theme, 24f))
        hubLabel = Ui.smallLabel(this, "", settings.theme)
        root.addView(hubLabel)
        val hubRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        hubRow.addView(Ui.button(this, "⏸ Pause all", settings.theme) {
            DownloadEngine.queue.all()
                .filter { it.state == DownloadState.DOWNLOADING ||
                    it.state == DownloadState.QUEUED }
                .forEach { DownloadEngine.pause(it.id) }
            render()
        })
        hubRow.addView(Ui.button(this, "▶ Resume all", settings.theme) {
            DownloadEngine.queue.all()
                .filter { it.state == DownloadState.PAUSED ||
                    it.state == DownloadState.FAILED }
                .forEach { DownloadEngine.resume(it.id) }
            render()
        })
        hubRow.addView(Ui.button(this, "🧹 Clear done", settings.theme) {
            DownloadEngine.queue.all()
                .filter { it.state.isTerminal }
                .forEach { DownloadEngine.queue.remove(it.id) }
            render()
        })
        root.addView(hubRow)
        listView = ListView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Ui.bg(settings.theme))
            divider = null
            dividerHeight = Ui.dp(this@DownloadsActivity, 8)
        }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            val task = DownloadEngine.queue.all().getOrNull(position)
                ?: return@setOnItemClickListener
            showTaskActions(task.id)
        }
        root.addView(listView)
        // Adaptive banner pinned below the list (free tier, after consent).
        if (bannerVisible(Prefs.isPro(this), AdsManager.canRequestAds)) {
            banner = AdsManager.bannerView(this)
            root.addView(banner)
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        DownloadEngine.addListener(engineListener)
        banner?.resume()
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        DownloadEngine.removeListener(engineListener)
        banner?.pause()
        super.onPause()
    }

    override fun onDestroy() {
        banner?.destroy()
        super.onDestroy()
    }

    private fun render() {
        val tasks = DownloadEngine.queue.all()
        if (::hubLabel.isInitialized) {
            val stats = DownloadHub.stats(tasks)
            hubLabel.text = stats.summaryLine +
                (stats.largestFileName?.let { "\nLargest: $it" } ?: "") +
                "\nResume + speed/ETA on every file; background-safe."
        }
        val rows = if (tasks.isEmpty()) {
            com.xanforge.forgebrowser.core.UiDesign.emptyState("downloads")
                .let { listOf("${it.icon}  ${it.title}\n\n${it.body}") }
        } else {
            tasks.map { task ->
                val progress = task.progressPercent?.let { "$it%" } ?: "--%"
                val sizes = "${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}"
                val tracker = synchronized(DownloadEngine.trackers) {
                    DownloadEngine.trackers[task.id]
                }
                val speed = tracker?.speedBytesPerSec()
                val speedText = if (task.state == DownloadState.DOWNLOADING && speed != null) {
                    " · ${formatBytes(speed.toLong())}/s"
                } else ""
                val eta = if (task.state == DownloadState.DOWNLOADING) {
                    " · ETA ${formatEta(tracker?.etaSeconds(task.downloadedBytes, task.totalBytes))}"
                } else ""
                val error = task.errorMessage?.let { "\n⚠ $it" } ?: ""
                "${FileKinds.iconFor(FileKinds.kindOf(task.fileName))} ${task.fileName}\n" +
                    "${task.state} · $progress · $sizes$speedText$eta$error"
            }
        }
        adapter.clear()
        adapter.addAll(rows)
        adapter.notifyDataSetChanged()
    }

    private fun showTaskActions(id: String) {
        val task = DownloadEngine.queue.get(id) ?: return
        val actions = when (task.state) {
            DownloadState.DOWNLOADING, DownloadState.QUEUED ->
                arrayOf("⏸ Pause", "✕ Cancel")
            DownloadState.PAUSED -> arrayOf("▶ Resume", "✕ Cancel", "🗑 Remove")
            DownloadState.FAILED -> arrayOf("↻ Retry", "🗑 Remove")
            DownloadState.COMPLETED -> {
                val kind = FileKinds.kindOf(task.fileName)
                if (kind == FileKind.VIDEO || kind == FileKind.AUDIO) {
                    arrayOf("▶ Play in Forge", "↗ Open with…", "↗ Share", "🗑 Delete file")
                } else {
                    arrayOf("↗ Open with…", "↗ Share", "🗑 Delete file")
                }
            }
            DownloadState.CANCELLED -> arrayOf("↻ Retry", "🗑 Remove")
        }
        AlertDialog.Builder(this)
            .setTitle(task.fileName)
            .setItems(actions) { _, which ->
                when (actions[which]) {
                    "⏸ Pause" -> DownloadEngine.pause(id)
                    "▶ Resume", "↻ Retry" -> DownloadEngine.resume(id)
                    "✕ Cancel" -> DownloadEngine.cancel(id)
                    "🗑 Remove" -> DownloadEngine.queue.remove(id)
                    "▶ Play in Forge" -> startActivity(
                        Intent(this, PlayerActivity::class.java)
                            .putExtra(PlayerActivity.EXTRA_FILE, task.fileName),
                    )
                    "↗ Open with…" -> openExternal(task.fileName)
                    "↗ Share" -> startActivity(
                        Intent.createChooser(
                            FileShareProvider.shareIntent(task.fileName), "Share file",
                        ),
                    )
                    "🗑 Delete file" -> {
                        val file = File(DownloadEngine.downloadDirFor(this), task.fileName)
                        file.delete()
                        DownloadEngine.queue.remove(id)
                        Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
                    }
                }
                render()
            }
            .show()
    }

    private fun openExternal(fileName: String) {
        try {
            startActivity(
                Intent.createChooser(
                    FileShareProvider.openIntent(this, fileName), "Open with",
                ),
            )
        } catch (e: Exception) {
            Toast.makeText(this, "No app can open this file", Toast.LENGTH_LONG).show()
        }
    }
}
