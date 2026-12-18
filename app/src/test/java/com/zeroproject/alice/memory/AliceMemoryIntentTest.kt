package com.zeroproject.alice.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AliceMemoryIntentTest {

    @Test
    fun recognizesAllSupportedQuestions() {
        val cases = mapOf(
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
        cases.forEach { (query, category) ->
            assertEquals(query, aliceCanonicalMemoryToken(category),
                AliceMemoryIntent.searchHint(query))
        }
    }

    @Test
    fun ignoresCasePunctuationAndExtraWhitespace() {
        assertEquals("имя", AliceMemoryIntent.searchHint("  КАК,  МЕНЯ ЗОВУТ?! "))
        assertEquals("возраст", AliceMemoryIntent.searchHint("HOW OLD AM I?"))
        assertEquals("телефон", AliceMemoryIntent.searchHint("Какой\tу меня\nсмартфон?"))
    }

    @Test
    fun rejectsCommandsStatementsAndUnknownQuestions() {
        listOf("", "?!", "Запомни мое имя", "Забудь мой телефон",
            "Мой телефон Samsung", "Как тебя зовут?",
            "What is your name?", "Где я живу?",
            "Как меня зовут и сколько мне лет?")
            .forEach { assertNull(it, AliceMemoryIntent.searchHint(it)) }
    }
}
