package com.xanforge.forgebrowser

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import com.xanforge.forgebrowser.core.DownloadQueue
import com.xanforge.forgebrowser.core.DownloadState
import com.xanforge.forgebrowser.core.DownloadTask
import com.xanforge.forgebrowser.core.FileNames
import com.xanforge.forgebrowser.core.NetworkType
import com.xanforge.forgebrowser.core.ResumePolicy
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Android-side download runner built on the pure-Kotlin core queue.
 *
 * MVP honesty: downloads run on a background thread while the app process
 * is alive. A foreground service (so downloads survive the app being
 * swiped away) is on the roadmap; pause/resume already works because
 * partial files are kept and resumed with HTTP Range requests.
 */
object DownloadEngine {

    val queue = DownloadQueue(maxConcurrent = 2, wifiOnly = false)

    private val executor = Executors.newFixedThreadPool(2)
    private val listeners = mutableListOf<() -> Unit>()

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun addListener(listener: () -> Unit) {
        synchronized(listeners) { listeners += listener }
    }

    fun removeListener(listener: () -> Unit) {
        synchronized(listeners) { listeners -= listener }
    }

    private fun notifyChanged() {
        val snapshot = synchronized(listeners) { listeners.toList() }
        snapshot.forEach { it() }
    }

    fun downloadDir(): File {
        val ctx = appContext
        val base = ctx?.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(Environment.getExternalStorageDirectory(), "Download")
        return File(base, "ForgeBrowser").apply { mkdirs() }
    }

    /** Enqueues a download and starts it if policy + slots allow. */
    fun enqueue(url: String, suggestedName: String? = null): DownloadTask {
        val existingNames = downloadDir().list()?.toList().orEmpty() +
            queue.all().map { it.fileName }
        val name = FileNames.unique(
            suggestedName ?: FileNames.fromUrl(url),
            existingNames,
        )
        val task = queue.enqueue(
            DownloadTask(
                id = UUID.randomUUID().toString(),
                url = url,
                fileName = name,
                createdAtMs = System.currentTimeMillis(),
            ),
        )
        notifyChanged()
        pump()
        return task
    }

    fun pause(id: String) {
        val task = queue.get(id) ?: return
        if (task.canTransitionTo(DownloadState.PAUSED)) {
            queue.update(task.transitionTo(DownloadState.PAUSED))
            notifyChanged()
        }
    }

    fun resume(id: String) {
        val task = queue.get(id) ?: return
        if (task.state == DownloadState.PAUSED || task.state == DownloadState.FAILED) {
            queue.update(task.transitionTo(DownloadState.QUEUED))
            notifyChanged()
            pump()
        }
    }

    fun cancel(id: String) {
        val task = queue.get(id) ?: return
        if (task.canTransitionTo(DownloadState.CANCELLED)) {
            queue.update(task.transitionTo(DownloadState.CANCELLED))
            notifyChanged()
            pump()
        }
    }

    fun currentNetwork(): NetworkType {
        val ctx = appContext ?: return NetworkType.NONE
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkType.NONE
        val network = cm.activeNetwork ?: return NetworkType.NONE
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkType.NONE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.MOBILE
            else -> NetworkType.NONE
        }
    }

    /** Starts queued tasks while slots and network policy allow. */
    fun pump() {
        val network = currentNetwork()
        queue.pauseAllForNetwork(network)
        for (task in queue.nextToStart(network)) {
            val running = task.transitionTo(DownloadState.DOWNLOADING)
            queue.update(running)
            executor.execute { runDownload(running.id) }
        }
        notifyChanged()
    }

    private fun runDownload(id: String) {
        var task = queue.get(id) ?: return
        val file = File(downloadDir(), task.fileName)
        try {
            val alreadyHave = if (file.exists()) file.length() else 0L
            val connection = (URL(task.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ForgeBrowser/0.1 (Android)")
                ResumePolicy.rangeHeader(alreadyHave)?.let {
                    setRequestProperty("Range", it)
                }
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("HTTP $status")
            }
            val decision = ResumePolicy.decide(
                downloadedBytes = alreadyHave,
                httpStatus = status,
                contentRangeStart = ResumePolicy.parseContentRangeStart(
                    connection.getHeaderField("Content-Range"),
                ),
            )
            var downloaded = when (decision) {
                ResumePolicy.ResumeDecision.APPEND -> alreadyHave
                else -> 0L
            }
            val contentLength = connection.contentLengthLong
            val total = when {
                contentLength < 0L -> task.totalBytes
                decision == ResumePolicy.ResumeDecision.APPEND -> alreadyHave + contentLength
                else -> contentLength
            }
            task = task.withProgress(downloaded, total)
            queue.update(task)
            notifyChanged()

            val output = if (decision == ResumePolicy.ResumeDecision.APPEND) {
                RandomAccessFile(file, "rw").apply { seek(downloaded) }
            } else {
                null
            }
            val stream = output?.let { java.io.FileOutputStream(it.fd) }
                ?: FileOutputStream(file, false)

            connection.inputStream.use { input ->
                stream.use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        // Pause/cancel are honoured between chunks; the
                        // partial file stays on disk for resume.
                        val current = queue.get(id) ?: return
                        if (current.state != DownloadState.DOWNLOADING) return
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        queue.update(current.withProgress(downloaded, total))
                        notifyChanged()
                    }
                }
            }
            output?.close()

            val current = queue.get(id) ?: return
            if (current.state == DownloadState.DOWNLOADING) {
                queue.update(
                    current.withProgress(downloaded, total)
                        .transitionTo(DownloadState.COMPLETED),
                )
            }
        } catch (e: Exception) {
            val current = queue.get(id)
            if (current != null && current.state == DownloadState.DOWNLOADING) {
                queue.update(
                    current.transitionTo(
                        DownloadState.FAILED,
                        errorMessage = e.message ?: e.javaClass.simpleName,
                    ),
                )
            }
        } finally {
            notifyChanged()
            pump()
        }
    }
}
