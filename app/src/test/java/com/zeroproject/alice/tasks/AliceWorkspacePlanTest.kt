package com.zeroproject.alice.tasks

import com.zeroproject.alice.ai.AliceAgentAction
import com.zeroproject.alice.ai.AliceTextModel
import org.junit.Assert.*
import org.junit.Test

class AliceWorkspacePlanTest {
    private fun mkdir(path: String) = AliceAgentAction("workspace.mkdir", path)
    private fun create(input: String) = AliceAgentAction("workspace.create", input)

    @Test fun exactCommandsPreserveTextEscapesAndTrailingWhitespace() {
        val commands = requireNotNull(AliceWorkspacePlanCodec.commands(listOf(
            mkdir("проект"), create("проект/a.txt :: Привет\\nмир\\t ")
        )))
        assertEquals(AliceWorkspaceStep.Directory("проект"), AliceWorkspacePlanCodec.parse(commands[0]))
        assertEquals(AliceWorkspaceStep.File("проект/a.txt", "Привет\nмир\t "), AliceWorkspacePlanCodec.parse(commands[1]))
        assertTrue(AliceWorkspacePlanCodec.visible(commands[1]).endsWith("Привет\\nмир\\t "))
    }

    @Test fun invalidPathsRejectEntirePlan() {
        for (path in listOf("../a", "project/../a", "/sdcard/a", "a//b", "C:\\a", "a\\b", "a/.", "a /b", "a::b")) {
            assertNull(AliceWorkspacePlanCodec.commands(listOf(mkdir("safe"), mkdir(path))))
        }
    }

    @Test fun unknownToolAndWrongArgumentsRejected() {
        assertNull(AliceWorkspacePlanCodec.commands(listOf(AliceAgentAction("workspace.delete", "a"))))
        assertNull(AliceWorkspacePlanCodec.commands(listOf(create("a.txt"))))
        assertNull(AliceWorkspacePlanCodec.commands(listOf(create("a.txt :: bad\\q"))))
    }

    @Test fun duplicateTargetsAndFileAncestorsRejected() {
        assertNull(AliceWorkspacePlanCodec.commands(listOf(mkdir("a"), create("a :: data"))))
        assertNull(AliceWorkspacePlanCodec.commands(listOf(create("a :: data"), mkdir("a/b"))))
        assertNull(AliceWorkspacePlanCodec.commands(listOf(mkdir("a/b"), create("a :: data"))))
    }

    @Test fun emptyFileAndSeparatorInContentSupported() {
        val commands = requireNotNull(AliceWorkspacePlanCodec.commands(listOf(
            create("empty.txt :: "), create("text.txt :: a :: b | c")
        )))
        assertEquals(AliceWorkspaceStep.File("empty.txt", ""), AliceWorkspacePlanCodec.parse(commands[0]))
        assertEquals(AliceWorkspaceStep.File("text.txt", "a :: b | c"), AliceWorkspacePlanCodec.parse(commands[1]))
    }

    @Test fun modelGeneratesProposalForHostWithoutExecuting() {
        var proposal: AliceWorkspaceModelPlanner.Result? = null
        val planner = AliceWorkspaceModelPlanner(object : AliceTextModel {
            override fun isReady() = true
            override fun generate(prompt: String, onResult: (String) -> Unit, onError: () -> Unit) {
                assertTrue(prompt.contains("workspace.create"))
                assertTrue(prompt.contains("notes"))
                onResult("workspace.mkdir | notes\nworkspace.create | notes/a.txt :: hello")
            }
        })
        planner.plan("notes") { proposal = it }
        assertEquals(AliceWorkspaceModelPlanner.Result.Proposed(listOf(
            "создай папку элис notes", "создай файл элис notes/a.txt :: hello"
        )), proposal)
    }

    @Test fun modelProposalWithUnsafePathFails() {
        var proposal: AliceWorkspaceModelPlanner.Result? = null
        val planner = AliceWorkspaceModelPlanner(object : AliceTextModel {
            override fun isReady() = true
            override fun generate(prompt: String, onResult: (String) -> Unit, onError: () -> Unit) =
                onResult("workspace.create | ../secret :: hello")
        })
        planner.plan("notes") { proposal = it }
        assertTrue(proposal is AliceWorkspaceModelPlanner.Result.Failed)
    }
}
