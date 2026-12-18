package com.focusednews.core

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assumptions.assumeTrue
import kotlin.test.Test

/**
 * Calls the real news services. Skipped unless LIVE_NEWS=1 (CI sets it in a separate,
 * non-blocking step), so normal test runs never depend on the network.
 */
class LiveSmokeTest {
    @Test fun `live search returns articles`() = runBlocking {
        assumeTrue(System.getenv("LIVE_NEWS") == "1", "LIVE_NEWS not set")
        val sources = buildList<NewsSource> {
            add(GoogleNewsRssSource())
            add(GdeltSource())
            System.getenv("GUARDIAN_API_KEY")?.takeIf { it.isNotBlank() }?.let { add(GuardianSource(it)) }
        }
        for (q in listOf("mistborn", "State of Decay 3")) {
            val result = NewsSearcher(sources).search(q, strict = true)
            println("LIVE '$q': ${result.articles.size} articles; by source " +
                result.articles.groupingBy { it.provider }.eachCount() + "; errors " + result.errors)
            result.articles.take(3).forEach { println("LIVE   - ${it.title} (${it.source})") }
        }
    }
}
