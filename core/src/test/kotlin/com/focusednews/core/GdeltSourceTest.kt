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
        source = GdeltSource(OkHttpClient(), server.url("/api/v2/doc/doc"), minIntervalMs = 0)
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
        assertFailsWith<NewsSourceException> { source.search(SearchQuery.parse("abc"), 10) }
    }

    @Test fun `http error becomes exception`() = runTest {
        server.enqueue(MockResponse.Builder().code(500).body("broken").build())
        val e = assertFailsWith<NewsSourceException> { source.search(SearchQuery.parse("news"), 10) }
        assertTrue("500" in e.message!!)
    }

    @Test fun `waits and retries once after too many requests`() = runTest {
        val polite = GdeltSource(OkHttpClient(), server.url("/doc"), nowMs = { testScheduler.currentTime })
        server.enqueue(MockResponse.Builder().code(429).body("Please limit requests to one every 5 seconds").build())
        server.enqueue(MockResponse.Builder().body(fixture("gdelt_artlist.json")).build())

        val articles = polite.search(SearchQuery.parse("battery"), 10)

        assertEquals(2, articles.size)
        assertEquals(2, server.requestCount)
        assertTrue(testScheduler.currentTime >= 5_500, "second request waited 5.5 s")
    }

    @Test fun `gives up with a friendly message when still busy`() = runTest {
        val polite = GdeltSource(OkHttpClient(), server.url("/doc"), nowMs = { testScheduler.currentTime })
        repeat(2) { server.enqueue(MockResponse.Builder().code(429).body("slow down").build()) }
        val e = assertFailsWith<NewsSourceException> { polite.search(SearchQuery.parse("battery"), 10) }
        assertTrue("busy" in e.message!!)
    }

    @Test fun `spaces back-to-back searches 5 seconds apart`() = runTest {
        val polite = GdeltSource(OkHttpClient(), server.url("/doc"), nowMs = { testScheduler.currentTime })
        repeat(2) { server.enqueue(MockResponse.Builder().body(fixture("gdelt_artlist.json")).build()) }
        polite.search(SearchQuery.parse("battery"), 10)
        val afterFirst = testScheduler.currentTime
        polite.search(SearchQuery.parse("battery"), 10)
        assertTrue(testScheduler.currentTime - afterFirst >= 5_000)
    }

    @Test fun `drops words GDELT considers too short`() {
        val q = SearchQuery.parse("State of Decay 3")
        assertEquals("state decay sourcelang:english", source.toGdeltQuery(q))
        assertEquals(null, source.toGdeltQuery(SearchQuery.parse("of 3")))
    }
}
