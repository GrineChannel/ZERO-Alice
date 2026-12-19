package com.zeroproject.alice.memory

import java.util.Locale

/**
 * Stateless resolver for an explicit request to repeat the previous
 * personal-memory answer. The caller supplies only the immediately
 * preceding user message from the same conversation.
 * Never caches facts or bypasses forgotten-term filtering.
 */
internal object AliceMemoryContext {
    private val punctuation = Regex("[^\\p{L}\\p{N}]+")
    private val repeatRequests = setOf(
        "напомни еще раз",
        "повтори ответ",
        "скажи еще раз",
        "remind me again",
        "repeat the answer",
        "say it again"
    )

    fun resolveQuery(query: String, previousUserQuery: String?): String {
        if (AliceMemoryIntent.searchHint(query) != null) return query
        val normalized = punctuation.replace(
            query.lowercase(Locale.ROOT).replace('ё', 'е'),
            " "
        ).trim()
        if (normalized !in repeatRequests) return query
        val previous = previousUserQuery ?: return query
        return if (AliceMemoryIntent.searchHint(previous) != null) previous else query
    }
}
