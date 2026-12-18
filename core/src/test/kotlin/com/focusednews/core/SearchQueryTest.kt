package com.focusednews.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchQueryTest {
    @Test fun `plain words are all required`() {
        val q = SearchQuery.parse("Climate Policy")
        assertEquals(listOf(listOf("climate"), listOf("policy")), q.required)
    }

    @Test fun `quoted text is one phrase`() {
        val q = SearchQuery.parse("\"electric cars\" europe")
        assertEquals(listOf(listOf("electric cars"), listOf("europe")), q.required)
    }

    @Test fun `OR joins neighbours into one group`() {
        val q = SearchQuery.parse("tesla OR rivian OR lucid recall")
        assertEquals(listOf(listOf("tesla", "rivian", "lucid"), listOf("recall")), q.required)
    }

    @Test fun `minus excludes a term`() {
        val q = SearchQuery.parse("bitcoin -opinion")
        assertEquals(listOf(listOf("bitcoin")), q.required)
        assertEquals(listOf("opinion"), q.excluded)
    }

    @Test fun `blank input is empty`() {
        assertTrue(SearchQuery.parse("   ").isEmpty)
    }

    @Test fun `leading OR is ignored`() {
        assertEquals(listOf(listOf("mars")), SearchQuery.parse("OR mars").required)
    }
}
