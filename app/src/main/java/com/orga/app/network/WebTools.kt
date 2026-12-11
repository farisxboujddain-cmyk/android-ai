package com.orga.app.network

import java.net.URLDecoder

data class SearchResult(val title: String, val url: String, val snippet: String)

/** Decodes the handful of HTML entities found in search results/pages. Pure — unit-tested. */
internal fun decodeHtmlEntities(text: String): String = text
    .replace("&#39;", "'")
    .replace("&apos;", "'")
    .replace("&quot;", "\"")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&nbsp;", " ")
    .replace("&amp;", "&")

/** Strips scripts/styles/tags and collapses whitespace. Pure — unit-tested. */
internal fun stripHtml(html: String): String {
    val withoutScripts = Regex("(?is)<(script|style).*?</\\1>").replace(html, " ")
    val withSpaces = Regex("(?s)<[^>]+>").replace(withoutScripts, " ")
    return decodeHtmlEntities(withSpaces).replace(Regex("\\s+"), " ").trim()
}

/** Page text extracted from HTML, truncated. Pure — unit-tested. */
internal fun htmlToText(html: String, maxChars: Int = 6000): String =
    stripHtml(html).take(maxChars.coerceAtLeast(0))

private val anchorRegex = Regex("""<a\b([^>]*)>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val hrefRegex = Regex("""href\s*=\s*"([^"]+)"|href\s*=\s*'([^']+)'""", RegexOption.IGNORE_CASE)

private fun cleanResultUrl(href: String): String {
    val decodedAnchor = decodeHtmlEntities(href.trim())
    val uddg = Regex("""[?&]uddg=([^&]+)""").find(decodedAnchor)
    val url = if (uddg != null) {
        runCatching { URLDecoder.decode(uddg.groupValues[1], "UTF-8") }.getOrDefault(decodedAnchor)
    } else {
        decodedAnchor
    }
    return when {
        url.startsWith("//") -> "https:$url"
        url.startsWith("/") -> "https://duckduckgo.com$url"
        else -> url
    }
}

/** Parses DuckDuckGo HTML results (titles, links, snippets). Pure — unit-tested. */
internal fun parseDdgResults(html: String, limit: Int = 5): List<SearchResult> {
    val anchors = anchorRegex.findAll(html).toList()
    fun attrs(match: MatchResult) = match.groupValues[1]
    fun inner(match: MatchResult) = match.groupValues[2]
    fun classOf(match: MatchResult): String =
        Regex("""class\s*=\s*"([^"]*)"|class\s*=\s*'([^']*)'""", RegexOption.IGNORE_CASE)
            .find(attrs(match))?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } } ?: ""

    val titles = anchors.filter { classOf(it).contains("result__a") }
    val snippets = anchors.filter { classOf(it).contains("result__snippet") }
    return titles.take(limit).mapIndexed { index, match ->
        val href = hrefRegex.find(attrs(match))?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } } ?: ""
        SearchResult(
            title = stripHtml(inner(match)),
            url = cleanResultUrl(href),
            snippet = snippets.getOrNull(index)?.let { stripHtml(inner(it)) } ?: ""
        )
    }.filter { it.title.isNotBlank() && it.url.isNotBlank() }
}

/** Numbered source block injected into the model context for citations. Pure — unit-tested. */
internal fun buildWebContext(results: List<SearchResult>): String =
    results.mapIndexed { index, r ->
        "[${index + 1}] ${r.title} — ${r.url}\n${r.snippet.take(400)}"
    }.joinToString("\n\n")

/** Converts a github.com blob page URL to its raw.githubusercontent.com URL. Pure — unit-tested. */
internal fun toRawGitHubUrl(url: String): String? {
    val trimmed = url.trim()
    if (trimmed.startsWith("https://raw.githubusercontent.com/")) return trimmed
    val match = Regex("""^https?://github\.com/([^/]+)/([^/]+)/blob/(.+)$""").find(trimmed) ?: return null
    return "https://raw.githubusercontent.com/${match.groupValues[1]}/${match.groupValues[2]}/${match.groupValues[3]}"
}

/** Normalizes the Linux-bridge base URL to its `/run` endpoint. Pure — unit-tested. */
internal fun normalizeLinuxEndpoint(baseUrl: String): String {
    val base = baseUrl.trim().trimEnd('/')
    return if (base.endsWith("/run")) base else "$base/run"
}
