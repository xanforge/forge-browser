package com.xanforge.forgebrowser.core

/**
 * Chrome-parity pure logic (v0.3): omnibox suggestions, deceptive-URL
 * heuristics, per-site settings, reading list, recently-closed tabs,
 * clear-data ranges and download scheduling. No Android imports, so all
 * of it is unit-testable. The Android shell wires these to real UI.
 */

// ---------- Omnibox suggestions ----------

enum class SuggestionKind { HISTORY, BOOKMARK, DIAL, SEARCH }

data class Suggestion(val text: String, val url: String, val kind: SuggestionKind)

/**
 * Rank local suggestions the way Chrome's omnibox does, roughly:
 * bookmarks/dials first, then history, exact host prefix beats title
 * match, recent beats old. The final row is always a web search for
 * the typed text (unless it already resolves to a domain).
 */
object Omnibox {
    fun suggestions(
        query: String,
        history: List<HistoryEntry>,
        bookmarks: List<Bookmark>,
        dials: List<SpeedDial>,
        settings: AppSettingsModel,
        limit: Int = 8,
    ): List<Suggestion> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        data class Scored(val s: Suggestion, val score: Int)
        val scored = mutableListOf<Scored>()
        fun add(url: String, title: String, kind: SuggestionKind, base: Int, recency: Long) {
            val host = AdBlock.hostOf(url)
            val titleL = title.lowercase()
            val urlL = url.lowercase()
            val match = when {
                host == q || host.removePrefix("www.") == q -> 100
                host.startsWith(q) -> 80
                titleL.startsWith(q) -> 60
                q in host -> 50
                q in titleL -> 40
                q in urlL -> 20
                else -> return
            }
            // Recency tiebreak, capped so it never beats a better match.
            val ageDays = ((System.currentTimeMillis() - recency) / 86_400_000L)
                .coerceIn(0, 30)
            scored += Scored(
                Suggestion(title.ifBlank { url }, url, kind),
                base + match + (30 - ageDays).toInt(),
            )
        }
        bookmarks.forEach { add(it.url, it.title, SuggestionKind.BOOKMARK, 300, it.addedAtMs) }
        dials.forEach { add(it.url, it.title, SuggestionKind.DIAL, 280, 0L) }
        history.forEach { add(it.url, it.title, SuggestionKind.HISTORY, 200, it.visitedAtMs) }
        val local = scored.sortedByDescending { it.score }
            .distinctBy { it.s.url }
            .take(limit - 1)
            .map { it.s }
        val resolved = settings.resolveInput(query)
        val searchRow = if (resolved == settings.searchUrlFor(query.trim())) {
            Suggestion("Search ${settings.searchEngine.label} for \"$query\"", resolved, SuggestionKind.SEARCH)
        } else {
            Suggestion("Go to $resolved", resolved, SuggestionKind.SEARCH)
        }
        return (local + searchRow).distinctBy { it.url }.take(limit)
    }

    /** DuckDuckGo / Google autocomplete endpoints (plain JSON arrays). */
    fun suggestUrl(engine: SearchEngine, query: String): String? {
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        return when (engine) {
            SearchEngine.DUCKDUCKGO -> "https://duckduckgo.com/ac/?q=$q&type=list"
            SearchEngine.GOOGLE -> "https://suggestqueries.google.com/complete/search?client=firefox&q=$q"
            SearchEngine.BING -> "https://api.bing.com/osjson.aspx?query=$q"
            SearchEngine.BRAVE -> "https://search.brave.com/api/suggest?q=$q"
            SearchEngine.YANDEX -> null
        }
    }

    /** Parse ["query",["s1","s2"]] (DDG/Google/Bing) or Brave's shape. */
    fun parseRemoteSuggestions(json: String): List<String> {
        val out = mutableListOf<String>()
        // Tiny tolerant parser: collect quoted strings after the first array.
        val strings = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(json)
            .map { it.groupValues[1].replace("\\\"", "\"").replace("\\/", "/") }
            .toList()
        // First string is the query echo in DDG/Google/Bing format.
        val rest = if (strings.size > 1) strings.drop(1) else strings
        for (s in rest) {
            if (s.isNotBlank() && s !in out && !s.startsWith("http")) out += s
            if (out.size >= 5) break
        }
        return out
    }
}

// ---------- Safe-browsing style URL heuristics ----------

enum class UrlRisk { NONE, SUSPICIOUS, DANGEROUS }

data class UrlVerdict(val risk: UrlRisk, val reasons: List<String>)

/**
 * Local, offline deceptive-URL checks. This is NOT Google Safe
 * Browsing (that needs Google's API/account) — it catches the classic
 * tricks: @-in-URL, punycode lookalikes, raw-IP hosts, brand names on
 * wrong domains, credential-harvest wording, and a small bundled set
 * of known-bad host patterns. Honest labelling in the UI.
 */
object UrlSafety {
    private val BRANDS = mapOf(
        "google" to setOf("google.com", "google.com.ng", "gmail.com", "youtube.com", "gstatic.com", "googleapis.com"),
        "facebook" to setOf("facebook.com", "fb.com", "meta.com", "instagram.com"),
        "instagram" to setOf("instagram.com", "facebook.com"),
        "whatsapp" to setOf("whatsapp.com", "whatsapp.net"),
        "paypal" to setOf("paypal.com"),
        "apple" to setOf("apple.com", "icloud.com"),
        "microsoft" to setOf("microsoft.com", "live.com", "outlook.com", "office.com"),
        "amazon" to setOf("amazon.com", "amazon.co.uk"),
        "netflix" to setOf("netflix.com"),
        "binance" to setOf("binance.com"),
        "opay" to setOf("opayweb.com", "opay.com"),
        "palmpay" to setOf("palmpay.com"),
        "gtbank" to setOf("gtbank.com", "gtworld.com"),
        "firstbank" to setOf("firstbanknigeria.com"),
        "accessbank" to setOf("accessbankplc.com"),
    )
    private val HARVEST_WORDS = listOf(
        "verify-your-account", "account-verify", "secure-login", "login-verify",
        "confirm-password", "wallet-connect", "claim-airdrop", "free-giveaway",
        "update-billing", "suspended-account", "unlock-account",
    )
    private val KNOWN_BAD_SUFFIXES = listOf(
        ".xyz/login", ".top/login", ".click/verify",
    )

    fun assess(url: String): UrlVerdict {
        val reasons = mutableListOf<String>()
        var risk = UrlRisk.NONE
        fun flag(r: UrlRisk, why: String) {
            reasons += why
            if (r.ordinal > risk.ordinal) risk = r
        }
        val lower = url.trim().lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return UrlVerdict(UrlRisk.NONE, emptyList())
        }
        val authority = lower.substringAfter("://").substringBefore('/').substringBefore('?')
        val host = AdBlock.hostOf(url)
        if (lower.startsWith("http://")) {
            flag(UrlRisk.SUSPICIOUS, "Not encrypted (http) — don't enter passwords or card details")
        }
        if ('@' in authority) {
            flag(UrlRisk.DANGEROUS, "URL hides the real site behind an '@' trick")
        }
        if (host.startsWith("xn--") || ".xn--" in host) {
            flag(UrlRisk.SUSPICIOUS, "Punycode domain — may imitate a well-known site's name")
        }
        if (Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(host)) {
            flag(UrlRisk.SUSPICIOUS, "Raw IP address instead of a domain name")
        }
        if (host.count { it == '-' } >= 3) {
            flag(UrlRisk.SUSPICIOUS, "Many hyphens in the domain — common in phishing sites")
        }
        for ((brand, legit) in BRANDS) {
            if (brand in host && legit.none { host == it || host.endsWith(".$it") }) {
                flag(UrlRisk.DANGEROUS, "Mentions \"$brand\" but is not a $brand domain")
            }
        }
        for (word in HARVEST_WORDS) {
            if (word in lower) flag(UrlRisk.SUSPICIOUS, "Credential-harvest wording in the URL (\"$word\")")
        }
        for (suffix in KNOWN_BAD_SUFFIXES) {
            if (suffix in lower) flag(UrlRisk.SUSPICIOUS, "URL pattern commonly used by phishing kits")
        }
        return UrlVerdict(risk, reasons.distinct())
    }

    fun lockIcon(url: String): String = when {
        url == AppSettingsModel.HOME_URL -> "🔥"
        assess(url).risk == UrlRisk.DANGEROUS -> "⛔"
        url.startsWith("https://") -> "🔒"
        url.startsWith("http://") -> "⚠"
        else -> "🔍"
    }
}

// ---------- Per-site settings ----------

/** Null = inherit the global setting. */
data class SiteSettings(
    val host: String,
    val javaScript: Boolean? = null,
    val cookies: Boolean? = null,
    val images: Boolean? = null,
    val popups: Boolean? = null,
    val desktop: Boolean? = null,
) {
    val isDefault: Boolean
        get() = javaScript == null && cookies == null && images == null &&
            popups == null && desktop == null
}

object SiteSettingsRules {
    fun forHost(all: List<SiteSettings>, host: String): SiteSettings {
        val h = host.lowercase().removePrefix("www.")
        return all.firstOrNull { it.host == h } ?: SiteSettings(h)
    }

    fun upsert(all: List<SiteSettings>, item: SiteSettings): List<SiteSettings> {
        val rest = all.filterNot { it.host == item.host }
        return if (item.isDefault) rest else rest + item
    }

    fun encode(all: List<SiteSettings>): String = all.joinToString("\n") { s ->
        fun b(v: Boolean?) = when (v) { true -> "1"; false -> "0"; null -> "-" }
        listOf(s.host, b(s.javaScript), b(s.cookies), b(s.images), b(s.popups), b(s.desktop))
            .joinToString("\t")
    }

    fun decode(text: String): List<SiteSettings> = text.lines().mapNotNull { line ->
        val p = line.split('\t')
        if (p.size < 6 || p[0].isBlank()) null else SiteSettings(
            host = p[0],
            javaScript = p[1].toTri(), cookies = p[2].toTri(), images = p[3].toTri(),
            popups = p[4].toTri(), desktop = p[5].toTri(),
        )
    }

    private fun String.toTri(): Boolean? = when (this) { "1" -> true; "0" -> false; else -> null }
}

// ---------- Reading list ----------

data class ReadingItem(val url: String, val title: String, val addedAtMs: Long, val read: Boolean = false)

object ReadingListRules {
    fun add(items: List<ReadingItem>, url: String, title: String, nowMs: Long): List<ReadingItem> {
        if (url.isBlank() || url == AppSettingsModel.HOME_URL) return items
        if (items.any { it.url == url }) return items
        return listOf(ReadingItem(url, title.ifBlank { url }, nowMs)) + items
    }

    fun markRead(items: List<ReadingItem>, url: String): List<ReadingItem> =
        items.map { if (it.url == url) it.copy(read = true) else it }

    fun remove(items: List<ReadingItem>, url: String): List<ReadingItem> =
        items.filterNot { it.url == url }

    fun encode(items: List<ReadingItem>): String =
        items.joinToString("\n") {
            "${StoreCodec.escape(it.url)}\t${StoreCodec.escape(it.title)}\t${it.addedAtMs}\t${if (it.read) 1 else 0}"
        }

    fun decode(text: String): List<ReadingItem> = text.lines().mapNotNull { line ->
        val p = line.split('\t')
        if (p.size < 3 || p[0].isBlank()) null else ReadingItem(
            StoreCodec.unescape(p[0]), StoreCodec.unescape(p[1]),
            p[2].toLongOrNull() ?: 0L, p.getOrNull(3) == "1",
        )
    }
}

// ---------- Recently closed tabs / groups ----------

data class ClosedTab(val url: String, val title: String, val closedAtMs: Long)

object ClosedTabRules {
    const val MAX = 15
    fun push(stack: List<ClosedTab>, tab: ClosedTab): List<ClosedTab> {
        if (tab.url == AppSettingsModel.HOME_URL || tab.url.isBlank()) return stack
        return (listOf(tab) + stack.filterNot { it.url == tab.url }).take(MAX)
    }
}

// ---------- Clear browsing data ranges ----------

enum class ClearRange(val label: String, val windowMs: Long?) {
    LAST_HOUR("Last hour", 3_600_000L),
    LAST_DAY("Last 24 hours", 86_400_000L),
    ALL_TIME("All time", null),
}

/** One tickable category in the Clear browsing data picker. */
enum class ClearCategory(val label: String, val description: String, val defaultChecked: Boolean) {
    HISTORY("Browsing history", "Pages you visited", true),
    COOKIES("Cookies & site data", "Signs you out of most sites", true),
    CACHE("Cached images & files", "Frees space; pages reload slower once", true),
    DOWNLOADS("Download history", "List only — downloaded files stay on your phone", false),
    BOOKMARKS("Bookmarks", "Saved favourite pages", false),
    READING_LIST("Reading list & saved pages", "Save-for-later items and offline pages", false),
    SITE_SETTINGS("Site settings", "Per-site JavaScript/cookie/desktop choices", false),
    SEARCH_SUGGESTIONS("Search & address suggestions", "Clears with history", false),
}

object ClearDataRules {
    /** Categories ticked by default: the safe, expected three. */
    fun defaultSelection(): Set<ClearCategory> =
        ClearCategory.entries.filter { it.defaultChecked }.toSet()

    /** Human summary of exactly what will be cleared; empty = nothing. */
    fun summary(selected: Set<ClearCategory>, range: ClearRange): String {
        if (selected.isEmpty()) return "Nothing selected"
        val names = ClearCategory.entries.filter { it in selected }
            .joinToString(", ") { it.label.lowercase() }
        return "Clear $names (${range.label.lowercase()})"
    }

    /** History entries surviving a clear of [range] at [nowMs]. */
    fun historyAfterClear(
        entries: List<HistoryEntry>,
        range: ClearRange,
        nowMs: Long,
    ): List<HistoryEntry> {
        val window = range.windowMs ?: return emptyList()
        return entries.filter { nowMs - it.visitedAtMs > window }
    }
}

// ---------- Download scheduling ----------

enum class DownloadWhen(val label: String) {
    NOW("Download now"),
    WIFI_ONLY("Later, on Wi-Fi"),
}

/** True when a scheduled download may start on this network. */
fun downloadMayStart(when_: DownloadWhen, network: NetworkType, wifiOnlyGlobal: Boolean): Boolean =
    when (network) {
        NetworkType.NONE -> false
        NetworkType.WIFI -> true
        NetworkType.MOBILE -> when_ == DownloadWhen.NOW && !wifiOnlyGlobal
    }
