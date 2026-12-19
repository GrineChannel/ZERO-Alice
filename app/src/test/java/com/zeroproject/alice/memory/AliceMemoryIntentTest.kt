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
            "what is my profession" to "профессия",
            "Ты помнишь моё имя?" to "имя",
            "Помнишь, как меня зовут?" to "имя",
            "Do you remember my name?" to "имя",
            "Помнишь, сколько мне лет?" to "возраст",
            "Ты помнишь мой возраст?" to "возраст",
            "What is my age?" to "возраст",
            "Каким телефоном я пользуюсь?" to "телефон",
            "Какая у меня модель телефона?" to "телефон",
            "What smartphone do I have?" to "телефон",
            "Кем я работаю?" to "профессия",
            "Ты помнишь мою профессию?" to "профессия",
            "What is my job?" to "профессия",
            "В каком городе я живу?" to "город",
            "What city do I live in?" to "город",
            "В какой стране я живу?" to "страна",
            "What country do I live in?" to "страна",
            "Какая у меня машина?" to "автомобиль",
            "What car do I have?" to "автомобиль",
            "Какую музыку я люблю?" to "музыка",
            "What music do I like?" to "музыка",
            "Какую книгу я пишу?" to "книга",
            "What book am I writing?" to "книга"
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
            "Как меня зовут и сколько мне лет?",
            "Ты помнишь своё имя?", "Do you remember your name?",
            "Запомни мою профессию", "Забудь мой возраст",
            "В каком городе ты живёшь?", "What country do you live in?",
            "Запомни мой город", "Забудь мою страну",
            "Какая у тебя машина?", "What music do you like?",
            "Какую книгу ты пишешь?", "Запомни мою машину",
            "Забудь мою любимую музыку", "Я пишу книгу")
            .forEach { assertNull(it, AliceMemoryIntent.searchHint(it)) }
    }
}
