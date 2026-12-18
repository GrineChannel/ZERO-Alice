package com.zeroproject.alice.memory

import java.util.Locale

/**
 * Conservative, offline recognition of explicit personal-memory questions.
 * Returns a search hint only; never reads, writes or deletes facts.
 */
internal object AliceMemoryIntent {
    private val punctuation = Regex("[^\\p{L}\\p{N}]+")
    private val hints = mapOf(
        "как меня зовут" to "имя",
        "какое у меня имя" to "имя",
        "what is my name" to "имя",
        "сколько мне лет" to "возраст",
        "какой у меня возраст" to "возраст",
        "how old am i" to "возраст",
        "какой у меня телефон" to "телефон",
        "какой у меня смартфон" to "телефон",
        "what phone do i have" to "телефон",
        "какая у меня профессия" to "профессия",
        "what is my profession" to "профессия"
    )

    fun searchHint(query: String): String? {
        val normalized = punctuation.replace(
            query.lowercase(Locale.ROOT).replace('ё', 'е'),
            " "
        ).trim()
        return hints[normalized]?.let(::aliceCanonicalMemoryToken)
    }
}
