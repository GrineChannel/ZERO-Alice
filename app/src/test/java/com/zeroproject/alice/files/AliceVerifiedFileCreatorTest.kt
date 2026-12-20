package com.zeroproject.alice.files

import org.junit.Assert.*
import org.junit.Test

class AliceVerifiedFileCreatorTest {
    @Test fun exactReadbackConfirmsCreation() {
        val files = mutableMapOf<String, String>()
        val creator = AliceVerifiedFileCreator(
            writeNew = { path, text -> check(path !in files); files[path] = text },
            readText = { files.getValue(it) }
        )
        assertEquals(AliceVerifiedFileCreator.Result.VERIFIED, creator.create("a.txt", "Привет\n"))
        assertEquals("Привет\n", files["a.txt"])
    }

    @Test fun existingFileIsNotOverwritten() {
        val files = mutableMapOf("a.txt" to "original")
        var read = false
        val creator = AliceVerifiedFileCreator(
            writeNew = { path, text -> check(path !in files); files[path] = text },
            readText = { read = true; files.getValue(it) }
        )
        assertEquals(AliceVerifiedFileCreator.Result.STOPPED, creator.create("a.txt", "replacement"))
        assertEquals("original", files["a.txt"])
        assertFalse(read)
    }

    @Test fun mismatchedReadbackDoesNotClaimSuccess() {
        var writes = 0
        val creator = AliceVerifiedFileCreator(
            writeNew = { _, _ -> writes++ },
            readText = { "partial" }
        )
        assertEquals(AliceVerifiedFileCreator.Result.NOT_VERIFIED, creator.create("a.txt", "complete"))
        assertEquals(1, writes)
    }

    @Test fun missingReadbackDoesNotReplayWrite() {
        var writes = 0
        val creator = AliceVerifiedFileCreator(
            writeNew = { _, _ -> writes++ },
            readText = { error("Unavailable") }
        )
        assertEquals(AliceVerifiedFileCreator.Result.NOT_VERIFIED, creator.create("a.txt", "data"))
        assertEquals(1, writes)
    }

    @Test fun emptyFileIsValidWhenReadbackMatches() {
        val creator = AliceVerifiedFileCreator(writeNew = { _, _ -> }, readText = { "" })
        assertEquals(AliceVerifiedFileCreator.Result.VERIFIED, creator.create("empty.txt", ""))
    }
}
