package com.zeroproject.alice.tasks

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zeroproject.alice.files.AliceWorkspace
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AliceGeneratedTasksTest {
    private lateinit var directory: File
    private lateinit var context: Context
    private lateinit var workspace: AliceWorkspace

    @Before fun setup() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        directory = File(base.cacheDir, "generated-task-test-" + UUID.randomUUID())
        check(directory.mkdirs())
        context = object : ContextWrapper(base) {
            override fun getFilesDir(): File = directory
        }
        workspace = AliceWorkspace(context)
    }

    @After fun cleanup() { directory.deleteRecursively() }

    @Test fun reviewThenPersistAndResumeAcrossStoreInstances() {
        val store = AliceTaskStore(context)
        val task = store.createGenerated("notes", listOf("создай папку элис notes", "создай файл элис notes/a.txt :: hello\n "))
        val id = task.id
        val executor = AliceTaskExecutor(store, workspace)
        assertEquals("review_required", AliceTaskStore(context).list().single().status)
        executor.executeNext(id)
        assertTrue(workspace.list().isEmpty())
        assertNull(store.advance(id))
        val commands = AliceTaskCommands(store, executor)
        assertTrue(commands.handle("покажи план элис ${id.take(8)}")!!.contains("hello\\n "))
        assertTrue(commands.handle("утверди план элис ${id.take(8)}")!!.contains("утверждён"))
        executor.executeNext(id)
        assertEquals(1, AliceTaskStore(context).list().single().completedSteps)
        val restored = AliceTaskStore(context)
        AliceTaskExecutor(restored, workspace).executeNext(id)
        assertEquals("completed", restored.list().single().status)
        assertEquals("hello\n ", workspace.readText("notes/a.txt"))
    }

    @Test fun interruptedWriteIsVerifiedWithoutRepeatingIt() {
        val store = AliceTaskStore(context)
        val task = store.createGenerated("file", listOf("создай файл элис a.txt :: data"))
        store.approveGenerated(task.id)
        assertNotNull(store.beginGeneratedStep(task.id, 0))
        workspace.writeText("a.txt", "data")
        val restored = AliceTaskStore(context)
        assertEquals(1, restored.recoverInterrupted())
        assertEquals("interrupted", restored.list().single().status)
        AliceTaskExecutor(restored, workspace).reconcileGenerated(task.id)
        assertEquals("completed", restored.list().single().status)
        assertEquals("data", workspace.readText("a.txt"))
    }

    @Test fun absentResultCanResumeButConflictDoesNotOverwrite() {
        val store = AliceTaskStore(context)
        val absent = store.createGenerated("file", listOf("создай файл элис missing.txt :: data"))
        store.approveGenerated(absent.id)
        store.beginGeneratedStep(absent.id, 0)
        val conflict = store.createGenerated("conflict", listOf("создай файл элис conflict.txt :: wanted"))
        workspace.writeText("conflict.txt", "original")
        store.approveGenerated(conflict.id)
        store.beginGeneratedStep(conflict.id, 0)
        assertEquals(2, store.recoverInterrupted())
        val executor = AliceTaskExecutor(store, workspace)
        executor.reconcileGenerated(absent.id)
        executor.executeNext(absent.id)
        executor.reconcileGenerated(conflict.id)
        executor.executeNext(conflict.id)
        val states = store.list().associateBy { it.id }
        assertEquals("completed", states.getValue(absent.id).status)
        assertEquals("interrupted", states.getValue(conflict.id).status)
        assertEquals("data", workspace.readText("missing.txt"))
        assertEquals("original", workspace.readText("conflict.txt"))
    }

    @Test fun legacyPlansRemainReadableAndAdvance() {
        File(directory, "alice_tasks.json").writeText("""[{"id":"legacy","goal":"old","steps":["first","second"],"completedSteps":0,"status":"planned","updatedAt":1}]""")
        val store = AliceTaskStore(context)
        assertFalse(store.list().single().generated)
        assertEquals(1, store.advance("legacy")!!.completedSteps)
        assertEquals(1, AliceTaskStore(context).list().single().completedSteps)
    }

    @Test fun persistedClaimPreventsDuplicateExecutionAndCancelledProgress() {
        val first = AliceTaskStore(context)
        val second = AliceTaskStore(context)
        val task = first.createGenerated("folder", listOf("создай папку элис a"))
        first.approveGenerated(task.id)
        assertNotNull(first.beginGeneratedStep(task.id, 0))
        assertNull(second.beginGeneratedStep(task.id, 0))
        second.cancel(task.id)
        assertNull(first.finishGeneratedStep(task.id, 0, true))
        assertEquals("cancelled", first.list().single().status)
        assertEquals(0, first.list().single().completedSteps)
    }
}
