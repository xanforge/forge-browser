package com.xanforge.forgebrowser.core

/**
 * Pure helpers for the WhatsApp Status Saver, file manager, reader mode
 * and home-page headlines. No Android imports — unit-testable on JVM.
 */

enum class FileKind { VIDEO, AUDIO, IMAGE, DOCUMENT, ARCHIVE, OTHER }

object FileKinds {
    private val VIDEO = setOf("mp4", "webm", "mkv", "mov", "m4v", "3gp", "ts", "avi")
    private val AUDIO = setOf("mp3", "m4a", "ogg", "opus", "wav", "aac", "flac")
    private val IMAGE = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic")
    private val DOC = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md")
    private val ARCHIVE = setOf("zip", "rar", "7z", "tar", "gz", "apk")

    fun extensionOf(name: String): String =
        name.substringAfterLast('.', "").lowercase().substringBefore('?')

    fun kindOf(name: String, mimeType: String? = null): FileKind {
        val mime = mimeType?.lowercase().orEmpty()
        when {
            mime.startsWith("video/") -> return FileKind.VIDEO
            mime.startsWith("audio/") -> return FileKind.AUDIO
            mime.startsWith("image/") -> return FileKind.IMAGE
        }
        return when (extensionOf(name)) {
            in VIDEO -> FileKind.VIDEO
            in AUDIO -> FileKind.AUDIO
            in IMAGE -> FileKind.IMAGE
            in DOC -> FileKind.DOCUMENT
            in ARCHIVE -> FileKind.ARCHIVE
            else -> FileKind.OTHER
        }
    }

    fun iconFor(kind: FileKind): String = when (kind) {
        FileKind.VIDEO -> "🎬"
        FileKind.AUDIO -> "🎵"
        FileKind.IMAGE -> "🖼"
        FileKind.DOCUMENT -> "📄"
        FileKind.ARCHIVE -> "📦"
        FileKind.OTHER -> "📁"
    }

    fun mimeFor(name: String): String = when (extensionOf(name)) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "3gp" -> "video/3gpp"
        "ts" -> "video/mp2t"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "ogg", "opus" -> "audio/ogg"
        "wav" -> "audio/wav"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        "apk" -> "application/vnd.android.package-archive"
        "txt", "md" -> "text/plain"
        else -> "*/*"
    }
}

data class StatusItem(
    val name: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val kind: FileKind,
)

object StatusFiles {
    /**
     * WhatsApp stores viewed statuses in a hidden ".Statuses" folder.
     * Only real media files count; nomedia markers and partials are out.
     */
    fun isStatusMedia(name: String, sizeBytes: Long): Boolean {
        if (name.startsWith(".")) return false
        if (sizeBytes <= 0L) return false
        val kind = FileKinds.kindOf(name)
        return kind == FileKind.IMAGE || kind == FileKind.VIDEO
    }

    fun filterAndSort(items: List<StatusItem>): List<StatusItem> =
        items.filter { isStatusMedia(it.name, it.sizeBytes) }
            .sortedByDescending { it.modifiedMs }

    /** Guidance shown before the user picks the folder with SAF. */
    val PICKER_GUIDANCE: String =
        "Pick the WhatsApp statuses folder:\n\n" +
            "WhatsApp: Android/media/com.whatsapp/WhatsApp/Media/.Statuses\n\n" +
            "WhatsApp Business: Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses\n\n" +
            "Older phones: WhatsApp/Media/.Statuses\n\n" +
            "Only statuses you have already viewed appear there. " +
            "Forge only reads the folder you pick — no broad storage access."
}

enum class FileSort { NEWEST, OLDEST, NAME, SIZE }

data class FileEntry(
    val name: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val isDirectory: Boolean = false,
) {
    val kind: FileKind get() = FileKinds.kindOf(name)
}

object FileSorting {
    fun sort(entries: List<FileEntry>, sort: FileSort): List<FileEntry> {
        val dirsFirst = entries.sortedWith(compareByDescending<FileEntry> { it.isDirectory })
        return when (sort) {
            FileSort.NEWEST -> dirsFirst.sortedWith(
                compareByDescending<FileEntry> { it.isDirectory }
                    .thenByDescending { it.modifiedMs },
            )
            FileSort.OLDEST -> dirsFirst.sortedWith(
                compareByDescending<FileEntry> { it.isDirectory }
                    .thenBy { it.modifiedMs },
            )
            FileSort.NAME -> dirsFirst.sortedWith(
                compareByDescending<FileEntry> { it.isDirectory }
                    .thenBy { it.name.lowercase() },
            )
            FileSort.SIZE -> dirsFirst.sortedWith(
                compareByDescending<FileEntry> { it.isDirectory }
                    .thenByDescending { it.sizeBytes },
            )
        }
    }
}

object ReaderText {
    /** Collapse the raw text the reader JS returns into clean paragraphs. */
    fun clean(raw: String): String =
        raw.replace("\r", "")
            .lines()
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.length >= 2 }
            .joinToString("\n\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()

    fun wordCount(text: String): Int =
        text.split(Regex("\\s+")).count { it.isNotBlank() }

    fun readingMinutes(text: String): Int =
        maxOf(1, (wordCount(text) + 199) / 200)

    /** JS that extracts the main article text (Titanium-style reader). */
    val EXTRACT_JS: String = """
        (function() {
          try {
            var clone = document.body.cloneNode(true);
            clone.querySelectorAll('script,style,nav,header,footer,aside,form,iframe,noscript,button,svg')
              .forEach(function(el) { el.remove(); });
            var best = null, bestLen = 0;
            clone.querySelectorAll('article,main,[role="main"],section,div').forEach(function(el) {
              var t = (el.innerText || '').trim();
              if (t.length > bestLen) { bestLen = t.length; best = el; }
            });
            var text = best && bestLen > 400 ? best.innerText : clone.innerText;
            return (document.title || '') + '\n@@FORGE@@\n' + (text || '');
          } catch (e) { return ''; }
        })()
    """.trimIndent()
}

data class Headline(val title: String, val link: String)

object RssParser {
    private val ITEM = Regex("(?is)<item[^>]*>(.*?)</item>")
    private val TITLE = Regex("(?is)<title>(.*?)</title>")
    private val LINK = Regex("(?is)<link>(.*?)</link>")
    private val CDATA = Regex("(?is)<!\\[CDATA\\[(.*?)]]>")

    private fun clean(s: String): String {
        var out = CDATA.replace(s) { it.groupValues[1] }
        out = out.replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        return out.trim()
    }

    fun parse(xml: String, limit: Int = 10): List<Headline> =
        ITEM.findAll(xml).mapNotNull { item ->
            val body = item.groupValues[1]
            val title = TITLE.find(body)?.groupValues?.get(1)?.let { clean(it) }
            val link = LINK.find(body)?.groupValues?.get(1)?.let { clean(it) }
            if (title.isNullOrBlank() || link.isNullOrBlank()) null
            else Headline(title, link)
        }.take(limit).toList()

    /** Public feeds for the home page; failure just hides the section. */
    val FEEDS: List<Pair<String, String>> = listOf(
        "BBC News" to "https://feeds.bbci.co.uk/news/rss.xml",
        "Al Jazeera" to "https://www.aljazeera.com/xml/rss/all.xml",
    )
}
