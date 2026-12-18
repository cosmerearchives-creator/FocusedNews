package com.focusednews.core

import kotlinx.coroutines.test.runTest
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewsSearcherTest {
    private val now = Instant.parse("2026-12-18T00:00:00Z")

    private class FakeSource(override val name: String, private val result: () -> List<Article>) : NewsSource {
        override suspend fun search(query: SearchQuery, limit: Int) = result()
    }

    private fun article(title: String, url: String, snippet: String? = null, hoursAgo: Long = 1, provider: String = "A") =
        Article(title, url, "example.com", now.minusSeconds(hoursAgo * 3600), snippet, null, provider)

    @Test fun `merges sources and keeps going when one fails`() = runTest {
        val searcher = NewsSearcher(
            listOf(
                FakeSource("Good") { listOf(article("Mars rover finds water", "https://a.com/1")) },
                FakeSource("Broken") { throw NewsSourceException("boom") },
            ),
            clock = { now },
        )
        val result = searcher.search("mars")
        assertEquals(1, result.articles.size)
        assertEquals(mapOf("Broken" to "boom"), result.errors)
    }

    @Test fun `removes duplicates by url and by title`() = runTest {
        val searcher = NewsSearcher(
            listOf(
                FakeSource("A") {
                    listOf(
                        article("Mars rover finds water", "https://www.a.com/story/"),
                        article("Different headline", "https://a.com/story"),
                    )
                },
                FakeSource("B") { listOf(article("Mars Rover Finds Water!", "https://b.com/other")) },
            ),
            clock = { now },
        )
        assertEquals(1, searcher.search("mars").articles.size)
    }

    @Test fun `title matches rank above summary-only matches`() = runTest {
        val searcher = NewsSearcher(
            listOf(
                FakeSource("A") {
                    listOf(
                        article("Space news roundup", "https://a.com/1", snippet = "includes mars", hoursAgo = 1),
                        article("Mars landing delayed", "https://a.com/2", hoursAgo = 30),
                    )
                },
            ),
            clock = { now },
        )
        assertEquals("Mars landing delayed", searcher.search("mars").articles.first().title)
    }

    @Test fun `strict mode keeps only articles containing every keyword`() = runTest {
        val searcher = NewsSearcher(
            listOf(
                FakeSource("A") {
                    listOf(
                        article("Solar farm approved", "https://a.com/1", snippet = "Texas grid gets a boost"),
                        article("Solar panels get cheaper", "https://a.com/2"),
                    )
                },
            ),
            clock = { now },
        )
        val loose = searcher.search("solar texas")
        val strict = searcher.search("solar texas", strict = true)
        assertEquals(2, loose.articles.size)
        assertEquals(listOf("Solar farm approved"), strict.articles.map { it.title })
    }

    @Test fun `excluded words are filtered out`() = runTest {
        val searcher = NewsSearcher(
            listOf(
                FakeSource("A") {
                    listOf(
                        article("Opinion: bitcoin is doomed", "https://a.com/1"),
                        article("Bitcoin ETF inflows rise", "https://a.com/2"),
                    )
                },
            ),
            clock = { now },
        )
        assertEquals(listOf("Bitcoin ETF inflows rise"), searcher.search("bitcoin -opinion").articles.map { it.title })
    }

    @Test fun `empty query does not call sources`() = runTest {
        var called = false
        val searcher = NewsSearcher(listOf(FakeSource("A") { called = true; emptyList() }))
        assertTrue(searcher.search("  ").articles.isEmpty())
        assertTrue(!called)
    }
}
