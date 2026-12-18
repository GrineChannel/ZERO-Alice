package com.zeroproject.alice.memory

import android.content.Context
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AliceMemorySqliteTest {
    private lateinit var base: Context
    private lateinit var context: Context
    private lateinit var memory: AliceMemory
    private lateinit var databaseName: String

    @Before
    fun setUp() {
        // Instrumentation executes with the target application's UID.
        // Use its writable storage, but never its production database name.
        base = InstrumentationRegistry.getInstrumentation().targetContext
        databaseName = "alice_test_${UUID.randomUUID()}.db"
        val databaseDirectory = requireNotNull(base.getDatabasePath(databaseName).parentFile)
        check(databaseDirectory.isDirectory || databaseDirectory.mkdirs()) {
            "Cannot create isolated test database directory: $databaseDirectory"
        }
        context = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this

            override fun getDatabasePath(name: String) =
                base.getDatabasePath(databaseName)

            override fun openOrCreateDatabase(
                name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?
            ): SQLiteDatabase =
                base.openOrCreateDatabase(databaseName, mode, factory)

            override fun openOrCreateDatabase(
                name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?,
                errorHandler: DatabaseErrorHandler?
            ): SQLiteDatabase =
                base.openOrCreateDatabase(databaseName, mode, factory, errorHandler)
        }
        memory = AliceMemory(context)
    }

    @After
    fun tearDown() {
        try {
            if (::memory.isInitialized) memory.close()
        } finally {
            if (::base.isInitialized && ::databaseName.isInitialized) {
                base.deleteDatabase(databaseName)
            }
        }
    }

    @Test
    fun relevanceBeatsImportance() {
        memory.saveFact("телефон", "Samsung", 1)
        memory.saveFact("устройство", "телефон", 100)
        val results = AliceMemoryIntelligence(memory).selectRelevant("телефоном")
        assertEquals(listOf("телефон", "устройство"), results.map { it.key })
    }

    @Test
    fun importanceBreaksRelevanceTie() {
        memory.saveFact("телефон основной", "Samsung", 10)
        memory.saveFact("телефон запасной", "Pixel", 90)
        val results = AliceMemoryIntelligence(memory).selectRelevant("телефон")
        assertEquals(listOf("телефон запасной", "телефон основной"), results.map { it.key })
    }

    @Test
    fun forgottenFactsAreExcluded() {
        memory.saveFact("телефон основной", "Samsung")
        memory.saveFact("телефон запасной", "Pixel")
        memory.addForgottenTerms(listOf("key:телефон основной", "pixel"))
        assertEquals(2, memory.getFacts().size)
        assertTrue(AliceMemoryIntelligence(memory).selectRelevant("телефон").isEmpty())
    }

    @Test
    fun resultLimitIsEnforced() {
        repeat(55) { memory.saveFact("телефон $it", "модель $it") }
        val search = AliceMemoryIntelligence(memory)
        assertEquals(2, search.selectRelevant("телефон", 2).size)
        assertEquals(50, search.selectRelevant("телефон", 100).size)
        assertTrue(search.selectRelevant("телефон", 0).isEmpty())
    }

    @Test
    fun factSurvivesReopeningDatabase() {
        val id = memory.saveFact("телефон", "Samsung", 75)
        assertTrue(id > 0)
        memory.close()
        memory = AliceMemory(context)
        val fact = memory.getFacts().single()
        assertEquals(id, fact.id)
        assertEquals("Samsung", fact.value)
        assertEquals(75, fact.importance)
    }

    @Test
    fun personalQuestionsRetrieveMatchingFacts() {
        memory.saveFact("имя", "Тестовое имя")
        memory.saveFact("возраст", "27")
        memory.saveFact("телефон", "TestDevice")
        memory.saveFact("профессия", "Инженер")
        val search = AliceMemoryIntelligence(memory)
        mapOf(
            "Как меня зовут?" to "имя",
            "What is my name?" to "имя",
            "Сколько мне лет?" to "возраст",
            "Какой у меня смартфон?" to "телефон",
            "Какая у меня профессия?" to "профессия"
        ).forEach { (query, key) ->
            assertEquals(query, key, search.selectRelevant(query).first().key)
        }
    }

    @Test
    fun intentRespectsForgottenTermsAfterReopening() {
        memory.saveFact("телефон основной", "TestDevice")
        memory.saveFact("телефон запасной", "OtherDevice")
        memory.addForgottenTerms(listOf("key:телефон основной", "otherdevice"))
        memory.close()
        memory = AliceMemory(context)
        assertEquals(2, memory.getFacts().size)
        assertTrue(AliceMemoryIntelligence(memory)
            .selectRelevant("Какой у меня смартфон?").isEmpty())
    }

    @Test
    fun unknownIntentKeepsLexicalSearchAndEmptyDatabaseReturnsNothing() {
        val search = AliceMemoryIntelligence(memory)
        assertTrue(search.selectRelevant("Как меня зовут?").isEmpty())
        memory.saveFact("книга", "Тестовый роман")
        assertEquals("книга", search.selectRelevant("книги").single().key)
    }
}
