package com.focusednews.core

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.time.Instant

/**
 * The Guardian Open Platform content search: full archive, full-text search.
 * Needs a free developer key from https://open-platform.theguardian.com/access/
 */
class GuardianSource(
    private val apiKey: String,
    private val http: OkHttpClient = defaultHttpClient(),
    private val baseUrl: HttpUrl = "https://content.guardianapis.com/search".toHttpUrl(),
) : NewsSource {
    override val name = "The Guardian"

    init {
        require(apiKey.isNotBlank()) { "Guardian API key is empty" }
    }

    override suspend fun search(query: SearchQuery, limit: Int): List<Article> {
        if (query.isEmpty) return emptyList()
        val url = baseUrl.newBuilder()
            .addQueryParameter("q", toGuardianQuery(query))
            .addQueryParameter("order-by", "newest")
            .addQueryParameter("page-size", limit.coerceIn(1, 50).toString())
            .addQueryParameter("show-fields", "trailText,thumbnail")
            .addQueryParameter("api-key", apiKey)
            .build()
        val body = http.getText(url, name)
        val parsed = lenientJson.decodeFromString(GuardianEnvelope.serializer(), body).response
        if (parsed.status != "ok") throw NewsSourceException("Guardian returned status ${parsed.status}: ${parsed.message}")
        return parsed.results.map { it.toArticle(name) }
    }

    fun toGuardianQuery(query: SearchQuery): String {
        val parts = query.required.map { group ->
            val terms = group.map { it.quotedIfPhrase() }
            if (terms.size == 1) terms[0] else terms.joinToString(" OR ", "(", ")")
        } + query.excluded.map { "NOT " + it.quotedIfPhrase() }
        return parts.joinToString(" AND ")
    }

    @Serializable
    internal data class GuardianEnvelope(val response: GuardianResponse)

    @Serializable
    internal data class GuardianResponse(
        val status: String = "error",
        val message: String? = null,
        val results: List<GuardianResult> = emptyList(),
    )

    @Serializable
    internal data class GuardianResult(
        val webTitle: String,
        val webUrl: String,
        val webPublicationDate: String? = null,
        val sectionName: String? = null,
        val fields: Fields? = null,
    ) {
        fun toArticle(provider: String) = Article(
            title = webTitle.trim(),
            url = webUrl,
            source = "theguardian.com",
            publishedAt = webPublicationDate?.let { runCatching { Instant.parse(it) }.getOrNull() },
            snippet = fields?.trailText?.stripHtml(),
            imageUrl = fields?.thumbnail,
            provider = provider,
        )
    }

    @Serializable
    internal data class Fields(val trailText: String? = null, val thumbnail: String? = null)
}

private val TAG = Regex("<[^>]+>")
internal fun String.stripHtml(): String = replace(TAG, "").replace("&amp;", "&").replace("&quot;", "\"")
    .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").trim()
