package com.thingsenz.activbrowser.core.data

import java.net.URLEncoder

private val HAS_WEB_SCHEME = Regex("^https?://", RegexOption.IGNORE_CASE)

// Browsers treat "\" like "/", so "https://evil.com\@bank.com" goes to evil.com.
// Excluding both from the "user@" part keeps our idea of the host the same as theirs.
private val HOST = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*://(?:[^/\\?#@]*@)*(\[[^]]+]|[^/\\:?#@]+)""")
private val LOOKS_LIKE_HOST = Regex("""^(localhost|\d{1,3}(\.\d{1,3}){3}|([\p{L}\p{N}-]+\.)+\p{L}{2,})(:\d+)?([/?#].*)?$""")
private val LOCAL_HOST = Regex("""^(localhost|.*\.local|127\..*|10\..*|192\.168\..*|172\.(1[6-9]|2\d|3[01])\..*|\[::1])$""")

fun hostOf(url: String?): String? =
    url?.let { HOST.find(it)?.groupValues?.get(1)?.lowercase()?.trimEnd('.') }

fun isWebURL(url: String): Boolean = HAS_WEB_SCHEME.containsMatchIn(url)

fun isSecure(url: String): Boolean = url.startsWith("https://", ignoreCase = true)

fun isLocalHost(host: String): Boolean = LOCAL_HOST.matches(host)

fun displayHost(url: String): String = hostOf(url)?.removePrefix("www.") ?: url

fun resolveInput(text: String, search: SearchEngine): String {
    val input = text.trim()
    return when {
        isWebURL(input) && ' ' !in input -> input
        LOOKS_LIKE_HOST.matches(input) -> {
            val scheme = if(isLocalHost(input.takeWhile { it !in ":/?#" })) "http" else "https"
            "$scheme://$input"
        }
        else -> search.queryUrl + URLEncoder.encode(input, "UTF-8")
    }
}

fun upgradeToHttps(url: String, allowedInsecure: Set<String>): String {
    if (!url.startsWith("http://",ignoreCase = true)) return url
    val host = hostOf(url) ?: return url
    if (isLocalHost(host) || host in allowedInsecure) return url
    return "https://"+url.substring("http://".length)
}