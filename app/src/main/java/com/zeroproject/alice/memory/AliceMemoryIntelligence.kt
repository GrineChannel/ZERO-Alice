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
                    val relevance = (2.0 * keyMatches + valueMatches) /
                        (3.0 * queryTokens.size)
                    val score = relevance * 0.8 +
                        fact.importance.coerceIn(0, 100) / 100.0 * 0.2
                    fact to score
                }
            }
            .sortedWith(compareByDescending<Pair<AliceFact, Double>> { it.second }
                .thenByDescending { it.first.timestamp }
                .thenByDescending { it.first.id })
            .take(limit.coerceAtMost(50))
            .map { it.first }
            .toList()
    }
}
