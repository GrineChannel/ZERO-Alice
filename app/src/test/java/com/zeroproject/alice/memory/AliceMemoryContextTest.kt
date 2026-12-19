package com.zeroproject.alice.memory

import org.junit.Assert.assertEquals
import org.junit.Test

class AliceMemoryContextTest {
    @Test
    fun resolvesSupportedRepeatRequests() {
        val previous = "Какой у меня телефон?"
        listOf("напомни еще раз", "повтори ответ", "скажи еще раз",
            "remind me again", "repeat the answer", "say it again")
            .forEach { assertEquals(it, previous, AliceMemoryContext.resolveQuery(it, previous)) }
    }

    @Test
    fun normalizesRepeatRequests() {
        val previous = "Как меня зовут?"
        assertEquals(previous, AliceMemoryContext.resolveQuery("  НАПОМНИ,  ЕЩЁ РАЗ?! ", previous))
        assertEquals(previous, AliceMemoryContext.resolveQuery("REPEAT\tTHE\nANSWER!", previous))
    }

    @Test
    fun explicitQuestionTakesPriority() {
        val current = "Сколько мне лет?"
        assertEquals(current, AliceMemoryContext.resolveQuery(current, "Как меня зовут?"))
    }

    @Test
    fun rejectsMissingOrUnrelatedContext() {
        val current = "Напомни ещё раз"
        listOf(null, "", "Привет", "Забудь мой телефон", "Как тебя зовут?", "Повтори ответ")
            .forEach { assertEquals(current, AliceMemoryContext.resolveQuery(current, it)) }
    }

    @Test
    fun preservesCommandsAndUnrelatedQueries() {
        val previous = "Какой у меня телефон?"
        listOf("", "Забудь мой телефон", "Запомни мой телефон", "Какая погода?", "Повтори ответ и забудь мой телефон")
            .forEach { assertEquals(it, AliceMemoryContext.resolveQuery(it, previous)) }
    }
}
