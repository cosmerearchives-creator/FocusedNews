package com.focusednews.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    /** GDELT allows one request every 5 seconds per client. */
    private val minIntervalMs: Long = 5_500,
    private val maxRetries: Int = 1,
    private val nowMs: () -> Long = System::currentTimeMillis,
) : NewsSource {
    override val name = "GDELT"

    private val gate = Mutex()
    private var lastRequestAt = Long.MIN_VALUE / 2

    override suspend fun search(query: SearchQuery, limit: Int): List<Article> {
        if (query.isEmpty) return emptyList()
        val gdeltQuery = toGdeltQuery(query) ?: return emptyList()
        val url = baseUrl.newBuilder()
            .addQueryParameter("query", gdeltQuery)
            .addQueryParameter("mode", "artlist")
            .addQueryParameter("format", "json")
            .addQueryParameter("sort", "datedesc")
            .addQueryParameter("maxrecords", limit.coerceIn(1, 250).toString())
            .build()
        val body = fetchPolitely(url)
        // GDELT answers query errors with a plain-text message instead of JSON.
        if (!body.trimStart().startsWith("{")) {
            if (body.isBlank()) return emptyList()
            throw NewsSourceException("GDELT rejected the query: ${body.trim().take(200)}")
        }
        val parsed = lenientJson.decodeFromString(GdeltResponse.serializer(), body)
        return parsed.articles.map { it.toArticle(name) }
    }

    /** Waits out GDELT's 5 second rule, and retries when it still says "too many requests". */
    private suspend fun fetchPolitely(url: HttpUrl): String = gate.withLock {
        var attempt = 0
        while (true) {
            val wait = lastRequestAt + minIntervalMs - nowMs()
            if (wait > 0) delay(wait)
            lastRequestAt = nowMs()
            try {
                return@withLock http.getText(url, name)
            } catch (e: RateLimitedException) {
                if (attempt >= maxRetries) throw e
                attempt++
            }
        }
        @Suppress("UNREACHABLE_CODE")
        throw IllegalStateException()
    }

    /**
     * GDELT rejects single words shorter than 3 characters (like "of" or "3"), so those are
     * left out of the GDELT query; strict mode still checks them in the results.
     * Returns null when nothing searchable is left.
     */
    fun toGdeltQuery(query: SearchQuery): String? {
        fun ok(term: String) = ' ' in term || term.length >= 3
        val parts = query.required.mapNotNull { group ->
            val terms = group.filter(::ok).map { it.quotedIfPhrase() }
            when {
                terms.isEmpty() -> null
                terms.size == 1 -> terms[0]
                else -> terms.joinToString(" OR ", "(", ")")
            }
        }
        if (parts.isEmpty()) return null
        val excluded = query.excluded.filter(::ok).map { "-" + it.quotedIfPhrase() }
        return (parts + excluded).joinToString(" ") + (language?.let { " sourcelang:$it" } ?: "")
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
