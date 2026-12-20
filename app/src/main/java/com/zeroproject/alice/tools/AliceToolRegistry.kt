package com.zeroproject.alice.tools

import com.zeroproject.alice.device.AliceDeviceActions
import com.zeroproject.alice.files.AliceWorkspace
import com.zeroproject.alice.files.AliceFileRevision
import com.zeroproject.alice.files.AliceVerifiedFileCreator
import com.zeroproject.alice.tasks.AliceTaskCommands

/**
 * Only explicit user commands can invoke tools. Model output is never
 * treated as an instruction. File access is limited to the private workspace.
 */
class AliceToolRegistry(
    private val deviceActions: AliceDeviceActions,
    private val workspace: AliceWorkspace? = null,
    private val taskCommands: AliceTaskCommands? = null,
    private val fileRevision: AliceFileRevision? = null
) {
    data class Tool(
        val id: String,
        val title: String,
        val category: String
    )

    data class Result(
        val handled: Boolean,
        val succeeded: Boolean,
        val message: String
    )

    fun availableTools(): List<Tool> =
        deviceActions.availableActions().map {
            Tool(it.id, it.title, "device")
        } + listOf(
            Tool("workspace_list", "Показать файлы Элис", "files"),
            Tool("workspace_mkdir", "Создать папку Элис", "files"),
            Tool("workspace_write", "Создать текстовый файл Элис", "files"),
            Tool("workspace_read", "Прочитать файл Элис", "files")
        )

    fun executeUserCommand(text: String): Result {
        taskCommands?.handle(text)?.let {
            return Result(true, true, it)
        }
        val command = text.trim()
        val lower = command.lowercase()

        if (lower.startsWith("предпросмотр замены элис ") ||
            lower.startsWith("замени файл элис ")) {
            val preview = lower.startsWith("предпросмотр замены элис ")
            val prefix = if (preview) "предпросмотр замены элис " else "замени файл элис "
            val argument = command.substring(prefix.length)
            val separator = argument.indexOf(" :: ")
            if (separator < 1) {
                return Result(true, false, "Формат: ${prefix}путь/имя.txt :: новый текст")
            }
            val path = argument.substring(0, separator).trim()
            val replacement = argument.substring(separator + 4)
            return try {
                val editor = fileRevision ?: return Result(true, false, "Редактор недоступен")
                val reply = if (preview) editor.preview(path, replacement)
                    else editor.replace(path, replacement)
                Result(true, true, reply)
            } catch (error: Exception) {
                Result(true, false, "Ошибка редактирования: ${error.message}")
            }
        }

        if (lower.startsWith("откати файл элис ")) {
            val path = command.substring("откати файл элис ".length).trim()
            return try {
                val editor = fileRevision ?: return Result(true, false, "Редактор недоступен")
                Result(true, true, editor.undo(path))
            } catch (error: Exception) {
                Result(true, false, "Ошибка отката: ${error.message}")
            }
        }

        if (lower == "покажи файлы элис" || lower == "список файлов элис") {
            return withWorkspace { space ->
                val entries = space.list()
                if (entries.isEmpty()) {
                    "Рабочая папка Элис пока пуста."
                } else {
                    "Файлы Элис:\n" + entries.take(50).joinToString("\n") {
                        (if (it.directory) "📁 " else "📄 ") + it.path
                    }
                }
            }
        }

        if (lower.startsWith("создай папку элис ")) {
            val path = command.substring("создай папку элис ".length).trim()
            return withWorkspace { space ->
                if (space.createDirectory(path)) "Папка создана: $path"
                else "Не удалось создать папку: $path"
            }
        }

        if (lower.startsWith("прочитай файл элис ")) {
            val path = command.substring("прочитай файл элис ".length).trim()
            return withWorkspace { space ->
                "Содержимое $path:\n" + space.readText(path).take(4000)
            }
        }

        if (lower.startsWith("создай файл элис ")) {
            val argument = command.substring("создай файл элис ".length)
            val separator = argument.indexOf(" :: ")
            if (separator < 1) {
                return Result(true, false, "Формат: создай файл элис путь/имя.txt :: текст")
            }
            val path = argument.substring(0, separator).trim()
            val content = argument.substring(separator + 4)
            val space = workspace ?: return Result(true, false, "Файловый модуль недоступен")
            return when (space.createVerifiedText(path, content)) {
                AliceVerifiedFileCreator.Result.VERIFIED -> Result(true, true, "Файл создан и проверен: $path")
                AliceVerifiedFileCreator.Result.NOT_VERIFIED -> Result(true, false, "Содержимое файла не подтверждено: $path. Проверь файл.")
                AliceVerifiedFileCreator.Result.STOPPED -> Result(true, false, "Создание файла не подтверждено: $path. Проверь путь и наличие файла перед повтором.")
            }
        }

        val id = deviceActions.resolveCommand(text)
            ?: return Result(false, false, "")
        val tool = availableTools().firstOrNull { it.id == id }
            ?: return Result(false, false, "")
        val success = deviceActions.execute(tool.id)
        return Result(
            handled = true,
            succeeded = success,
            message = if (success) "Открываю: ${tool.title}."
            else "Не удалось выполнить: ${tool.title}."
        )
    }

    private inline fun withWorkspace(action: (AliceWorkspace) -> String): Result {
        val space = workspace ?: return Result(true, false, "Файловый модуль недоступен")
        return try {
            Result(true, true, action(space))
        } catch (error: Exception) {
            Result(true, false, "Ошибка работы с файлами: ${error.message}")
        }
    }
}
