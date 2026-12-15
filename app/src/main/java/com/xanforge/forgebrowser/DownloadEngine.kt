package com.xanforge.forgebrowser

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import com.xanforge.forgebrowser.core.DownloadHeaders
import com.xanforge.forgebrowser.core.DownloadQueue
import com.xanforge.forgebrowser.core.HlsPlaylist
import com.xanforge.forgebrowser.core.MediaSniffer
import com.xanforge.forgebrowser.core.DownloadState
import com.xanforge.forgebrowser.core.DownloadTask
import com.xanforge.forgebrowser.core.FileNames
import com.xanforge.forgebrowser.core.NetworkType
import com.xanforge.forgebrowser.core.ProgressTracker
import com.xanforge.forgebrowser.core.ResumePolicy
import com.xanforge.forgebrowser.core.RetryPolicy
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Android-side download runner built on the pure-Kotlin core queue.
 *
 * Downloads run under a foreground service (DownloadService) so they
 * survive the app being backgrounded; pause/resume works because
 * partial files are kept and resumed with HTTP Range requests.
 */
object DownloadEngine {

    val queue = DownloadQueue(maxConcurrent = 2, wifiOnly = false)

    private val executor = Executors.newFixedThreadPool(2)

    private val retryScheduler: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor()

    /** Automatic retries already used per task (manual retry resets). */
    private val autoRetries = mutableMapOf<String, Int>()

    /** Per-task replay headers (Referer/UA/cookies). Memory only. */
    private val headersByTask = mutableMapOf<String, DownloadHeaders>()
    private val listeners = mutableListOf<() -> Unit>()

    @Volatile
    private var appContext: Context? = null

    /** Rolling speed/ETA trackers per task, for UI + notification. */
    val trackers = mutableMapOf<String, ProgressTracker>()

    fun init(context: Context) {
        appContext = context.applicationContext
        queue.wifiOnly = Prefs.settings(context).wifiOnlyDownloads
    }

    fun downloadDirFor(ctx: Context): File {
        val base = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(Environment.getExternalStorageDirectory(), "Download")
        return File(base, "ForgeBrowser").apply { mkdirs() }
    }

    fun addListener(listener: () -> Unit) {
        synchronized(listeners) { listeners += listener }
    }

    fun removeListener(listener: () -> Unit) {
        synchronized(listeners) { listeners -= listener }
    }

    private fun notifyChanged() {
        val now = System.currentTimeMillis()
        for (task in queue.all()) {
            if (task.state == DownloadState.DOWNLOADING) {
                synchronized(trackers) {
                    trackers.getOrPut(task.id) { ProgressTracker() }
                        .record(task.downloadedBytes, now)
                }
            }
        }
        val ctx = appContext
        if (ctx != null && queue.all().any {
                it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED
            }
        ) {
            runCatching { DownloadService.start(ctx) }
        }
        val snapshot = synchronized(listeners) { listeners.toList() }
        snapshot.forEach { it() }
    }

    fun downloadDir(): File {
        val ctx = appContext
        return if (ctx != null) {
            downloadDirFor(ctx)
        } else {
            File(
                File(Environment.getExternalStorageDirectory(), "Download"),
                "ForgeBrowser",
            ).apply { mkdirs() }
        }
    }

    /** Enqueues a download and starts it if policy + slots allow. */
    fun enqueue(
        url: String,
        suggestedName: String? = null,
        headers: DownloadHeaders = DownloadHeaders(),
    ): DownloadTask {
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
        synchronized(headersByTask) { headersByTask[task.id] = headers }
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
            synchronized(autoRetries) { autoRetries.remove(id) }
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
            if (MediaSniffer.extensionOf(task.url) == "m3u8") {
                runHlsDownload(task, file)
                return
            }
            val alreadyHave = if (file.exists()) file.length() else 0L
            val connection = (URL(task.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                val replay = synchronized(headersByTask) { headersByTask[id] }
                setRequestProperty(
                    "User-Agent",
                    replay?.userAgent ?: "ForgeBrowser/0.4 (Android)",
                )
                replay?.referer?.let { setRequestProperty("Referer", it) }
                replay?.cookie?.let { setRequestProperty("Cookie", it) }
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

            if (!RetryPolicy.isComplete(downloaded, total)) {
                throw IllegalStateException(
                    "Incomplete download: $downloaded of $total bytes",
                )
            }
            val current = queue.get(id) ?: return
            if (current.state == DownloadState.DOWNLOADING) {
                queue.update(
                    current.withProgress(downloaded, total)
                        .transitionTo(DownloadState.COMPLETED),
                )
            }
        } catch (e: Exception) {
            failOrRetry(id, e)
        } finally {
            notifyChanged()
            pump()
        }
    }

    /**
     * Marks a task FAILED, or — for retryable failures with budget
     * left — requeues it automatically after backoff. The partial
     * file stays on disk, so the retry resumes with HTTP Range
     * instead of starting over on metered data.
     */
    private fun failOrRetry(id: String, e: Exception) {
        val current = queue.get(id) ?: return
        if (current.state != DownloadState.DOWNLOADING) return
        val message = e.message ?: e.javaClass.simpleName
        val used = synchronized(autoRetries) { autoRetries[id] ?: 0 }
        if (RetryPolicy.shouldAutoRetry(message, used)) {
            synchronized(autoRetries) { autoRetries[id] = used + 1 }
            queue.update(
                current.transitionTo(DownloadState.FAILED, errorMessage = message),
            )
            notifyChanged()
            val delay = RetryPolicy.backoffMs(used) ?: 5_000L
            retryScheduler.schedule({
                val task = queue.get(id)
                if (task != null && task.state == DownloadState.FAILED) {
                    queue.update(task.transitionTo(DownloadState.QUEUED))
                    notifyChanged()
                    pump()
                }
            }, delay, TimeUnit.MILLISECONDS)
        } else {
            queue.update(
                current.transitionTo(DownloadState.FAILED, errorMessage = message),
            )
        }
    }

    /**
     * Open, unencrypted HLS: fetch playlist, pick best variant, download
     * segments in order and concatenate into one .ts file. Encrypted
     * playlists fail honestly — no decryption, ever.
     */
    private fun runHlsDownload(task: DownloadTask, file: File) {
        val id = task.id
        try {
            val headers = synchronized(headersByTask) { headersByTask[id] }
            fun fetchText(url: String): String {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", headers?.userAgent ?: "ForgeBrowser/0.4 (Android)")
                    headers?.referer?.let { setRequestProperty("Referer", it) }
                    headers?.cookie?.let { setRequestProperty("Cookie", it) }
                }
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("HTTP ${conn.responseCode} fetching playlist")
                }
                return conn.inputStream.bufferedReader().use { it.readText() }
            }

            var playlistUrl = task.url
            var parsed = HlsPlaylist.parse(fetchText(playlistUrl), playlistUrl)
            if (parsed.isMaster) {
                val best = HlsPlaylist.bestVariant(parsed)
                    ?: throw IllegalStateException("No HLS variants found")
                playlistUrl = best.url
                parsed = HlsPlaylist.parse(fetchText(playlistUrl), playlistUrl)
            }
            if (parsed.encrypted) {
                throw IllegalStateException("Encrypted HLS stream — cannot download")
            }
            if (parsed.segments.isEmpty()) {
                throw IllegalStateException("No segments in HLS playlist (live stream?)")
            }

            var downloaded = 0L
            FileOutputStream(file, false).use { out ->
                for (segmentUrl in parsed.segments) {
                    val current = queue.get(id) ?: return
                    if (current.state != DownloadState.DOWNLOADING) return
                    val conn = (URL(segmentUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20_000
                        readTimeout = 30_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", headers?.userAgent ?: "ForgeBrowser/0.4 (Android)")
                        headers?.referer?.let { setRequestProperty("Referer", it) }
                        headers?.cookie?.let { setRequestProperty("Cookie", it) }
                    }
                    if (conn.responseCode !in 200..299) {
                        throw IllegalStateException("HTTP ${conn.responseCode} fetching segment")
                    }
                    conn.inputStream.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            downloaded += read
                        }
                    }
                    queue.update(current.withProgress(downloaded, -1L))
                    notifyChanged()
                }
            }
            val current = queue.get(id) ?: return
            if (current.state == DownloadState.DOWNLOADING) {
                queue.update(
                    current.withProgress(downloaded, downloaded)
                        .transitionTo(DownloadState.COMPLETED),
                )
            }
        } catch (e: Exception) {
            failOrRetry(id, e)
        } finally {
            notifyChanged()
            pump()
        }
    }
}
