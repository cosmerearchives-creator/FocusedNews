package com.focusednews.core

import java.time.Instant

/** One news article, normalised across every source. */
data class Article(
    val title: String,
    val url: String,
    /** Publisher name or domain, e.g. "theguardian.com". */
    val source: String,
    val publishedAt: Instant?,
    /** Short summary text when the source provides one. */
    val snippet: String? = null,
    val imageUrl: String? = null,
    /** Which news source returned it, e.g. "GDELT". */
    val provider: String,
)
