package com.zeroproject.alice.memory

import java.util.Locale

/**
 * Local deterministic retrieval with lightweight Russian/English word-form normalization.
 * Does not write or delete memories.
 */


/** Pure normalization function exposed internally for fast JVM unit tests. */
internal fun aliceNormalizeToken(raw: String): String {
    var token = raw.lowercase(Locale.ROOT).replace('ё', 'е')
    if (token.length < 4) return token
    val suffix = russianSuffixesForNormalization.firstOrNull {
        token.endsWith(it) && token.length - it.length >= 3
    }
    if (suffix != null) token = token.dropLast(suffix.length)
    if (token.length > 4 && token.endsWith("s") && !token.endsWith("ss")) {
        token = token.dropLast(1)
    }
    return token
}

private val russianSuffixesForNormalization = listOf(
    "иями", "ями", "ами", "ого", "ему", "ому", "ее", "ие", "ые", "ое",
    "ей", "ий", "ый", "ой", "ая", "яя", "ую", "юю", "ым", "им",
    "ом", "ем", "ах", "ях", "ов", "ев", "ей", "ам", "ям",
    "ами", "ями", "а", "я", "ы", "и", "у", "ю", "е", "о", "ь"
).sortedByDescending { it.length }

// Conservative offline synonym groups. Normalize aliases with the existing stemmer.
private val aliceSynonymGroups = listOf(
    listOf("телефон", "смартфон", "мобильник", "phone", "smartphone"),
    listOf("профессия", "специальность"),
    listOf("автомобиль", "машина", "car", "cars"),
    listOf("имя", "name", "names"),
    listOf("возраст", "age", "ages"),
    listOf("город", "city", "cities"),
    listOf("страна", "country", "countries"),
    listOf("музыка", "music"),
    listOf("книга", "book", "books")
)

private val aliceSynonymIndex: Map<String, String> =
    aliceSynonymGroups.flatMap { group ->
        val canonical = aliceNormalizeToken(group.first())
        group.map { aliceNormalizeToken(it) to canonical }
    }.toMap()

internal fun aliceCanonicalMemoryToken(raw: String): String {
    val normalized = aliceNormalizeToken(raw)
    return aliceSynonymIndex[normalized] ?: normalized
}

class AliceMemoryIntelligence(private val memory: AliceMemory) {

    private val tokenPattern = Regex("[\\p{L}\\p{N}]+")
    private val stopWords = setOf(
        "это", "как", "что", "для", "или", "она", "они", "мне",
        "меня", "тебя", "тебе", "его", "еще", "уже", "так",
        "the", "and", "for", "you", "your", "with", "what"
    )

    private fun normalizeToken(raw: String): String = aliceCanonicalMemoryToken(raw)


    private fun tokens(text: String): Set<String> =
        tokenPattern.findAll(text.lowercase(Locale.ROOT).replace('ё', 'е'))
            .map { normalizeToken(it.value) }
            .filter { it.length >= 3 && it !in stopWords }
            .toSet()

    fun selectRelevant(query: String, limit: Int = 8): List<AliceFact> {
        // Explicit personal questions use their canonical category; other queries keep lexical search.
        val queryTokens = AliceMemoryIntent.searchHint(query)?.let { setOf(it) }
            ?: tokens(query)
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
                else fact to (2 * keyMatches + valueMatches)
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
