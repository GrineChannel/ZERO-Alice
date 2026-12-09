package com.zeroproject.alice.memory

import java.util.Locale

/**
 * Local, deterministic retrieval. Does not write or delete memories.
 */
class AliceMemoryIntelligence(private val memory: AliceMemory) {

    private val tokenPattern = Regex("[\\p{L}\\p{N}]+")
    private val stopWords = setOf(
        "это", "как", "что", "для", "или", "она", "они", "мне",
        "меня", "тебя", "тебе", "его", "еще", "уже", "так",
        "the", "and", "for", "you", "your", "with", "what"
    )

    private fun tokens(text: String): Set<String> =
        tokenPattern.findAll(text.lowercase(Locale.ROOT).replace('ё', 'е'))
            .map { it.value }
            .filter { it.length >= 3 && it !in stopWords }
            .toSet()

    fun selectRelevant(query: String, limit: Int = 8): List<AliceFact> {
        val queryTokens = tokens(query)
        if (queryTokens.isEmpty() || limit <= 0) return emptyList()

        val blocked = memory.getForgottenTerms()
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }

        return memory.getFacts().asSequence()
            .filterNot { fact ->
                val key = fact.key.trim().lowercase(Locale.ROOT)
                val value = fact.value.lowercase(Locale.ROOT)
                blocked.any { term ->
                    if (term.startsWith("key:")) key == term.removePrefix("key:")
                    else key.contains(term) || value.contains(term)
                }
            }
            .mapNotNull { fact ->
                val keyMatches = tokens(fact.key).intersect(queryTokens).size
                val valueMatches = tokens(fact.value).intersect(queryTokens).size
                if (keyMatches == 0 && valueMatches == 0) null
                else {
                    // The denominator is identical for every fact in this query.
                    // Integer match points preserve relevance ordering exactly.
                    fact to (2 * keyMatches + valueMatches)
                }
            }
            .sortedWith(compareByDescending<Pair<AliceFact, Int>> { it.second }
                .thenByDescending { it.first.importance.coerceIn(0, 100) }
                .thenByDescending { it.first.timestamp }
                .thenByDescending { it.first.id })
            .take(limit.coerceAtMost(50))
            .map { it.first }
            .toList()
    }
}
