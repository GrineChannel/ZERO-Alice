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
        "what is my profession" to "профессия",
        "ты помнишь мое имя" to "имя",
        "помнишь как меня зовут" to "имя",
        "do you remember my name" to "имя",
        "помнишь сколько мне лет" to "возраст",
        "ты помнишь мой возраст" to "возраст",
        "what is my age" to "возраст",
        "каким телефоном я пользуюсь" to "телефон",
        "какая у меня модель телефона" to "телефон",
        "what smartphone do i have" to "телефон",
        "кем я работаю" to "профессия",
        "ты помнишь мою профессию" to "профессия",
        "what is my job" to "профессия",
        "в каком городе я живу" to "город",
        "what city do i live in" to "город",
        "в какой стране я живу" to "страна",
        "what country do i live in" to "страна",
        "какая у меня машина" to "автомобиль",
        "what car do i have" to "автомобиль",
        "какую музыку я люблю" to "музыка",
        "what music do i like" to "музыка",
        "какую книгу я пишу" to "книга",
        "what book am i writing" to "книга"
    )

    fun searchHint(query: String): String? {
        val normalized = punctuation.replace(
            query.lowercase(Locale.ROOT).replace('ё', 'е'),
            " "
        ).trim()
        return hints[normalized]?.let(::aliceCanonicalMemoryToken)
    }
}
