package com.xanforge.forgebrowser.core

import java.net.URLDecoder

/**
 * Filename derivation and sanitization for downloads.
 *
 * Servers and URLs hand us hostile names ("../../etc/passwd", 300-char
 * titles, names with no extension). Everything that reaches disk goes
 * through here first.
 */
object FileNames {

    private const val MAX_LENGTH = 120
    private val ILLEGAL = Regex("""[\\/:*?"<>|\u0000-\u001F]""")

    /**
     * Makes [raw] safe to use as a single filename (no path separators,
     * no leading dots, bounded length, extension preserved when possible).
     */
    fun sanitize(raw: String?): String {
        var name = raw.orEmpty().trim()
        // Strip any directory part, whichever separator was used.
        name = name.substringAfterLast('/').substringAfterLast('\\')
        name = ILLEGAL.replace(name, "_")
        name = name.trim().trim('.', ' ')
        if (name.isEmpty()) return "download"

        if (name.length > MAX_LENGTH) {
            val dot = name.lastIndexOf('.')
            val ext = if (dot in 1 until name.length - 1 && name.length - dot <= 10) {
                name.substring(dot)
            } else {
                ""
            }
            name = name.substring(0, MAX_LENGTH - ext.length).trim('.', ' ') + ext
        }
        return name.ifEmpty { "download" }
    }

    /**
     * Derives a filename from a URL's last path segment, percent-decoded.
     * Falls back to [fallback] (e.g. from Content-Disposition or page title)
     * and finally to "download" plus [extensionHint] if given.
     */
    fun fromUrl(url: String, fallback: String? = null, extensionHint: String? = null): String {
        val path = url.substringBefore('?').substringBefore('#')
        val last = path.substringAfterLast('/')
        val decoded = try {
            URLDecoder.decode(last, "UTF-8")
        } catch (e: Exception) {
            last
        }
        if (decoded.isNotBlank() && decoded.contains('.')) return sanitize(decoded)
        if (!fallback.isNullOrBlank()) return sanitize(fallback)
        if (decoded.isNotBlank()) {
            val base = sanitize(decoded)
            return if (!extensionHint.isNullOrBlank()) "$base.${extensionHint.trimStart('.')}" else base
        }
        return if (!extensionHint.isNullOrBlank()) {
            "download.${extensionHint.trimStart('.')}"
        } else {
            "download"
        }
    }

    /**
     * Parses a Content-Disposition header for filename / filename*.
     * Returns null when the header carries no usable name.
     */
    fun fromContentDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        // RFC 5987 form first: filename*=UTF-8''name%20here.mp4
        Regex("""filename\*\s*=\s*[^']*'[^']*'([^;]+)""", RegexOption.IGNORE_CASE)
            .find(header)?.let { match ->
                val decoded = try {
                    URLDecoder.decode(match.groupValues[1].trim().trim('"'), "UTF-8")
                } catch (e: Exception) {
                    match.groupValues[1].trim().trim('"')
                }
                if (decoded.isNotBlank()) return sanitize(decoded)
            }
        Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
            .find(header)?.let { match ->
                val name = match.groupValues[1].trim()
                if (name.isNotBlank()) return sanitize(name)
            }
        return null
    }

    /**
     * Returns a name that does not collide with [existing] (case-insensitive,
     * like most phone filesystems), using "name (1).ext", "name (2).ext", ...
     */
    fun unique(name: String, existing: Collection<String>): String {
        val taken = existing.map { it.lowercase() }.toSet()
        val clean = sanitize(name)
        if (clean.lowercase() !in taken) return clean
        val dot = clean.lastIndexOf('.')
        val base = if (dot > 0) clean.substring(0, dot) else clean
        val ext = if (dot > 0) clean.substring(dot) else ""
        var i = 1
        while (true) {
            val candidate = "$base ($i)$ext"
            if (candidate.lowercase() !in taken) return candidate
            i++
        }
    }
}
