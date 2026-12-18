package com.focusednews.core

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.net.URI
import java.time.Instant

data class SearchResult(
    val articles: List<Article>,
    /** Sources that failed, with the reason. The other sources' results are still returned. */
    val errors: Map<String, String> = emptyMap(),
)

/**
 * Searches every source at once, then merges, de-duplicates, filters and ranks the results.
 */
class NewsSearcher(
    private val sources: List<NewsSource>,
    private val clock: () -> Instant = Instant::now,
) {
    /**
     * @param strict when true, keep only articles whose title or summary actually contains
     *   every required keyword. This is what keeps results tightly focused.
     */
    suspend fun search(input: String, strict: Boolean = false, limitPerSource: Int = 50): SearchResult {
        val query = SearchQuery.parse(input)
        if (query.isEmpty || sources.isEmpty()) return SearchResult(emptyList())

        val outcomes = coroutineScope {
            sources.map { source ->
                async { source.name to runCatching { source.search(query, limitPerSource) } }
            }.awaitAll()
        }

        val errors = outcomes.mapNotNull { (name, r) ->
            r.exceptionOrNull()?.let { name to (it.message ?: it::class.simpleName.orEmpty()) }
        }.toMap()
        val all = outcomes.flatMap { (_, r) -> r.getOrDefault(emptyList()) }

        val ranked = dedupe(all)
            .filterNot { a -> query.excluded.any { a.text().contains(it) } }
            .filter { a -> !strict || matchesAllRequired(a, query) }
            .sortedWith(compareByDescending<Article> { score(it, query) }.thenByDescending { it.publishedAt })
        return SearchResult(ranked, errors)
    }

    internal fun matchesAllRequired(article: Article, query: SearchQuery): Boolean {
        val text = article.text()
        return query.required.all { group -> group.any { text.contains(it) } }
    }

    /**
     * Relevance: keyword hits in the title count most, then the summary, plus a
     * small bonus for recent articles.
     */
    internal fun score(article: Article, query: SearchQuery): Double {
        val title = article.title.lowercase()
        val snippet = article.snippet.orEmpty().lowercase()
        var s = 0.0
        for (term in query.positiveTerms) {
            if (title.contains(term)) s += 3.0
            if (snippet.contains(term)) s += 1.0
        }
        article.publishedAt?.let { published ->
            val ageHours = (clock().epochSecond - published.epochSecond) / 3600.0
            s += when {
                ageHours < 24 -> 1.0
                ageHours < 24 * 7 -> 0.5
                else -> 0.0
            }
        }
        return s
    }

    internal fun dedupe(articles: List<Article>): List<Article> {
        val seenUrls = HashSet<String>()
        val seenTitles = HashSet<String>()
        return articles.filter { a ->
            val urlKey = normaliseUrl(a.url)
            val titleKey = a.title.lowercase().replace(Regex("[^a-z0-9 ]"), "").replace(Regex("\\s+"), " ").trim()
            val isNew = urlKey !in seenUrls && (titleKey.isEmpty() || titleKey !in seenTitles)
            if (isNew) {
                seenUrls += urlKey
                if (titleKey.isNotEmpty()) seenTitles += titleKey
            }
            isNew
        }
    }

    private fun Article.text() = (title + " " + snippet.orEmpty()).lowercase()

    companion object {
        internal fun normaliseUrl(url: String): String = runCatching {
            val uri = URI(url.trim())
            val host = uri.host.orEmpty().lowercase().removePrefix("www.").removePrefix("m.")
            host + uri.path.orEmpty().trimEnd('/')
        }.getOrDefault(url.trim().lowercase())
    }
}
