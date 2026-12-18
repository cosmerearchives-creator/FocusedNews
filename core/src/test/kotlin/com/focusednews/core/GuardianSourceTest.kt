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

class GuardianSourceTest {
    private val server = MockWebServer()
    private lateinit var source: GuardianSource

    @BeforeTest fun setUp() {
        server.start()
        source = GuardianSource("test-key", OkHttpClient(), server.url("/search"))
    }

    @AfterTest fun tearDown() = server.close()

    @Test fun `builds Guardian query syntax`() {
        val q = SearchQuery.parse("\"battery recycling\" tesla OR rivian -opinion")
        assertEquals("\"battery recycling\" AND (tesla OR rivian) AND NOT opinion", source.toGuardianQuery(q))
    }

    @Test fun `parses results and sends key`() = runTest {
        server.enqueue(MockResponse.Builder().body(fixture("guardian_search.json")).build())

        val articles = source.search(SearchQuery.parse("battery"), 20)

        assertEquals(2, articles.size)
        assertEquals("Why EV battery recycling matters", articles[0].title)
        assertEquals("Recycling could supply a third of battery metals by 2035", articles[0].snippet)
        assertEquals(Instant.parse("2026-12-17T12:00:00Z"), articles[0].publishedAt)
        assertNull(articles[1].snippet)

        val url = server.takeRequest().url
        assertEquals("test-key", url.queryParameter("api-key"))
        assertEquals("20", url.queryParameter("page-size"))
        assertEquals("newest", url.queryParameter("order-by"))
    }

    @Test fun `bad key becomes exception`() = runTest {
        server.enqueue(MockResponse.Builder().code(401).body("{\"message\":\"Unauthorized\"}").build())
        assertFailsWith<NewsSourceException> { source.search(SearchQuery.parse("x news"), 5) }
    }

    @Test fun `blank key is rejected`() {
        assertFailsWith<IllegalArgumentException> { GuardianSource(" ") }
    }
}
