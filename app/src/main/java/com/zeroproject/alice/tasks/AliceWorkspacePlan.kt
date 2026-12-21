package com.zeroproject.alice.tasks

import com.zeroproject.alice.ai.AliceAgentAction
import com.zeroproject.alice.ai.AliceCapability
import com.zeroproject.alice.ai.AliceCoreApi
import com.zeroproject.alice.ai.AlicePlanError
import com.zeroproject.alice.ai.AlicePlanResult
import com.zeroproject.alice.ai.AliceTextModel
import com.zeroproject.alice.ai.AliceToolDescriptor
import com.zeroproject.alice.ai.AliceToolPermission
import com.zeroproject.alice.ai.AliceToolRegistry

internal sealed class AliceWorkspaceStep {
    abstract val path: String
    data class Directory(override val path: String) : AliceWorkspaceStep()
    data class File(override val path: String, val content: String) : AliceWorkspaceStep()
}

/** Only new private directories and files are supported in model proposals. */
internal object AliceWorkspacePlanCodec {
    private const val MKDIR = "создай папку элис "
    private const val CREATE = "создай файл элис "
    private val segment = Regex("[\\p{L}\\p{N}._ -]+")

    private fun validPath(path: String): Boolean =
        path.length in 1..240 && path.split('/').all {
            it.isNotBlank() && it == it.trim() && it != "." && it != ".." && segment.matches(it)
        }

    private fun decodeText(text: String): String? {
        val output = StringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i++]
            if (ch != '\\') {
                output.append(ch)
            } else {
                if (i == text.length) return null
                output.append(when (text[i++]) {
                    'n' -> '\n'
                    't' -> '\t'
                    '\\' -> '\\'
                    else -> return null
                })
            }
        }
        return output.toString()
    }

    fun commands(actions: List<AliceAgentAction>): List<String>? {
        if (actions.size !in 1..8) return null
        val commands = mutableListOf<String>()
        val targets = mutableMapOf<String, AliceWorkspaceStep>()
        for (action in actions) {
            val command = when (action.toolId) {
                "workspace.mkdir" -> MKDIR + action.input
                "workspace.create" -> {
                    val separator = action.input.indexOf(" :: ")
                    if (separator <= 0) return null
                    val path = action.input.substring(0, separator)
                    val content = decodeText(action.input.substring(separator + 4)) ?: return null
                    CREATE + path + " :: " + content
                }
                else -> return null
            }
            val step = parse(command) ?: return null
            if (step.path in targets) return null
            // A proposed file cannot also contain descendant targets.
            if (targets.values.any { previous ->
                    (previous is AliceWorkspaceStep.File && step.path.startsWith(previous.path + "/")) ||
                        (step is AliceWorkspaceStep.File && previous.path.startsWith(step.path + "/"))
                }) return null
            targets[step.path] = step
            commands.add(command)
        }
        return commands.toList()
    }

    fun parse(command: String): AliceWorkspaceStep? {
        if (command.length > 2000) return null
        if (command.startsWith(MKDIR)) {
            val path = command.substring(MKDIR.length)
            return if (validPath(path)) AliceWorkspaceStep.Directory(path) else null
        }
        if (command.startsWith(CREATE)) {
            val args = command.substring(CREATE.length)
            val index = args.indexOf(" :: ")
            if (index <= 0) return null
            val path = args.substring(0, index)
            return if (validPath(path)) AliceWorkspaceStep.File(path, args.substring(index + 4)) else null
        }
        return null
    }

    // Show exact text, including trailing whitespace and literal escape sequences.
    fun visible(command: String): String = command.replace("\\", "\\\\")
        .replace("\n", "\\n").replace("\t", "\\t").replace("\r", "\\r")
}

internal class AliceWorkspaceModelPlanner(localModel: AliceTextModel) {
    private val registry = AliceToolRegistry().apply {
        register(AliceToolDescriptor(
            "workspace.mkdir", "Создание новой папки. Аргумент: относительный путь, например project/docs",
            AliceToolPermission.USER_APPROVAL, setOf(AliceCapability.PROGRAMMING)
        ))
        register(AliceToolDescriptor(
            "workspace.create", "Создание нового текстового файла без перезаписи. Аргумент: путь :: текст. Для переноса строки используй \\n, для обратной косой черты \\\\.",
            AliceToolPermission.USER_APPROVAL, setOf(AliceCapability.PROGRAMMING)
        ))
    }
    private val core = AliceCoreApi(registry, localModel = localModel)

    sealed class Result {
        data class Proposed(val commands: List<String>) : Result()
        data class Failed(val message: String) : Result()
    }

    fun plan(goal: String, onComplete: (Result) -> Unit) {
        core.suggestActions(goal, registry.all().map { it.id }.toSet()) { result ->
            onComplete(when (result) {
                is AlicePlanResult.Proposed -> {
                    val commands = AliceWorkspacePlanCodec.commands(result.actions)
                    if (commands == null) Result.Failed("План содержит недопустимые или конфликтующие пути/аргументы.")
                    else Result.Proposed(commands)
                }
                is AlicePlanResult.Failure -> Result.Failed(when (result.error) {
                    AlicePlanError.EMPTY_GOAL, AlicePlanError.INVALID_GOAL -> "Укажи цель длиной до 2000 символов."
                    AlicePlanError.NO_TOOLS -> "Инструменты планировщика недоступны."
                    AlicePlanError.MODEL_ERROR -> "Локальная модель не смогла сформировать план."
                    AlicePlanError.INVALID_OUTPUT -> "Модель вернула неподдерживаемый формат. Попробуй уточнить цель."
                    AlicePlanError.UNSUPPORTED_GOAL -> "Эта цель пока недоступна планировщику файлов и папок."
                })
            })
        }
    }
}
