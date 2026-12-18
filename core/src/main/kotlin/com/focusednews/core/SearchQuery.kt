package com.focusednews.core

/**
 * A keyword search, parsed from what the user types.
 *
 * Supported syntax:
 *  - `climate policy`      both words must match (AND)
 *  - `"electric cars"`     exact phrase
 *  - `tesla OR rivian`     either term
 *  - `-opinion`            exclude a term
 */
data class SearchQuery(
    /** Every group must match. Each group is a list of alternatives joined by OR. */
    val required: List<List<String>>,
    val excluded: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = required.isEmpty()

    /** All positive terms and phrases, for relevance scoring. */
    val positiveTerms: List<String> get() = required.flatten()

    companion object {
        private val TOKEN = Regex("\"([^\"]+)\"|(\\S+)")

        fun parse(input: String): SearchQuery {
            val tokens = TOKEN.findAll(input).map { m ->
                val phrase = m.groupValues[1]
                if (phrase.isNotBlank()) Token(phrase.trim().lowercase(), quoted = true)
                else Token(m.groupValues[2], quoted = false)
            }.toList()

            val groups = mutableListOf<MutableList<String>>()
            val excluded = mutableListOf<String>()
            var joinWithPrevious = false

            for (t in tokens) {
                if (!t.quoted && t.text.equals("OR", ignoreCase = false) ) {
                    joinWithPrevious = groups.isNotEmpty()
                    continue
                }
                if (!t.quoted && t.text.equals("AND", ignoreCase = false)) continue
                if (!t.quoted && t.text.startsWith("-") && t.text.length > 1) {
                    excluded += t.text.drop(1).lowercase()
                    joinWithPrevious = false
                    continue
                }
                val term = t.text.lowercase()
                if (joinWithPrevious) groups.last() += term else groups += mutableListOf(term)
                joinWithPrevious = false
            }
            return SearchQuery(groups.map { it.distinct() }.distinct(), excluded.distinct())
        }
    }

    private data class Token(val text: String, val quoted: Boolean)
}

internal fun String.quotedIfPhrase(): String = if (' ' in this) "\"$this\"" else this
