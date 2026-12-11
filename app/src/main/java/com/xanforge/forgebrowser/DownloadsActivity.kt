package com.xanforge.forgebrowser

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.Toast
import com.xanforge.forgebrowser.core.DownloadState
import com.xanforge.forgebrowser.core.formatBytes
import com.xanforge.forgebrowser.core.formatEta

/**
 * Downloads list: progress per task, tap for pause/resume/cancel.
 * Refreshes once a second while visible (MVP-simple; a RecyclerView with
 * diffing is a roadmap polish item).
 */
class DownloadsActivity : Activity() {

    private lateinit var listView: ListView
    private lateinit var adapter: ArrayAdapter<String>
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000L)
        }
    }
    private val engineListener: () -> Unit = {
        runOnUiThread { render() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DownloadEngine.init(this)
        listView = ListView(this)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            val task = DownloadEngine.queue.all().getOrNull(position) ?: return@setOnItemClickListener
            showTaskActions(task.id, task.fileName, task.state)
        }
        setContentView(listView)
        title = getString(R.string.downloads_title)
    }

    override fun onResume() {
        super.onResume()
        DownloadEngine.addListener(engineListener)
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        DownloadEngine.removeListener(engineListener)
        super.onPause()
    }

    private fun render() {
        val tasks = DownloadEngine.queue.all()
        val rows = if (tasks.isEmpty()) {
            listOf("No downloads yet. Tap 🎬 on a page with media, or a download link.")
        } else {
            tasks.map { task ->
                val progress = task.progressPercent?.let { "$it%" } ?: "--%"
                val sizes = "${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}"
                val eta = formatEta(null) // live ETA wiring is a roadmap item
                val error = task.errorMessage?.let { "\n$it" } ?: ""
                "${task.fileName}\n${task.state} · $progress · $sizes · ETA $eta$error"
            }
        }
        adapter.clear()
        adapter.addAll(rows)
        adapter.notifyDataSetChanged()
    }

    private fun showTaskActions(id: String, fileName: String, state: DownloadState) {
        val actions = when (state) {
            DownloadState.DOWNLOADING, DownloadState.QUEUED -> arrayOf("Pause", "Cancel")
            DownloadState.PAUSED, DownloadState.FAILED -> arrayOf("Resume", "Cancel")
            else -> arrayOf("Remove from list")
        }
        AlertDialog.Builder(this)
            .setTitle(fileName)
            .setItems(actions) { _, which ->
                when (actions[which]) {
                    "Pause" -> DownloadEngine.pause(id)
                    "Resume" -> DownloadEngine.resume(id)
                    "Cancel" -> DownloadEngine.cancel(id)
                    "Remove from list" -> DownloadEngine.queue.remove(id)
                }
                Toast.makeText(this, actions[which], Toast.LENGTH_SHORT).show()
                render()
            }
            .show()
    }
}
