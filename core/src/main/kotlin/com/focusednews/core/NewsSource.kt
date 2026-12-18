package com.focusednews.core

/** A news search backend (GDELT, the Guardian, ...). */
interface NewsSource {
    val name: String

    /** Returns up to [limit] articles, newest first. Throws on network or API errors. */
    suspend fun search(query: SearchQuery, limit: Int): List<Article>
}

class NewsSourceException(message: String, cause: Throwable? = null) : Exception(message, cause)
