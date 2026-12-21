package com.zeroproject.alice.files

import android.content.Context
import com.zeroproject.alice.tasks.AliceWorkspaceTargetState
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardOpenOption

/**
 * App-private workspace. Never resolves paths outside this directory.
 * File operations are synchronous; callers should use a background thread
 * for large files.
 */
class AliceWorkspace(context: Context) {
    private val root = File(context.filesDir, "alice_workspace").canonicalFile

    init {
        if (!root.isDirectory && !root.mkdirs()) {
            throw IOException("Не удалось создать рабочую папку Элис")
        }
    }

    data class Entry(
        val path: String,
        val directory: Boolean,
        val sizeBytes: Long
    )

    fun rootPath(): String = root.absolutePath

    private fun resolve(relativePath: String): File {
        val name = relativePath.trim().replace('\\', '/')
        if (name.isEmpty() || name.startsWith('/')) {
            throw IllegalArgumentException("Требуется относительный путь")
        }
        val target = File(root, name).canonicalFile
        if (target == root || !target.toPath().startsWith(root.toPath())) {
            throw SecurityException("Путь выходит за пределы рабочей папки")
        }
        return target
    }

    fun list(relativeDirectory: String = ""): List<Entry> {
        val directory = if (relativeDirectory.isBlank()) root else resolve(relativeDirectory)
        if (!directory.isDirectory) return emptyList()
        return directory.listFiles().orEmpty().map {
            Entry(root.toPath().relativize(it.toPath()).toString(), it.isDirectory, it.length())
        }.sortedWith(compareByDescending<Entry> { it.directory }.thenBy { it.path })
    }

    fun readText(path: String, maxBytes: Long = 1024L * 1024L): String {
        val file = resolve(path)
        require(file.isFile) { "Файл не найден" }
        require(file.length() <= maxBytes) { "Файл слишком большой" }
        return file.readText(Charsets.UTF_8)
    }

    fun writeText(path: String, content: String, overwrite: Boolean = false): Entry {
        val file = resolve(path)
        require(overwrite || !file.exists()) { "Файл уже существует" }
        val bytes = content.toByteArray(Charsets.UTF_8)
        require(bytes.size <= 1024 * 1024) {
            "Превышен лимит размера текстового файла"
        }
        val parent = file.parentFile ?: throw IOException("Нет родительской папки")
        if (!parent.isDirectory && !parent.mkdirs()) {
            throw IOException("Не удалось создать папку")
        }
        if (overwrite) {
            file.writeText(content, Charsets.UTF_8)
        } else {
            // CREATE_NEW is atomic with respect to another creator of the same path.
            Files.newOutputStream(file.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
                .use { it.write(bytes) }
        }
        return Entry(path, false, file.length())
    }

    internal fun createVerifiedText(path: String, content: String): AliceVerifiedFileCreator.Result =
        AliceVerifiedFileCreator(
            writeNew = { name, text -> writeText(name, text, overwrite = false) },
            readText = { name -> readText(name) }
        ).create(path, content)

    internal fun inspectDirectory(path: String): AliceWorkspaceTargetState {
        val file = resolve(path)
        return when {
            file.isDirectory -> AliceWorkspaceTargetState.MATCH
            !file.exists() -> AliceWorkspaceTargetState.ABSENT
            else -> AliceWorkspaceTargetState.CONFLICT
        }
    }

    internal fun inspectText(path: String, expected: String): AliceWorkspaceTargetState {
        val file = resolve(path)
        return when {
            !file.exists() -> AliceWorkspaceTargetState.ABSENT
            file.isFile && readText(path) == expected -> AliceWorkspaceTargetState.MATCH
            else -> AliceWorkspaceTargetState.CONFLICT
        }
    }

    fun createDirectory(path: String): Boolean {
        val directory = resolve(path)
        return directory.isDirectory || directory.mkdirs()
    }

    fun delete(path: String): Boolean {
        val file = resolve(path)
        // No recursive deletion: removing a project tree requires a separate,
        // explicit operation with appropriate confirmation.
        return file.exists() && file.delete()
    }
}
