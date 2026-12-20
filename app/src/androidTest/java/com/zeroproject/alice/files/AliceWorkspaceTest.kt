package com.zeroproject.alice.files

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class AliceWorkspaceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val workspace = AliceWorkspace(context)
    private val path = "test-" + UUID.randomUUID().toString() + ".txt"

    @After fun cleanup() {
        workspace.delete(path)
    }

    @Test fun writeAndReadUtf8Exactly() {
        val content = "Привет, Элис!\n"
        workspace.writeText(path, content)
        assertEquals(content, workspace.readText(path))
    }

    @Test fun newFileCannotOverwriteExistingFile() {
        workspace.writeText(path, "original")
        try {
            workspace.writeText(path, "replacement")
            fail("Expected overwrite rejection")
        } catch (_: IllegalArgumentException) {
            assertEquals("original", workspace.readText(path))
        }
    }

    @Test fun directoryTraversalIsRejected() {
        try {
            workspace.writeText("../$path", "outside")
            fail("Expected workspace boundary rejection")
        } catch (_: SecurityException) {
            assertFalse(java.io.File(context.filesDir, path).exists())
        }
    }

    @Test fun concurrentCreatesHaveOnlyOneWinner() {
        val pool = Executors.newFixedThreadPool(2)
        val start = CountDownLatch(1)
        try {
            val attempts = listOf("first", "second").map { content ->
                pool.submit<Boolean> {
                    check(start.await(5, TimeUnit.SECONDS))
                    try {
                        workspace.writeText(path, content)
                        true
                    } catch (_: IllegalArgumentException) {
                        false
                    } catch (_: java.nio.file.FileAlreadyExistsException) {
                        false
                    }
                }
            }
            start.countDown()
            val successes = attempts.map { it.get(10, TimeUnit.SECONDS) }
            assertEquals(1, successes.count { it })
            assertEquals(if (successes[0]) "first" else "second", workspace.readText(path))
        } finally {
            pool.shutdownNow()
        }
    }
}
