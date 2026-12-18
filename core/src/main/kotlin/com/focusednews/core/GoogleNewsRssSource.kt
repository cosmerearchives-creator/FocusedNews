package com.focusednews.core

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.w3c.dom.Element
import java.io.StringReader
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

/**
 * Google News search RSS feed: keyword search across thousands of publishers, no API key.
 * Supports the same syntax as the app: "exact phrase", OR, and -exclude.
 */
class GoogleNewsRssSource(
    private val http: OkHttpClient = defaultHttpClient(),
    private val baseUrl: HttpUrl = "https://news.google.com/rss/search".toHttpUrl(),
    /** Only articles from the last N days. */
    private val withinDays: Int = 30,
    private val language: String = "en-US",
    private val country: String = "US",
) : NewsSource {
    override val name = "Google News"

    override suspend fun search(query: SearchQuery, limit: Int): List<Article> {
        if (query.isEmpty) return emptyList()
        val url = baseUrl.newBuilder()
            .addQueryParameter("q", toGoogleQuery(query))
            .addQueryParameter("hl", language)
            .addQueryParameter("gl", country)
            .addQueryParameter("ceid", "$country:${language.substringBefore('-')}")
            .build()
        val body = http.getText(url, name)
        return parse(body).take(limit)
    }

    fun toGoogleQuery(query: SearchQuery): String {
        val parts = query.required.map { group ->
            val terms = group.map { it.quotedIfPhrase() }
            if (terms.size == 1) terms[0] else terms.joinToString(" OR ", "(", ")")
        } + query.excluded.map { "-" + it.quotedIfPhrase() }
        return parts.joinToString(" ") + " when:${withinDays}d"
    }

    internal fun parse(xml: String): List<Article> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            isExpandEntityReferences = false
        }
        val doc = try {
            factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        } catch (e: Exception) {
            throw NewsSourceException("Google News returned an unreadable feed", e)
        }
        val items = doc.getElementsByTagName("item")
        return (0 until items.length).mapNotNull { i ->
            val item = items.item(i) as Element
            val link = item.text("link") ?: return@mapNotNull null
            val publisher = item.text("source")
            var title = item.text("title").orEmpty()
            // Google appends " - Publisher" to every headline.
            if (publisher != null && title.endsWith(" - $publisher")) title = title.removeSuffix(" - $publisher")
            val sourceUrl = (item.getElementsByTagName("source").item(0) as? Element)?.getAttribute("url")
            Article(
                title = title.trim(),
                url = link,
                source = publisher ?: sourceUrl.orEmpty(),
                publishedAt = item.text("pubDate")?.let(::parseRfc1123),
                provider = name,
            )
        }
    }

    private fun Element.text(tag: String): String? =
        getElementsByTagName(tag).item(0)?.textContent?.trim()?.takeIf { it.isNotEmpty() }

    private fun parseRfc1123(value: String): Instant? =
        runCatching { ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant() }.getOrNull()
}
