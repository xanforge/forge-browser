package com.xanforge.forgebrowser.core

/**
 * Minimal HLS (.m3u8) playlist parsing for openly served, unencrypted
 * streams. Encrypted playlists (EXT-X-KEY with a real method) are
 * reported as such and never decrypted — that is DRM territory and out
 * of scope by design.
 */
object HlsPlaylist {

    data class Variant(
        val url: String,
        val bandwidth: Long = 0L,
        val resolution: String? = null,
    )

    data class Parsed(
        val isMaster: Boolean,
        val variants: List<Variant> = emptyList(),
        /** Media segment URLs in order (media playlists only). */
        val segments: List<String> = emptyList(),
        /** True when segments are encrypted (METHOD != NONE). */
        val encrypted: Boolean = false,
        /** True when the playlist is a finished VOD (#EXT-X-ENDLIST). */
        val ended: Boolean = false,
    )

    fun parse(text: String, playlistUrl: String): Parsed {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val encrypted = lines.any { line ->
            line.startsWith("#EXT-X-KEY") &&
                !line.contains("METHOD=NONE", ignoreCase = true)
        }
        val ended = lines.any { it.startsWith("#EXT-X-ENDLIST") }

        val variants = mutableListOf<Variant>()
        val segments = mutableListOf<String>()
        var pendingVariant: Variant? = null

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-STREAM-INF") -> {
                    val bandwidth = Regex("""BANDWIDTH=(\d+)""")
                        .find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val resolution = Regex("""RESOLUTION=([0-9x]+)""")
                        .find(line)?.groupValues?.get(1)
                    pendingVariant = Variant(url = "", bandwidth = bandwidth, resolution = resolution)
                }
                line.startsWith("#") -> Unit // other tags: durations, keys, etc.
                else -> {
                    val resolved = MediaSniffer.resolve(line, playlistUrl)
                    val variant = pendingVariant
                    if (variant != null) {
                        variants += variant.copy(url = resolved)
                        pendingVariant = null
                    } else {
                        segments += resolved
                    }
                }
            }
        }
        return Parsed(
            isMaster = variants.isNotEmpty(),
            variants = variants,
            segments = segments,
            encrypted = encrypted,
            ended = ended,
        )
    }

    /** Highest-bandwidth variant, or null for a media playlist. */
    fun bestVariant(parsed: Parsed): Variant? =
        parsed.variants.maxByOrNull { it.bandwidth }
}
