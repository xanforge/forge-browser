package com.xanforge.forgebrowser.core

/**
 * Pure premium-feature logic (v0.3.7): privacy shield score,
 * data-saver meter, gesture navigation, dynamic theme, download
 * hub stats and the personalized greeting. No Android imports.
 */

/** 0..100 shield score from the user's own protection settings. */
object PrivacyScore {
    data class Result(val score: Int, val grade: String, val tips: List<String>)

    fun compute(s: AppSettingsModel): Result {
        var score = 0
        val tips = mutableListOf<String>()
        if (s.adBlockEnabled) score += 30 else tips += "Turn on the ad & tracker blocker"
        if (s.popupsBlocked) score += 15 else tips += "Block popups"
        if (s.safeBrowsing) score += 20 else tips += "Turn on safe browsing"
        if (s.doNotTrack) score += 10 else tips += "Send Do Not Track"
        if (!s.cookiesEnabled) score += 15 else tips += "Cookies are on (needed for logins)"
        if (s.dataSaver) score += 5
        if (s.blockImages) score += 5
        score = score.coerceIn(0, 100)
        val grade = when {
            score >= 85 -> "Shielded 🛡"
            score >= 65 -> "Strong"
            score >= 45 -> "Fair"
            else -> "Exposed"
        }
        return Result(score, grade, tips)
    }
}

/**
 * Honest data-saver meter: an ESTIMATE from blocked ad/tracker
 * requests (average payload assumption), labelled as an estimate
 * in the UI — never presented as measured traffic.
 */
object DataSaverMeter {
    const val AVG_BLOCKED_BYTES = 48_000L // ~48 KB per ad/tracker payload

    fun estimatedSavedBytes(blockedCount: Long, dataSaverOn: Boolean): Long {
        val base = blockedCount.coerceAtLeast(0L) * AVG_BLOCKED_BYTES
        // Data saver additionally compresses/skips heavy assets;
        // model as +25% on the blocked-payload estimate.
        return if (dataSaverOn) base + base / 4 else base
    }

    fun label(blockedCount: Long, dataSaverOn: Boolean): String =
        "≈${formatBytes(estimatedSavedBytes(blockedCount, dataSaverOn))} saved (est.)"
}

/** Edge-swipe gesture navigation decision (pure, testable). */
object GestureNav {
    enum class Action { NONE, BACK, FORWARD }

    /**
     * [startX]/[endX]/[widthPx] in px, [dyPx] vertical drift.
     * Left-edge swipe right = Back; right-edge swipe left = Forward.
     * Mostly-horizontal, deliberate swipes only.
     */
    fun decide(
        startX: Float, endX: Float, dyPx: Float, widthPx: Int,
        edgePx: Float = 72f, minSwipePx: Float = 180f,
    ): Action {
        if (widthPx <= 0) return Action.NONE
        val dx = endX - startX
        if (kotlin.math.abs(dx) < minSwipePx) return Action.NONE
        if (kotlin.math.abs(dyPx) > kotlin.math.abs(dx) * 0.6f) return Action.NONE
        return when {
            startX <= edgePx && dx > 0 -> Action.BACK
            startX >= widthPx - edgePx && dx < 0 -> Action.FORWARD
            else -> Action.NONE
        }
    }
}

/** Dynamic theme: Auto follows the clock (dark at night). */
object DynamicTheme {
    fun isDarkAtHour(hour: Int): Boolean {
        val h = hour.coerceIn(0, 23)
        return h < 7 || h >= 19
    }

    fun resolve(theme: AppTheme, hour: Int): AppTheme = when (theme) {
        AppTheme.AUTO -> if (isDarkAtHour(hour)) AppTheme.FORGE_DARK else AppTheme.LIGHT
        else -> theme
    }
}

/** Smart download hub summary. */
object DownloadHub {
    data class Stats(
        val active: Int, val completed: Int, val failed: Int,
        val totalBytes: Long, val downloadedBytes: Long,
        val largestFileName: String?,
    ) {
        val summaryLine: String
            get() = "$active active · $completed done · " +
                "${formatBytes(downloadedBytes)} downloaded"
    }

    fun stats(tasks: List<DownloadTask>): Stats = Stats(
        active = tasks.count { it.state.isActive },
        completed = tasks.count { it.state == DownloadState.COMPLETED },
        failed = tasks.count { it.state == DownloadState.FAILED },
        totalBytes = tasks.sumOf { maxOf(it.totalBytes, 0L) },
        downloadedBytes = tasks.sumOf { it.downloadedBytes },
        largestFileName = tasks.maxByOrNull { it.downloadedBytes }
            ?.takeIf { it.downloadedBytes > 0 }?.fileName,
    )
}

object PersonalGreeting {
    fun headline(hour: Int, name: String = "Blxkhearted"): String =
        "${UiDesign.greeting(hour)}, $name 🔥"

    /** One-line smart subtitle from live app state. */
    fun subtitle(
        blockedCount: Long, activeDownloads: Int, readingCount: Int,
    ): String = when {
        activeDownloads > 0 ->
            "⬇ $activeDownloads download${if (activeDownloads == 1) "" else "s"} in progress"
        readingCount > 0 ->
            "📚 $readingCount saved to read offline"
        blockedCount > 0 ->
            "🛡 $blockedCount ads & trackers blocked for you"
        else -> "Browse fast, download anything, stay private"
    }
}

/**
 * On-device extractive summary ("AI summarize", honestly local):
 * scores sentences by keyword frequency + position, returns the
 * best ones in original order. No cloud, no fake AI claims.
 */
object Summarizer {
    private val STOP = setOf(
        "the", "a", "an", "and", "or", "but", "of", "to", "in", "on",
        "for", "with", "is", "are", "was", "were", "it", "this", "that",
        "as", "at", "by", "from", "be", "has", "have", "had", "not",
        "you", "your", "they", "their", "we", "our", "he", "she", "his",
        "her", "will", "would", "can", "could", "than", "then", "so",
    )

    fun sentences(text: String): List<String> =
        text.replace(Regex("\\s+"), " ")
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 40 }

    fun summarize(text: String, maxSentences: Int = 5): List<String> {
        val all = sentences(text)
        if (all.size <= maxSentences) return all
        val freq = mutableMapOf<String, Int>()
        for (s in all) for (w in words(s)) freq[w] = (freq[w] ?: 0) + 1
        val scored = all.mapIndexed { i, s ->
            val ws = words(s)
            val keywordScore = if (ws.isEmpty()) 0.0
                else ws.sumOf { freq[it] ?: 0 }.toDouble() / ws.size
            val positionBonus = when {
                i == 0 -> 2.0; i == 1 -> 1.0
                i >= all.size - 1 -> 0.5; else -> 0.0
            }
            Triple(i, s, keywordScore + positionBonus)
        }
        return scored.sortedByDescending { it.third }
            .take(maxSentences)
            .sortedBy { it.first }
            .map { it.second }
    }

    private fun words(s: String): List<String> =
        s.lowercase().split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 4 && it !in STOP }
}

/** PIN lock: salted SHA-256 hash only, never the PIN itself. */
object PinLock {
    fun hash(pin: String, salt: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verify(pin: String, salt: String, expectedHash: String): Boolean =
        expectedHash.isNotBlank() && hash(pin, salt) == expectedHash

    fun isValidPin(pin: String): Boolean =
        pin.length in 4..8 && pin.all { it.isDigit() }
}

/** Unit converter (offline, exact factors; currency needs a rate). */
object Converter {
    enum class Kind(val label: String) {
        LENGTH("Length"), WEIGHT("Weight"), DATA("Data"), TEMP("Temperature"),
    }

    // Base units: metre, kilogram, megabyte.
    private val LENGTH = mapOf(
        "m" to 1.0, "km" to 1000.0, "cm" to 0.01, "mm" to 0.001,
        "mi" to 1609.344, "ft" to 0.3048, "in" to 0.0254, "yd" to 0.9144,
    )
    private val WEIGHT = mapOf(
        "kg" to 1.0, "g" to 0.001, "lb" to 0.45359237,
        "oz" to 0.028349523125, "t" to 1000.0,
    )
    private val DATA = mapOf(
        "MB" to 1.0, "KB" to 0.001, "GB" to 1000.0, "TB" to 1_000_000.0,
        "MiB" to 1.048576, "GiB" to 1073.741824,
    )

    fun units(kind: Kind): List<String> = when (kind) {
        Kind.LENGTH -> LENGTH.keys.toList()
        Kind.WEIGHT -> WEIGHT.keys.toList()
        Kind.DATA -> DATA.keys.toList()
        Kind.TEMP -> listOf("°C", "°F", "K")
    }

    fun convert(kind: Kind, value: Double, from: String, to: String): Double? {
        if (kind == Kind.TEMP) {
            val celsius = when (from) {
                "°C" -> value; "°F" -> (value - 32) * 5 / 9; "K" -> value - 273.15
                else -> return null
            }
            return when (to) {
                "°C" -> celsius; "°F" -> celsius * 9 / 5 + 32; "K" -> celsius + 273.15
                else -> null
            }
        }
        val table = when (kind) {
            Kind.LENGTH -> LENGTH; Kind.WEIGHT -> WEIGHT; else -> DATA
        }
        val f = table[from] ?: return null
        val t = table[to] ?: return null
        return value * f / t
    }

    /** Currency with a user-supplied rate — no fake live rates. */
    fun currency(amount: Double, ratePerUnit: Double): Double =
        amount * ratePerUnit
}

/** Per-site usage estimate (visits tracked; data/battery estimated). */
object SiteStats {
    const val AVG_PAGE_BYTES = 1_800_000L // ~1.8 MB typical page

    fun estimatedBytes(visits: Int): Long =
        visits.coerceAtLeast(0) * AVG_PAGE_BYTES

    fun encode(counts: Map<String, Int>): String =
        counts.entries.sortedByDescending { it.value }
            .joinToString("\n") { "${it.key}\t${it.value}" }

    fun decode(raw: String): Map<String, Int> =
        raw.lines().mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size == 2) parts[0] to (parts[1].toIntOrNull() ?: 0) else null
        }.toMap()
}
