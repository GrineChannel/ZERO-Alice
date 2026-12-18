package com.zeroproject.alice.memory

import org.junit.Assert.assertEquals
import org.junit.Test

class AliceMemoryIntelligenceTest {

    @Test
    fun russianCasesNormalizeToSameStem() {
        assertEquals("телефон", aliceNormalizeToken("телефона"))
        assertEquals("телефон", aliceNormalizeToken("телефоном"))
        assertEquals("игр", aliceNormalizeToken("игры"))
        assertEquals("игр", aliceNormalizeToken("игру"))
    }

    @Test
    fun softSignFormsNormalizeToSameStem() {
        assertEquals("жизн", aliceNormalizeToken("жизнь"))
        assertEquals("жизн", aliceNormalizeToken("жизни"))
        assertEquals("новост", aliceNormalizeToken("новость"))
        assertEquals("новост", aliceNormalizeToken("новости"))
    }

    @Test
    fun yoAndYeAreNormalizedEqually() {
        assertEquals("еще", aliceNormalizeToken("Ещё"))
        assertEquals("еще", aliceNormalizeToken("еще"))
    }

    @Test
    fun englishPluralEndingIsRemoved() {
        assertEquals("application", aliceNormalizeToken("applications"))
        assertEquals("application", aliceNormalizeToken("application"))
    }

    @Test
    fun normalizationIsCaseInsensitive() {
        assertEquals(
            aliceNormalizeToken("ТЕЛЕФОНА"),
            aliceNormalizeToken("телефона")
        )
    }

    @Test
    fun shortTokensArePreserved() {
        assertEquals("ии", aliceNormalizeToken("ИИ"))
        assertEquals("дом", aliceNormalizeToken("дом"))
    }

    @Test
    fun phoneSynonymsAcrossLanguagesAndCases() {
        listOf("телефоном", "СМАРТФОНА", "мобильники", "phone", "smartphones")
            .forEach { assertEquals("телефон", aliceCanonicalMemoryToken(it)) }
    }

    @Test
    fun professionSynonymsNormalizeEqually() {
        assertEquals(
            aliceCanonicalMemoryToken("профессия"),
            aliceCanonicalMemoryToken("специальности")
        )
    }

    @Test
    fun carSynonymsNormalizeEqually() {
        listOf("машины", "автомобилем", "car", "cars")
            .forEach { assertEquals(aliceCanonicalMemoryToken("автомобиль"), aliceCanonicalMemoryToken(it)) }
    }

    @Test
    fun unrelatedTokensRemainDistinct() {
        listOf("компьютер", "планшет", "игра", "application").forEach {
            assertEquals(aliceNormalizeToken(it), aliceCanonicalMemoryToken(it))
            org.junit.Assert.assertNotEquals("телефон", aliceCanonicalMemoryToken(it))
        }
    }
}
