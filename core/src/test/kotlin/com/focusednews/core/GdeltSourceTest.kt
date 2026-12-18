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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GdeltSourceTest {
    private val server = MockWebServer()
    private lateinit var source: GdeltSource

    @BeforeTest fun setUp() {
        server.start()
        source = GdeltSource(OkHttpClient(), server.url("/api/v2/doc/doc"))
    }

    @AfterTest fun tearDown() = server.close()

    @Test fun `builds GDELT query syntax`() {
        val q = SearchQuery.parse("\"battery recycling\" tesla OR rivian -opinion")
        assertEquals("\"battery recycling\" (tesla OR rivian) -opinion sourcelang:english", source.toGdeltQuery(q))
    }

    @Test fun `parses article list`() = runTest {
        server.enqueue(MockResponse.Builder().body(fixture("gdelt_artlist.json")).build())

        val articles = source.search(SearchQuery.parse("battery"), 10)

        assertEquals(2, articles.size)
        val first = articles[0]
        assertEquals("EV battery recycling plant opens in Nevada", first.title)
        assertEquals("example-news.com", first.source)
        assertEquals(Instant.parse("2026-12-17T14:30:00Z"), first.publishedAt)
        assertEquals("GDELT", first.provider)
        assertNull(articles[1].imageUrl, "blank image becomes null")

        val request = server.takeRequest()
        val url = request.url
        assertEquals("artlist", url.queryParameter("mode"))
        assertEquals("json", url.queryParameter("format"))
        assertEquals("10", url.queryParameter("maxrecords"))
    }

    @Test fun `empty body means no results`() = runTest {
        server.enqueue(MockResponse.Builder().body("").build())
        assertTrue(source.search(SearchQuery.parse("zzzz"), 10).isEmpty())
    }

    @Test fun `plain text error becomes exception`() = runTest {
        server.enqueue(MockResponse.Builder().body("The specified phrase is too short.").build())
        assertFailsWith<NewsSourceException> { source.search(SearchQuery.parse("ab"), 10) }
    }

    @Test fun `http error becomes exception`() = runTest {
        server.enqueue(MockResponse.Builder().code(429).body("slow down").build())
        val e = assertFailsWith<NewsSourceException> { source.search(SearchQuery.parse("news"), 10) }
        assertTrue("429" in e.message!!)
    }
}
