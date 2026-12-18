package com.focusednews.core

/** A news search backend (GDELT, the Guardian, ...). */
interface NewsSource {
    val name: String

    /** Returns up to [limit] articles, newest first. Throws on network or API errors. */
    suspend fun search(query: SearchQuery, limit: Int): List<Article>
}

open class NewsSourceException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** HTTP 429: the source wants us to slow down. */
class RateLimitedException(message: String) : NewsSourceException(message)
