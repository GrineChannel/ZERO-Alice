package com.zeroproject.alice.tasks

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

/** Durable task plans. Generated steps use persisted execution markers. */
class AliceTaskStore(context: Context) {
    private val file = File(context.filesDir, "alice_tasks.json")
    private val atomic = AtomicFile(file)

    private companion object {
        // Commands may construct several instances for the same private store.
        val lock = Any()
    }

    data class Task(
        val id: String,
        val goal: String,
        val steps: List<String>,
        val completedSteps: Int,
        val status: String,
        val updatedAt: Long,
        val generated: Boolean = false
    )

    fun list(): List<Task> = synchronized(lock) { readAll() }

    fun create(goal: String, steps: List<String>): Task =
        createInternal(goal, steps, false)

    internal fun createGenerated(goal: String, steps: List<String>): Task =
        createInternal(goal, steps, true)

    private fun createInternal(goal: String, steps: List<String>, generated: Boolean): Task = synchronized(lock) {
        require(goal.isNotBlank() && goal.length <= 2000) { "Некорректная цель" }
        require(steps.isNotEmpty() && steps.size <= (if (generated) 8 else 50)) { "Некорректное число шагов" }
        require(steps.all { it.isNotBlank() && it.length <= 2000 }) { "Некорректный шаг" }
        if (generated) require(steps.all { AliceWorkspacePlanCodec.parse(it) != null }) { "Неподдерживаемый шаг" }
        val task = Task(
            UUID.randomUUID().toString(), goal.trim(),
            if (generated) steps.toList() else steps.map { it.trim() },
            0, if (generated) "review_required" else "planned",
            System.currentTimeMillis(), generated
        )
        val tasks = readAll().toMutableList()
        tasks.add(task)
        saveAll(tasks)
        task
    }

    fun advance(id: String): Task? = mutate(id) { current ->
        // Generated progress must come from actual verification.
        if (current.generated) null
        else if (current.status in setOf("cancelled", "completed")) current
        else advanced(current)
    }

    fun cancel(id: String): Task? = mutate(id) { current ->
        if (current.status == "completed") current
        else current.copy(status = "cancelled", updatedAt = System.currentTimeMillis())
    }

    internal fun approveGenerated(id: String): Task? = mutate(id) { current ->
        if (current.generated && current.status == "review_required")
            current.copy(status = "planned", updatedAt = System.currentTimeMillis())
        else null
    }

    internal fun beginGeneratedStep(id: String, expected: Int): Task? = mutate(id) { current ->
        if (current.generated && current.status in setOf("planned", "in_progress") &&
            current.completedSteps == expected && expected in current.steps.indices
        ) current.copy(status = "running_step", updatedAt = System.currentTimeMillis())
        else null
    }

    internal fun finishGeneratedStep(id: String, expected: Int, verified: Boolean): Task? = mutate(id) { current ->
        if (!current.generated || current.status != "running_step" || current.completedSteps != expected) null
        else if (verified) advanced(current)
        else current.copy(status = "interrupted", updatedAt = System.currentTimeMillis())
    }

    internal fun reconcileGeneratedStep(id: String, expected: Int, state: AliceWorkspaceTargetState): Task? =
        mutate(id) { current ->
            if (!current.generated || current.status != "interrupted" || current.completedSteps != expected) null
            else when (state) {
                AliceWorkspaceTargetState.MATCH -> advanced(current)
                AliceWorkspaceTargetState.ABSENT -> current.copy(status = if (expected == 0) "planned" else "in_progress", updatedAt = System.currentTimeMillis())
                AliceWorkspaceTargetState.CONFLICT -> current
            }
        }

    /** Called once during Activity startup, before any generated task can run. */
    fun recoverInterrupted(): Int = synchronized(lock) {
        val tasks = readAll()
        val count = tasks.count { it.generated && it.status == "running_step" }
        if (count > 0) saveAll(tasks.map {
            if (it.generated && it.status == "running_step") it.copy(status = "interrupted", updatedAt = System.currentTimeMillis())
            else it
        })
        count
    }

    private fun advanced(current: Task): Task {
        val next = (current.completedSteps + 1).coerceAtMost(current.steps.size)
        return current.copy(completedSteps = next,
            status = if (next == current.steps.size) "completed" else "in_progress",
            updatedAt = System.currentTimeMillis())
    }

    private fun mutate(id: String, change: (Task) -> Task?): Task? = synchronized(lock) {
        val tasks = readAll().toMutableList()
        val index = tasks.indexOfFirst { it.id == id }
        if (index < 0) return@synchronized null
        val next = change(tasks[index]) ?: return@synchronized null
        if (next != tasks[index]) {
            tasks[index] = next
            saveAll(tasks)
        }
        next
    }

    private fun readAll(): List<Task> {
        val bytes = try {
            atomic.openRead().use { it.readBytes() }
        } catch (error: FileNotFoundException) {
            if (!file.exists() && !File(file.path + ".bak").exists()) return emptyList()
            throw error
        }
        val array = JSONArray(bytes.toString(Charsets.UTF_8))
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val steps = item.getJSONArray("steps")
            Task(
                item.getString("id"), item.getString("goal"),
                (0 until steps.length()).map { steps.getString(it) },
                item.getInt("completedSteps"), item.getString("status"),
                item.getLong("updatedAt"), item.optBoolean("generated", false)
            )
        }
    }

    private fun saveAll(tasks: List<Task>) {
        val array = JSONArray()
        tasks.forEach { task ->
            array.put(JSONObject().apply {
                put("id", task.id)
                put("goal", task.goal)
                put("steps", JSONArray(task.steps))
                put("completedSteps", task.completedSteps)
                put("status", task.status)
                put("updatedAt", task.updatedAt)
                put("generated", task.generated)
            })
        }
        val output = atomic.startWrite()
        try {
            output.write(array.toString().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(output)
        } catch (error: Exception) {
            atomic.failWrite(output)
            throw error
        }
        check(readAll() == tasks) { "Не удалось подтвердить сохранение задач" }
    }
}
