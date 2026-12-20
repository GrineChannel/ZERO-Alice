package com.zeroproject.alice.files

import com.zeroproject.alice.ai.AliceActionStatus
import com.zeroproject.alice.ai.AliceAgentAction
import com.zeroproject.alice.ai.AliceCapability
import com.zeroproject.alice.ai.AliceCoreApi
import com.zeroproject.alice.ai.AliceRunStatus
import com.zeroproject.alice.ai.AliceToolDescriptor
import com.zeroproject.alice.ai.AliceToolHandler
import com.zeroproject.alice.ai.AliceToolPermission
import com.zeroproject.alice.ai.AliceToolRegistry
import com.zeroproject.alice.ai.AliceToolResult

/**
 * Adapter for an explicit user command to create a new workspace file.
 * The caller must pass the exact requested path and content. Model responses
 * must never call this adapter as commands. The handler cannot replace files.
 */
internal class AliceVerifiedFileCreator(
    private val writeNew: (String, String) -> Unit,
    private val readText: (String) -> String
) {
    enum class Result { VERIFIED, NOT_VERIFIED, STOPPED }

    fun create(path: String, content: String): Result {
        // This action and its implementation are bound to this exact request.
        val action = AliceAgentAction("workspace.create", "$path :: $content")
        val registry = AliceToolRegistry().apply {
            register(AliceToolDescriptor(
                action.toolId, "Create a new private workspace file",
                AliceToolPermission.USER_APPROVAL, setOf(AliceCapability.PROGRAMMING)
            ))
        }
        val core = AliceCoreApi(registry, setOf(action.toolId))
        core.registerHandler(object : AliceToolHandler {
            override val id = action.toolId
            override fun execute(input: String): AliceToolResult {
                if (input != action.input) return AliceToolResult.Rejected("Request changed")
                writeNew(path, content)
                return AliceToolResult.Success("created")
            }
        })
        val result = core.createToolRun(listOf(action)).run(
            // The explicit create command authorizes only this specific call.
            approve = { it == action },
            verify = { attempted, output ->
                attempted == action && output == "created" && try {
                    readText(path) == content
                } catch (_: Exception) {
                    false
                }
            }
        )
        return when {
            result.status == AliceRunStatus.COMPLETED -> Result.VERIFIED
            result.receipts.singleOrNull()?.status == AliceActionStatus.UNVERIFIED -> Result.NOT_VERIFIED
            else -> Result.STOPPED
        }
    }
}
