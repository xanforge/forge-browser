package com.xanforge.forgebrowser.core

/**
 * Detects downloadable media that a page openly serves (direct file URLs
 * in markup or in the page's resource list).
 *
 * Boundary, by design: this only surfaces URLs the page itself loads.
 * It does not circumvent DRM, paywalls, or streaming-service protection,
 * and HLS (.m3u8) entries are flagged as streams, not plain files.
 */

enum class MediaType {
    VIDEO,
    AUDIO,
    /** HLS playlist (.m3u8): a stream, not a single file. */
    STREAM_HLS,
    IMAGE,
    DOCUMENT,
    ARCHIVE,
    APP,
    OTHER,
}

data class MediaCandidate(
    val url: String,
    val type: MediaType,
    val extension: String,
    /** Higher is more likely to be the thing the user wants. */
    val score: Int,
)

object MediaSniffer {

    private val EXTENSION_TYPES: Map<String, MediaType> = mapOf(
        // Video
        "mp4" to MediaType.VIDEO, "webm" to MediaType.VIDEO, "mkv" to MediaType.VIDEO,
        "mov" to MediaType.VIDEO, "avi" to MediaType.VIDEO, "3gp" to MediaType.VIDEO,
        "m4v" to MediaType.VIDEO,
        // Audio
        "mp3" to MediaType.AUDIO, "m4a" to MediaType.AUDIO, "ogg" to MediaType.AUDIO,
        "opus" to MediaType.AUDIO, "wav" to MediaType.AUDIO, "flac" to MediaType.AUDIO,
        "aac" to MediaType.AUDIO,
        // Streams
        "m3u8" to MediaType.STREAM_HLS,
        // Images
        "jpg" to MediaType.IMAGE, "jpeg" to MediaType.IMAGE, "png" to MediaType.IMAGE,
        "gif" to MediaType.IMAGE, "webp" to MediaType.IMAGE, "svg" to MediaType.IMAGE,
        // Documents
        "pdf" to MediaType.DOCUMENT, "doc" to MediaType.DOCUMENT, "docx" to MediaType.DOCUMENT,
        "xls" to MediaType.DOCUMENT, "xlsx" to MediaType.DOCUMENT, "ppt" to MediaType.DOCUMENT,
        "pptx" to MediaType.DOCUMENT, "txt" to MediaType.DOCUMENT, "epub" to MediaType.DOCUMENT,
        // Archives
        "zip" to MediaType.ARCHIVE, "rar" to MediaType.ARCHIVE, "7z" to MediaType.ARCHIVE,
        "tar" to MediaType.ARCHIVE, "gz" to MediaType.ARCHIVE,
        // Apps / installers
        "apk" to MediaType.APP, "xapk" to MediaType.APP,
    )

    private fun baseScore(type: MediaType): Int = when (type) {
        MediaType.VIDEO -> 100
        MediaType.AUDIO -> 90
        MediaType.STREAM_HLS -> 80
        MediaType.APP -> 70
        MediaType.DOCUMENT -> 60
        MediaType.ARCHIVE -> 50
        MediaType.IMAGE -> 40
        MediaType.OTHER -> 0
    }

    /** Extension of a URL path, lowercased, ignoring query/fragment. "" if none. */
    fun extensionOf(url: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        val lastSegment = path.substringAfterLast('/')
        val dot = lastSegment.lastIndexOf('.')
        if (dot <= 0 || dot == lastSegment.length - 1) return ""
        return lastSegment.substring(dot + 1).lowercase()
    }

    fun classify(url: String): MediaCandidate? {
        val ext = extensionOf(url)
        val type = EXTENSION_TYPES[ext] ?: return null
        return MediaCandidate(url = url, type = type, extension = ext, score = baseScore(type))
    }

    /**
     * Classifies, dedupes (fragment-insensitive) and ranks a list of URLs,
     * e.g. performance-resource entries collected from the page.
     */
    fun detect(urls: Collection<String>): List<MediaCandidate> {
        val seen = LinkedHashMap<String, MediaCandidate>()
        for (raw in urls) {
            val url = raw.trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) continue
            val candidate = classify(url) ?: continue
            val key = url.substringBefore('#')
            if (key !in seen) seen[key] = candidate
        }
        return seen.values.sortedWith(
            compareByDescending<MediaCandidate> { it.score }.thenBy { it.url },
        )
    }

    private val ATTR_URL = Regex(
        """(?:src|href|data-src|poster)\s*=\s*["']([^"']+)["']""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Extracts candidate URLs from raw HTML, resolving relative URLs
     * against [baseUrl] with simple (non-RFC-complete) rules that cover
     * the common cases: absolute, protocol-relative, root-relative, and
     * plain relative paths.
     */
    fun extractFromHtml(html: String, baseUrl: String): List<MediaCandidate> {
        val urls = ATTR_URL.findAll(html).map { resolve(it.groupValues[1].trim(), baseUrl) }
        return detect(urls.toList())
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
