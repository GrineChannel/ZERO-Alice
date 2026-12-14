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
}
