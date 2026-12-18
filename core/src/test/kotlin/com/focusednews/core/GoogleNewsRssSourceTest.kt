package com.focusednews.core

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GoogleNewsRssSourceTest {
    private val server = MockWebServer()
    private lateinit var source: GoogleNewsRssSource

    @BeforeTest fun setUp() {
        server.start()
        source = GoogleNewsRssSource(OkHttpClient(), server.url("/rss/search"))
    }

    @AfterTest fun tearDown() = server.close()

    @Test fun `builds Google query syntax`() {
        val q = SearchQuery.parse("\"state of decay 3\" xbox OR pc -rumor")
        assertEquals("\"state of decay 3\" (xbox OR pc) -rumor when:30d", source.toGoogleQuery(q))
    }

    @Test fun `parses feed and strips publisher from headline`() = runTest {
        server.enqueue(MockResponse.Builder().body(fixture("google_news.xml")).build())

        val articles = source.search(SearchQuery.parse("mistborn"), 10)

        assertEquals(2, articles.size, "item without a link is skipped")
        assertEquals("Mistborn film adaptation finds a director", articles[0].title)
        assertEquals("Polygon", articles[0].source)
        assertEquals(Instant.parse("2026-12-16T18:04:00Z"), articles[0].publishedAt)
        assertEquals("Google News", articles[0].provider)

        val url = server.takeRequest().url
        assertEquals("mistborn when:30d", url.queryParameter("q"))
        assertEquals("US:en", url.queryParameter("ceid"))
    }

    @Test fun `respects limit`() = runTest {
        server.enqueue(MockResponse.Builder().body(fixture("google_news.xml")).build())
        assertEquals(1, source.search(SearchQuery.parse("mistborn"), 1).size)
    }

    @Test fun `garbage body becomes exception`() = runTest {
        server.enqueue(MockResponse.Builder().body("<html><body>oops").build())
        assertFailsWith<NewsSourceException> { source.search(SearchQuery.parse("mistborn"), 10) }
    }
}
