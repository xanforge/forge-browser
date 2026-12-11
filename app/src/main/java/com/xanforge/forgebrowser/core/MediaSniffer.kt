package com.xanforge.forgebrowser.core

/**
 * Detects downloadable media that a page openly serves: direct file URLs
 * in markup, <video>/<audio> sources, and media network requests the
 * WebView itself makes (shouldInterceptRequest), including CDN URLs
 * without a file extension (X/Twitter, TikTok, Facebook, Instagram,
 * YouTube googlevideo).
 *
 * Boundary, by design: this only surfaces URLs the page itself loads
 * for playback. It does not circumvent DRM, paywalls, login walls, or
 * streaming-service protection, and it never cracks signature ciphers.
 * Protected/segmented streams may be detected but fail to download;
 * candidates carry an honest [MediaCandidate.note] saying so.
 */

enum class MediaType {
    VIDEO,
    AUDIO,
    /** HLS playlist (.m3u8): a stream, not a single file. */
    STREAM_HLS,
    /** DASH manifest (.mpd): a stream, not a single file. */
    STREAM_DASH,
    IMAGE,
    DOCUMENT,
    ARCHIVE,
    APP,
    OTHER,
}

enum class MediaSource { NETWORK, DOM, HTML, UNKNOWN }

data class MediaCandidate(
    val url: String,
    val type: MediaType,
    val extension: String,
    /** Higher is more likely to be the thing the user wants. */
    val score: Int,
    /** e.g. "720p", "1280x720", when the URL reveals it. */
    val qualityLabel: String? = null,
    /** Platform the URL pattern belongs to, e.g. "X", "TikTok". */
    val platform: String? = null,
    /** False when we can see it but honestly cannot save it as a file. */
    val downloadable: Boolean = true,
    /** Honest per-item caveat shown in the picker, if any. */
    val note: String? = null,
    val source: MediaSource = MediaSource.UNKNOWN,
) {
    val isStream: Boolean
        get() = type == MediaType.STREAM_HLS || type == MediaType.STREAM_DASH

    /** What the download button counts: playable media + streams. */
    val isPlayableMedia: Boolean
        get() = type == MediaType.VIDEO || type == MediaType.AUDIO || isStream
}

object MediaSniffer {

    private val EXTENSION_TYPES: Map<String, MediaType> = mapOf(
        "mp4" to MediaType.VIDEO, "webm" to MediaType.VIDEO, "mkv" to MediaType.VIDEO,
        "mov" to MediaType.VIDEO, "avi" to MediaType.VIDEO, "3gp" to MediaType.VIDEO,
        "m4v" to MediaType.VIDEO,
        "mp3" to MediaType.AUDIO, "m4a" to MediaType.AUDIO, "ogg" to MediaType.AUDIO,
        "opus" to MediaType.AUDIO, "wav" to MediaType.AUDIO, "flac" to MediaType.AUDIO,
        "aac" to MediaType.AUDIO,
        "m3u8" to MediaType.STREAM_HLS, "mpd" to MediaType.STREAM_DASH,
        "jpg" to MediaType.IMAGE, "jpeg" to MediaType.IMAGE, "png" to MediaType.IMAGE,
        "gif" to MediaType.IMAGE, "webp" to MediaType.IMAGE, "svg" to MediaType.IMAGE,
        "pdf" to MediaType.DOCUMENT, "doc" to MediaType.DOCUMENT, "docx" to MediaType.DOCUMENT,
        "xls" to MediaType.DOCUMENT, "xlsx" to MediaType.DOCUMENT, "ppt" to MediaType.DOCUMENT,
        "pptx" to MediaType.DOCUMENT, "txt" to MediaType.DOCUMENT, "epub" to MediaType.DOCUMENT,
        "zip" to MediaType.ARCHIVE, "rar" to MediaType.ARCHIVE, "7z" to MediaType.ARCHIVE,
        "tar" to MediaType.ARCHIVE, "gz" to MediaType.ARCHIVE,
        "apk" to MediaType.APP, "xapk" to MediaType.APP,
    )

    /** Segment/init extensions: parts of a stream, never offered alone. */
    private val SEGMENT_EXTENSIONS = setOf("ts", "m4s", "cmfv", "cmfa", "cmft")

    private fun baseScore(type: MediaType): Int = when (type) {
        MediaType.VIDEO -> 100
        MediaType.AUDIO -> 90
        MediaType.STREAM_HLS -> 85
        MediaType.STREAM_DASH -> 60
        MediaType.APP -> 70
        MediaType.DOCUMENT -> 60
        MediaType.ARCHIVE -> 50
        MediaType.IMAGE -> 40
        MediaType.OTHER -> 0
    }

    fun extensionOf(url: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        val lastSegment = path.substringAfterLast('/')
        val dot = lastSegment.lastIndexOf('.')
        if (dot <= 0 || dot == lastSegment.length - 1) return ""
        return lastSegment.substring(dot + 1).lowercase()
    }

    fun hostOf(url: String): String =
        url.substringAfter("://", "").substringBefore('/').substringBefore('?')
            .substringBefore(':').lowercase()

    private fun pathAndQuery(url: String): String =
        url.substringAfter("://", url).substringAfter('/', "").lowercase()

    /** Tracking pixels, beacons, thumbnails, previews, stream segments. */
    fun isNoise(url: String): Boolean {
        val ext = extensionOf(url)
        if (ext in SEGMENT_EXTENSIONS) return true
        val pq = pathAndQuery(url)
        val file = pq.substringBefore('?').substringAfterLast('/')
        if (file.startsWith("init.") || file.startsWith("init-") || file == "init.mp4") return true
        val noiseMarkers = listOf(
            "tracking", "/beacon", "pixel.gif", "1x1", "analytics",
            "thumbnail", "/thumb", "thumb_", "_thumb", "preview_", "/preview/",
            "poster", "sprite", "favicon", "logo.", "/ads/", "doubleclick",
        )
        // A real video file that merely contains a marker word in a long
        // CDN path should survive; only flag markers for non-video URLs.
        val looksVideo = ext in setOf("mp4", "webm", "mov", "m4v", "m3u8")
        if (!looksVideo && noiseMarkers.any { it in pq }) return true
        return false
    }

    /** Quality hint from URL: 720p, 1280x720, itag, bitrate params. */
    fun qualityOf(url: String): Pair<String?, Int> {
        val pq = pathAndQuery(url)
        Regex("""(\d{3,4})x(\d{3,4})""").find(pq)?.let {
            val h = it.groupValues[2].toIntOrNull() ?: 0
            if (h in 144..4320) return "${it.groupValues[1]}x${it.groupValues[2]}" to h
        }
        Regex("""(?:^|[^0-9])(\d{3,4})p(?:[^0-9]|$)""").find(pq)?.let {
            val h = it.groupValues[1].toIntOrNull() ?: 0
            if (h in 144..4320) return "${h}p" to h
        }
        // Common YouTube itags (progressive + adaptive video heights).
        val itag = Regex("""[?&]itag=(\d+)""").find(pq)?.groupValues?.get(1)?.toIntOrNull()
        val itagHeight = when (itag) {
            18 -> 360; 22 -> 720; 37 -> 1080; 59 -> 480
            133 -> 240; 134 -> 360; 135 -> 480; 136 -> 720; 137 -> 1080
            138 -> 2160; 160 -> 144; 242 -> 240; 243 -> 360; 244 -> 480
            247 -> 720; 248 -> 1080; 271 -> 1440; 313 -> 2160
            else -> null
        }
        if (itagHeight != null) return "${itagHeight}p" to itagHeight
        return null to 0
    }

    private data class PlatformHit(
        val platform: String,
        val type: MediaType,
        val downloadable: Boolean = true,
        val note: String? = null,
    )

    /** CDN heuristics for extensionless media URLs. */
    private fun platformHit(url: String): PlatformHit? {
        val host = hostOf(url)
        val pq = pathAndQuery(url)
        return when {
            host == "video.twimg.com" || host.endsWith(".video.twimg.com") ->
                PlatformHit("X", MediaType.VIDEO)
            host.contains("tiktokcdn") || host.contains("tiktokv.com") ||
                host.contains("musical.ly") ->
                if ("video" in pq || "mime_type=video" in pq || pq.contains(".mp4")) {
                    PlatformHit("TikTok", MediaType.VIDEO)
                } else null
            host.contains("fbcdn.net") || host.contains("cdninstagram.com") -> {
                val platform = if (host.contains("cdninstagram")) "Instagram" else "Facebook"
                when {
                    ".mp4" in pq || "/v/" in pq || "video" in pq ->
                        PlatformHit(platform, MediaType.VIDEO)
                    else -> null
                }
            }
            host.contains("googlevideo.com") && "videoplayback" in pq ->
                PlatformHit(
                    "YouTube", MediaType.VIDEO,
                    note = "YouTube stream: may be video-only, expire, or be " +
                        "protected — download may fail",
                )
            host.contains("youtube.com") && ("/api/manifest/" in pq || "dash" in pq) ->
                PlatformHit(
                    "YouTube", MediaType.STREAM_DASH, downloadable = false,
                    note = "Protected/segmented YouTube stream — can't save as a file",
                )
            "videodelivery.net" in host || "/video/" in pq && "mime" in pq ->
                PlatformHit("Web", MediaType.VIDEO)
            else -> null
        }
    }

    /**
     * Classify one URL, optionally with the response Content-Type the
     * network layer saw. Returns null for non-media / noise.
     */
    fun classify(
        url: String,
        contentType: String? = null,
        source: MediaSource = MediaSource.UNKNOWN,
    ): MediaCandidate? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        if (isNoise(trimmed)) return null

        val ext = extensionOf(trimmed)
        val hit = platformHit(trimmed)
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase()

        val type: MediaType = when {
            ext in EXTENSION_TYPES -> EXTENSION_TYPES.getValue(ext)
            ct == "application/vnd.apple.mpegurl" || ct == "application/x-mpegurl" ->
                MediaType.STREAM_HLS
            ct == "application/dash+xml" -> MediaType.STREAM_DASH
            ct != null && ct.startsWith("video/") -> MediaType.VIDEO
            ct != null && ct.startsWith("audio/") -> MediaType.AUDIO
            hit != null -> hit.type
            // Extensionless URL whose query names a media file.
            Regex("""[?&](?:filename|file|name)=[^&]*\.(mp4|webm|mov|mp3|m4a)""")
                .containsMatchIn(pathAndQuery(trimmed)) -> MediaType.VIDEO
            else -> return null
        }

        val (quality, height) = qualityOf(trimmed)
        var score = baseScore(type) + height / 20
        if (ext == "mp4") score += 15 // progressive mp4 plays everywhere
        if (hit != null) score += 10
        val note = hit?.note ?: when (type) {
            MediaType.STREAM_HLS -> "Open HLS stream — saved as one .ts file"
            MediaType.STREAM_DASH -> "DASH stream — detected, not downloadable yet"
            else -> null
        }
        return MediaCandidate(
            url = trimmed,
            type = type,
            extension = ext.ifEmpty {
                when (type) {
                    MediaType.VIDEO -> "mp4"
                    MediaType.AUDIO -> "m4a"
                    MediaType.STREAM_HLS -> "m3u8"
                    MediaType.STREAM_DASH -> "mpd"
                    else -> ""
                }
            },
            score = score,
            qualityLabel = quality,
            platform = hit?.platform,
            downloadable = hit?.downloadable ?: (type != MediaType.STREAM_DASH),
            note = note,
            source = source,
        )
    }

    /** Dedupe key: fragment- and volatile-range-param-insensitive. */
    fun normalizeKey(url: String): String {
        val noFragment = url.substringBefore('#')
        val base = noFragment.substringBefore('?')
        val query = noFragment.substringAfter('?', "")
        if (query.isEmpty()) return base
        val volatile = setOf("range", "rn", "rbuf", "sq", "alr", "keepalive", "expire")
        val kept = query.split('&').filter { part ->
            part.substringBefore('=').lowercase() !in volatile
        }
        return if (kept.isEmpty()) base else base + "?" + kept.joinToString("&")
    }

    fun detect(
        urls: Collection<String>,
        source: MediaSource = MediaSource.UNKNOWN,
    ): List<MediaCandidate> = merge(emptyList(), urls.mapNotNull { classify(it, source = source) })

    /** Merge new candidates into existing, dedupe, rank best-first. */
    fun merge(
        existing: List<MediaCandidate>,
        new: List<MediaCandidate>,
    ): List<MediaCandidate> {
        val byKey = LinkedHashMap<String, MediaCandidate>()
        for (candidate in existing + new) {
            val key = normalizeKey(candidate.url)
            val prev = byKey[key]
            if (prev == null || candidate.score > prev.score) byKey[key] = candidate
        }
        return byKey.values.sortedWith(
            compareByDescending<MediaCandidate> { it.score }.thenBy { it.url },
        )
    }

    private val ATTR_URL = Regex(
        """(?:src|href|data-src|poster|content)\s*=\s*["']([^"']+)["']""",
        RegexOption.IGNORE_CASE,
    )

    fun extractFromHtml(html: String, baseUrl: String): List<MediaCandidate> {
        val urls = ATTR_URL.findAll(html).map { resolve(it.groupValues[1].trim(), baseUrl) }
        return detect(urls.toList(), MediaSource.HTML)
    }

    fun resolve(url: String, baseUrl: String): String = when {
        url.startsWith("http://") || url.startsWith("https://") -> url
        url.startsWith("//") -> {
            val scheme = baseUrl.substringBefore("://", "https")
            "$scheme:$url"
        }
        url.startsWith("/") -> {
            val origin = Regex("""^(https?://[^/]+)""").find(baseUrl)?.groupValues?.get(1)
            if (origin != null) origin + url else url
        }
        url.startsWith("data:") || url.startsWith("blob:") || url.startsWith("javascript:") -> url
        else -> {
            val dir = baseUrl.substringBefore('?').substringBeforeLast('/', "")
            if (dir.isEmpty()) url else "$dir/$url"
        }
    }
}

/**
 * Headers a download should replay so CDN URLs that were served to the
 * WebView session keep working (Referer / User-Agent / cookies). Kept in
 * memory only — cookies are never persisted or logged.
 */
data class DownloadHeaders(
    val referer: String? = null,
    val userAgent: String? = null,
    val cookie: String? = null,
) {
    fun toMap(): Map<String, String> = buildMap {
        referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
        userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
        cookie?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
    }

    companion object {
        /** Origin-style referer for a page URL, or the page URL itself. */
        fun refererFor(pageUrl: String?): String? =
            pageUrl?.takeIf { it.startsWith("http") }
    }
}
