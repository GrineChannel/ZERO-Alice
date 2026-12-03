
package com.zeroproject.alice.memory

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class AliceMessage(
    val id: Long,
    val role: String,
    val content: String,
    val timestamp: Long
)

data class AliceFact(
    val id: Long,
    val key: String,
    val value: String,
    val timestamp: Long,
    val importance: Int = 50
)

class AliceMemory(context: Context) {

    private val helper = MemoryDatabase(context.applicationContext)

    // Сохранение сообщения в историю.

    fun saveMessage(role: String, content: String): Long {
        if (role.isBlank() || content.isBlank()) return -1

        val values = ContentValues().apply {
            put("role", role)
            put("content", content)
            put("timestamp", System.currentTimeMillis())
        }

        return helper.writableDatabase.insert(
            "messages",
            null,
            values
        )
    }

    // Возвращаем последние сообщения в хронологическом порядке.
    // Ранее запрос id ASC с LIMIT возвращал самые старые записи,
    // поэтому новые сообщения пропадали из контекста после 5000 записей.
    fun getMessages(limit: Int = 500): List<AliceMessage> {
        val result = mutableListOf<AliceMessage>()

        val cursor = helper.readableDatabase.query(
            "messages",
            null,
            null,
            null,
            null,
            null,
            "id DESC",
            limit.coerceIn(1, 5000).toString()
        )

        cursor.use {
            while (it.moveToNext()) {
                result.add(
                    AliceMessage(
                        id = it.getLong(it.getColumnIndexOrThrow("id")),
                        role = it.getString(it.getColumnIndexOrThrow("role")),
                        content = it.getString(it.getColumnIndexOrThrow("content")),
                        timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp"))
                    )
                )
            }
        }

        result.reverse()
        return result
    }

    // Очистка истории переписки.

    fun clearHistory() {
        helper.writableDatabase.delete(
            "messages",
            null,
            null
        )
    }

    // Search the complete on-device message history without loading it all.
    fun hasMessageContaining(term: String): Boolean {
        val needle = term.trim()
        if (needle.length < 4) return false
        helper.readableDatabase.query(
            "messages", arrayOf("content"), null, null, null, null, null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getString(0).contains(needle, ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    // Remove old messages containing an explicitly forgotten fact value.
    // The whole message is removed to avoid retaining partial private text.
    fun deleteMessagesContaining(terms: Collection<String>): Int {
        val normalized = terms.map { it.trim() }
            .filter { it.length >= 3 && !it.startsWith("key:", ignoreCase = true) }
            .distinct()
        if (normalized.isEmpty()) return 0

        val db = helper.writableDatabase
        val ids = mutableListOf<Long>()
        db.beginTransaction()
        try {
            db.query("messages", arrayOf("id", "content"),
                null, null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val content = cursor.getString(1)
                    if (normalized.any { content.contains(it, ignoreCase = true) }) {
                        ids.add(cursor.getLong(0))
                    }
                }
            }
            for (id in ids) {
                db.delete("messages", "id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return ids.size
    }

    // Сохранение или обновление факта.

    fun saveFact(key: String, value: String): Long = saveFact(key, value, null)

    // Explicit scores are persisted atomically with the fact; null preserves existing scores.
    fun saveFact(key: String, value: String, importance: Int?): Long {
        if (key.isBlank() || value.isBlank()) return -1
        require(importance == null || importance in 0..100)

        val values = ContentValues().apply {
            put("fact_key", key)
            put("fact_value", value)
            put("timestamp", System.currentTimeMillis())
            if (importance != null) put("importance", importance)
        }

        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            // Update in place to preserve the identity of an existing fact.
            val existingId = db.query(
                "facts", arrayOf("id"), "fact_key = ?",
                arrayOf(key), null, null, null
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else null
            }

            val id = if (existingId != null) {
                val updated = db.update("facts", values, "id = ?", arrayOf(existingId.toString()))
                if (updated == 1) existingId else -1L
            } else {
                db.insert("facts", null, values)
            }

            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    // Получение всех сохранённых фактов.

    fun getFacts(): List<AliceFact> = readFacts("id ASC", null)

    fun getImportantFacts(limit: Int = 50): List<AliceFact> =
        readFacts("importance DESC, timestamp DESC, id DESC", limit.coerceIn(1, 5000).toString())

    fun setFactImportance(id: Long, importance: Int): Boolean {
        require(importance in 0..100)
        val values = ContentValues().apply { put("importance", importance) }
        return helper.writableDatabase.update("facts", values, "id = ?", arrayOf(id.toString())) > 0
    }

    private fun readFacts(order: String, limit: String?): List<AliceFact> {
        val result = mutableListOf<AliceFact>()

        val cursor = helper.readableDatabase.query(
            "facts",
            null,
            null,
            null,
            null,
            null,
            order,
            limit
        )

        cursor.use {
            while (it.moveToNext()) {
                result.add(
                    AliceFact(
                        id = it.getLong(
                            it.getColumnIndexOrThrow("id")
                        ),
                        key = it.getString(
                            it.getColumnIndexOrThrow("fact_key")
                        ),
                        value = it.getString(
                            it.getColumnIndexOrThrow("fact_value")
                        ),
                        timestamp = it.getLong(
                            it.getColumnIndexOrThrow("timestamp")
                        ),
                        importance = it.getInt(it.getColumnIndexOrThrow("importance"))
                    )
                )
            }
        }

        return result
    }

    // Удаление одного факта.

    fun deleteFact(id: Long) {
        helper.writableDatabase.delete(
            "facts",
            "id = ?",
            arrayOf(id.toString())
        )
    }

    // Полная очистка долговременной памяти.

    fun clearFacts() {
        helper.writableDatabase.delete(
            "facts",
            null,
            null
        )
    }

    fun getForgottenTerms(): List<String> {
        val terms = mutableListOf<String>()
        helper.readableDatabase.query(
            "forgotten_terms", arrayOf("term"),
            null, null, null, null, "id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) terms.add(cursor.getString(0))
        }
        return terms
    }

    fun addForgottenTerms(terms: Collection<String>) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            for (term in terms) {
                val normalized = term.trim().lowercase()
                if (normalized.length < 3 || normalized.length > 500) continue
                val values = ContentValues().apply { put("term", normalized) }
                db.insertWithOnConflict(
                    "forgotten_terms", null, values, SQLiteDatabase.CONFLICT_IGNORE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // Explicit permission to remember a fact again removes its matching blocks.
    fun allowFactAgain(key: String, value: String) {
        val db = helper.writableDatabase
        val keyBlock = "key:" + key.trim().lowercase()
        val normalizedValue = value.trim().lowercase()
        db.beginTransaction()
        try {
            db.delete(
                "forgotten_terms",
                "term = ? OR term = ?",
                arrayOf(keyBlock, normalizedValue)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearForgottenTerms() {
        helper.writableDatabase.delete("forgotten_terms", null, null)
    }

    // Закрытие базы данных.

    fun close() {
        helper.close()
    }

    // SQLite база данных.

    private class MemoryDatabase(context: Context) :
        SQLiteOpenHelper(
            context,
            "alice_memory.db",
            null,
            3
        ) {

        override fun onCreate(db: SQLiteDatabase) {

            db.execSQL(
                """
                CREATE TABLE messages (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    role TEXT NOT NULL,
                    content TEXT NOT NULL,
                    timestamp INTEGER NOT NULL
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE facts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    fact_key TEXT NOT NULL UNIQUE,
                    fact_value TEXT NOT NULL,
                    timestamp INTEGER NOT NULL,
                    importance INTEGER NOT NULL DEFAULT 50 CHECK (importance BETWEEN 0 AND 100)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE TABLE forgotten_terms (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "term TEXT NOT NULL UNIQUE)"
            )
        }

        override fun onUpgrade(
            db: SQLiteDatabase,
            oldVersion: Int,
            newVersion: Int
        ) {
            if (oldVersion < 2) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS forgotten_terms (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "term TEXT NOT NULL UNIQUE)"
                )
            }
            if (oldVersion < 3) {
                db.execSQL("ALTER TABLE facts ADD COLUMN importance INTEGER NOT NULL DEFAULT 50 CHECK (importance BETWEEN 0 AND 100)")
            }
        }
    }
}
