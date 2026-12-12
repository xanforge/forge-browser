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
        "Forge will open the picker right at the statuses folder — " +
            "just tap \u201CUse this folder\u201D, then Allow.\n\n" +
            "Only statuses you have already viewed appear there. " +
            "Forge only reads that one folder — no broad storage access."
}

/**
 * Auto-locate candidates for the hidden WhatsApp ".Statuses" folder,
 * most-likely first. Relative to the primary shared-storage root.
 * Pure strings so the ordering / doc-id rules are JVM-testable.
 */
object StatusPaths {
    data class Candidate(val label: String, val relativePath: String)

    val CANDIDATES: List<Candidate> = listOf(
        Candidate("WhatsApp",
            "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"),
        Candidate("WhatsApp Business",
            "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"),
        Candidate("WhatsApp (older phones)", "WhatsApp/Media/.Statuses"),
        Candidate("WhatsApp Business (older phones)",
            "WhatsApp Business/Media/.Statuses"),
        Candidate("GBWhatsApp",
            "Android/media/com.gbwhatsapp/GBWhatsApp/Media/.Statuses"),
        Candidate("GBWhatsApp (older phones)", "GBWhatsApp/Media/.Statuses"),
    )

    /** ExternalStorageProvider document id for a relative path. */
    fun documentId(relativePath: String): String =
        "primary:" + relativePath.trim('/')

    /** True when a picked folder is (or ends in) a .Statuses folder. */
    fun isStatusesFolder(nameOrPath: String): Boolean {
        val clean = nameOrPath.trim().trimEnd('/').lowercase()
        return clean == ".statuses" || clean.endsWith("/.statuses") ||
            clean.endsWith(":.statuses") || clean.endsWith("%2f.statuses")
    }

    /**
     * If the user picked a parent (WhatsApp / Media / Android …),
     * the child names to descend into while hunting .Statuses.
     * Depth is capped by the caller; names are case-insensitive.
     */
    val DESCEND_NAMES = setOf(
        ".statuses", "media", "whatsapp", "whatsapp business",
        "gbwhatsapp", "com.whatsapp", "com.whatsapp.w4b",
        "com.gbwhatsapp", "android",
    )

    fun shouldDescend(folderName: String): Boolean =
        folderName.trim().lowercase() in DESCEND_NAMES

    /** Label for a found path, for the "Found: WhatsApp" chip. */
    fun labelFor(relativePath: String): String =
        CANDIDATES.firstOrNull {
            relativePath.replace("\\", "/").endsWith(it.relativePath)
        }?.label ?: "WhatsApp"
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

// ---------- Phone file-manager categories + junk clean ----------

enum class FileCategory(val label: String, val icon: String) {
    PHOTOS("Photos", "🖼"),
    VIDEOS("Videos", "🎬"),
    MUSIC("Music", "🎵"),
    DOCUMENTS("Documents", "📄"),
    DOWNLOADS("Downloads", "⬇"),
    APPS("Apps", "📱"),
    ZIPS("Zips", "📦"),
    WHATSAPP("WhatsApp", "💬"),
    INSTAGRAM("Instagram", "📸"),
    OTHER("Other", "📁"),
}

data class ScannedFile(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val mimeType: String? = null,
)

data class CategoryStat(
    val category: FileCategory,
    val count: Int,
    val totalBytes: Long,
)

object FileCategories {
    /** Category for a file by path + type. App folders win over kind,
     *  so WhatsApp/Instagram media counts under its app. */
    fun categoryOf(file: ScannedFile): FileCategory {
        val path = file.path.lowercase()
        val ext = FileKinds.extensionOf(file.name)
        return when {
            "whatsapp" in path || "com.whatsapp" in path -> FileCategory.WHATSAPP
            "instagram" in path || "com.instagram" in path -> FileCategory.INSTAGRAM
            ext == "apk" -> FileCategory.APPS
            ext in setOf("zip", "rar", "7z", "tar", "gz") -> FileCategory.ZIPS
            "/download" in path -> FileCategory.DOWNLOADS
            else -> when (FileKinds.kindOf(file.name, file.mimeType)) {
                FileKind.IMAGE -> FileCategory.PHOTOS
                FileKind.VIDEO -> FileCategory.VIDEOS
                FileKind.AUDIO -> FileCategory.MUSIC
                FileKind.DOCUMENT -> FileCategory.DOCUMENTS
                FileKind.ARCHIVE -> FileCategory.ZIPS
                FileKind.OTHER -> FileCategory.OTHER
            }
        }
    }

    fun stats(files: List<ScannedFile>): List<CategoryStat> =
        FileCategory.entries.map { cat ->
            val inCat = files.filter { categoryOf(it) == cat }
            CategoryStat(cat, inCat.size, inCat.sumOf { it.sizeBytes })
        }

    fun inCategory(files: List<ScannedFile>, cat: FileCategory): List<ScannedFile> =
        files.filter { categoryOf(it) == cat }.sortedByDescending { it.sizeBytes }
}

enum class JunkKind(val label: String, val icon: String) {
    CACHE("App cache (Forge)", "🗂"),
    LARGE_FILES("Large files (50 MB+)", "🐘"),
    LARGE_VIDEOS("Large videos (20 MB+)", "🎬"),
    OLD_DOWNLOADS("Old downloads (90+ days)", "⬇"),
    DUPLICATES("Possible duplicates", "⧉"),
    EMPTY_FOLDERS("Empty / tiny files", "🕳"),
}

object JunkClean {
    const val LARGE_BYTES = 50L * 1024 * 1024
    const val LARGE_VIDEO_BYTES = 20L * 1024 * 1024
    const val OLD_MS = 90L * 24 * 3600 * 1000

    fun candidates(
        files: List<ScannedFile>,
        kind: JunkKind,
        nowMs: Long,
    ): List<ScannedFile> = when (kind) {
        JunkKind.CACHE -> emptyList() // handled via cacheDir size, not scan
        JunkKind.LARGE_FILES ->
            files.filter { it.sizeBytes >= LARGE_BYTES }
                .sortedByDescending { it.sizeBytes }
        JunkKind.LARGE_VIDEOS ->
            files.filter {
                FileKinds.kindOf(it.name, it.mimeType) == FileKind.VIDEO &&
                    it.sizeBytes >= LARGE_VIDEO_BYTES
            }.sortedByDescending { it.sizeBytes }
        JunkKind.OLD_DOWNLOADS ->
            files.filter {
                FileCategories.categoryOf(it) == FileCategory.DOWNLOADS &&
                    nowMs - it.modifiedMs > OLD_MS
            }.sortedBy { it.modifiedMs }
        JunkKind.DUPLICATES -> {
            val byKey = files.groupBy { it.name.lowercase() to it.sizeBytes }
            byKey.values.filter { it.size > 1 }
                .flatMap { it.drop(1) } // keep first copy, offer extras
                .sortedByDescending { it.sizeBytes }
        }
        JunkKind.EMPTY_FOLDERS ->
            files.filter { it.sizeBytes in 1..1024 }
                .sortedBy { it.sizeBytes }
    }

    fun totalBytes(files: List<ScannedFile>): Long = files.sumOf { it.sizeBytes }
}
