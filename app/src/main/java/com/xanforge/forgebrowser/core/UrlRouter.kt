package com.xanforge.forgebrowser.core

import java.net.URLDecoder

/**
 * Pure URL/scheme routing decisions for WebView navigations.
 *
 * v0.3.2 fix: previously every non-http(s) scheme was blindly fired as
 * ACTION_VIEW and failures were swallowed (return true, no feedback),
 * so tapping "open in app" / app/site options appeared to freeze the
 * browser. intent:// links (X/Facebook/TikTok "open in app" banners)
 * never parsed at all. Now: normal links load in-tab, known external
 * schemes hand off to apps, intent:// carries its browser fallback,
 * unknown schemes are ignored with a user-visible notice.
 */
enum class RouteAction {
    /** Let the WebView load it (http/https/file/content/about). */
    LOAD_IN_WEBVIEW,
    /** Hand off to another app via ACTION_VIEW. */
    EXTERNAL_APP,
    /** intent:// link: parse + launch, else load [RouteDecision.fallbackUrl]. */
    INTENT_WITH_FALLBACK,
    /** Internal forge-retry:// error-page link. */
    RETRY,
    /** Do nothing, no feedback (javascript:, blob:, data: navigations). */
    IGNORE_SILENT,
    /** Do nothing but tell the user why (unknown scheme). */
    IGNORE_WITH_NOTICE,
}

data class RouteDecision(
    val action: RouteAction,
    val fallbackUrl: String? = null,
    val notice: String? = null,
)

object UrlRouter {

    private val WEB_SCHEMES = setOf("http", "https", "file", "content", "about", "ws", "wss")

    /** Schemes with a real app on the other end — safe to hand off. */
    val EXTERNAL_SCHEMES = setOf(
        "tel", "sms", "smsto", "mailto", "geo", "market", "callto", "skype",
        "whatsapp", "tg", "telegram", "signal", "viber", "line", "weixin",
        "spotify", "fb", "fbapi", "instagram", "twitter", "youtube",
        "vnd.youtube", "tiktok", "snssdk1233", "snapchat", "pinterest",
        "linkedin", "zoomus", "msteams", "slack", "discord", "bitcoin",
        "ethereum", "upi", "paytmmp", "phonepe", "gpay", "intent",
    )

    fun schemeOf(url: String): String? {
        val trimmed = url.trim()
        val idx = trimmed.indexOf(':')
        if (idx <= 0) return null
        val scheme = trimmed.substring(0, idx).lowercase()
        // Scheme must be [a-z][a-z0-9+.-]* — "example.com:8080/x" is a host.
        if (!scheme.first().isLetter()) return null
        if (!scheme.all { it.isLetterOrDigit() || it in "+-." }) return null
        if ('.' in scheme && scheme !in EXTERNAL_SCHEMES && scheme !in WEB_SCHEMES) {
            // host:port typed without scheme, e.g. example.com:8080
            return null
        }
        return scheme
    }

    /** File extensions that are downloads, not pages to render. */
    val DOWNLOAD_EXTENSIONS = setOf(
        "apk", "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz",
        "pdf", "epub", "mobi", "doc", "docx", "xls", "xlsx", "ppt",
        "pptx", "odt", "ods", "csv", "exe", "msi", "dmg", "iso",
        "bin", "deb", "rpm", "jar",
    )

    /**
     * True for http(s) links to downloadable files. Forge intercepts
     * these and downloads in-app instead of letting the navigation
     * escape to Chrome/another browser. Playable media (mp4/webm/mp3)
     * is excluded: those should play/detect in-page, and explicit
     * a[download] clicks are intercepted separately.
     */
    fun isDownloadUrl(url: String): Boolean {
        val scheme = schemeOf(url) ?: return false
        if (scheme != "http" && scheme != "https") return false
        val path = url.substringBefore('?').substringBefore('#')
        val ext = path.substringAfterLast('.', "").lowercase()
        return ext in DOWNLOAD_EXTENSIONS
    }

    /** Browser packages a page must never silently hand off to. */
    val BROWSER_PACKAGES = setOf(
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev",
        "org.mozilla.firefox", "org.mozilla.firefox_beta",
        "com.opera.browser", "com.opera.mini.native",
        "com.brave.browser", "com.microsoft.emmx",
        "com.sec.android.app.sbrowser", "com.duckduckgo.mobile.android",
        "com.vivaldi.browser", "com.kiwibrowser.browser",
        "mark.via.gp", "com.yandex.browser", "com.ecosia.android",
        "com.android.browser",
    )

    fun isBrowserPackage(pkg: String?): Boolean =
        pkg != null && pkg.lowercase() in BROWSER_PACKAGES

    /** scheme= named inside an intent:// fragment, if any. */
    fun intentScheme(url: String): String? {
        val fragment = url.substringAfter("#Intent;", "")
        for (part in fragment.split(';')) {
            if (part.startsWith("scheme=")) {
                return part.substringAfter('=').lowercase()
                    .takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    /**
     * Reconstruct the web target of an intent:// link whose inner
     * scheme is http(s): intent://host/path#Intent;scheme=https;...
     * becomes https://host/path. Null for genuine app intents.
     */
    fun intentWebTarget(url: String): String? {
        val scheme = intentScheme(url) ?: return null
        if (scheme != "http" && scheme != "https") return null
        val rest = url.removePrefix("intent://").substringBefore("#Intent;")
        if (rest.isBlank()) return null
        return "$scheme://$rest"
    }

    fun decide(url: String): RouteDecision {
        val scheme = schemeOf(url)
            ?: return RouteDecision(RouteAction.LOAD_IN_WEBVIEW)
        return when {
            scheme in WEB_SCHEMES -> RouteDecision(RouteAction.LOAD_IN_WEBVIEW)
            scheme == "forge-retry" -> RouteDecision(RouteAction.RETRY)
            // A page trying to open Chrome (or any browser) stays in
            // Forge: load/download the web target here instead. Only
            // an explicit user "open in other browser" choice leaves.
            scheme == "intent" && (isBrowserPackage(intentPackage(url)) ||
                (intentPackage(url) == null &&
                    intentWebTarget(url) != null)) -> RouteDecision(
                RouteAction.LOAD_IN_WEBVIEW,
                fallbackUrl = intentWebTarget(url) ?: intentFallbackUrl(url),
            )
            scheme == "intent" -> RouteDecision(
                RouteAction.INTENT_WITH_FALLBACK,
                fallbackUrl = intentFallbackUrl(url),
            )
            scheme == "googlechrome" || scheme == "chrome" ->
                RouteDecision(
                    RouteAction.IGNORE_WITH_NOTICE,
                    notice = "Staying in Forge — that link tried to open Chrome",
                )
            scheme in EXTERNAL_SCHEMES -> RouteDecision(RouteAction.EXTERNAL_APP)
            scheme == "javascript" || scheme == "blob" || scheme == "data" ->
                RouteDecision(RouteAction.IGNORE_SILENT)
            else -> RouteDecision(
                RouteAction.IGNORE_WITH_NOTICE,
                notice = "No app on this phone can open \"$scheme:\" links",
            )
        }
    }

    /**
     * Extract S.browser_fallback_url from an intent:// URI, e.g.
     * intent://x.com/#Intent;scheme=https;package=com.twitter.android;
     * S.browser_fallback_url=https%3A%2F%2Fx.com%2F;end
     * Returns null when absent or not http(s).
     */
    fun intentFallbackUrl(url: String): String? {
        val fragment = url.substringAfter("#Intent;", "")
        if (fragment.isEmpty()) return null
        for (part in fragment.split(';')) {
            if (part.startsWith("S.browser_fallback_url=")) {
                val raw = part.substringAfter('=')
                val decoded = runCatching {
                    URLDecoder.decode(raw, "UTF-8")
                }.getOrDefault(raw)
                return decoded.takeIf {
                    it.startsWith("https://") || it.startsWith("http://")
                }
            }
        }
        return null
    }

    /** Package named in an intent:// URI, if any. */
    fun intentPackage(url: String): String? {
        val fragment = url.substringAfter("#Intent;", "")
        for (part in fragment.split(';')) {
            if (part.startsWith("package=")) {
                return part.substringAfter('=').takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    /**
     * A shortcut/dial URL is safe to load in-tab only when it routes to
     * the WebView; anything else must not crash the click handler.
     */
    fun isLoadableShortcut(url: String): Boolean =
        url.isNotBlank() && decide(url).action == RouteAction.LOAD_IN_WEBVIEW
}
