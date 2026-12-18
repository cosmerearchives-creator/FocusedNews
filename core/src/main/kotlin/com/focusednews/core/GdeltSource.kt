package com.focusednews.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * GDELT DOC 2.0 API: worldwide news in 65+ languages, roughly the last 3 months.
 * Free, no API key. https://blog.gdeltproject.org/gdelt-doc-2-0-api-debuts/
 */
class GdeltSource(
    private val http: OkHttpClient = defaultHttpClient(),
    private val baseUrl: HttpUrl = "https://api.gdeltproject.org/api/v2/doc/doc".toHttpUrl(),
    /** e.g. "english"; null searches every language. */
    private val language: String? = "english",
) : NewsSource {
    override val name = "GDELT"

    override suspend fun search(query: SearchQuery, limit: Int): List<Article> {
        if (query.isEmpty) return emptyList()
        val url = baseUrl.newBuilder()
            .addQueryParameter("query", toGdeltQuery(query))
            .addQueryParameter("mode", "artlist")
            .addQueryParameter("format", "json")
            .addQueryParameter("sort", "datedesc")
            .addQueryParameter("maxrecords", limit.coerceIn(1, 250).toString())
            .build()
        val body = http.getText(url, name)
        // GDELT answers query errors with a plain-text message instead of JSON.
        if (!body.trimStart().startsWith("{")) {
            if (body.isBlank()) return emptyList()
            throw NewsSourceException("GDELT rejected the query: ${body.trim().take(200)}")
        }
        val parsed = lenientJson.decodeFromString(GdeltResponse.serializer(), body)
        return parsed.articles.map { it.toArticle(name) }
    }

    fun toGdeltQuery(query: SearchQuery): String = buildString {
        val parts = query.required.map { group ->
            val terms = group.map { it.quotedIfPhrase() }
            if (terms.size == 1) terms[0] else terms.joinToString(" OR ", "(", ")")
        } + query.excluded.map { "-" + it.quotedIfPhrase() }
        append(parts.joinToString(" "))
        language?.let { append(" sourcelang:$it") }
    }

    @Serializable
    internal data class GdeltResponse(val articles: List<GdeltArticle> = emptyList())

    @Serializable
    internal data class GdeltArticle(
        val url: String,
        val title: String = "",
        @SerialName("seendate") val seenDate: String? = null,
        @SerialName("socialimage") val socialImage: String? = null,
        val domain: String = "",
    ) {
        fun toArticle(provider: String) = Article(
            title = title.trim(),
            url = url,
            source = domain,
            publishedAt = seenDate?.let(::parseSeenDate),
            imageUrl = socialImage?.takeIf { it.isNotBlank() },
            provider = provider,
        )
    }

    internal companion object {
        private val SEEN_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

        fun parseSeenDate(value: String): Instant? = runCatching {
            LocalDateTime.parse(value, SEEN_DATE).toInstant(ZoneOffset.UTC)
        }.getOrNull()
    }
}
