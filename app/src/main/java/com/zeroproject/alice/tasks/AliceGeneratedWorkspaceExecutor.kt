package com.zeroproject.alice.tasks

import com.zeroproject.alice.files.AliceWorkspace
import com.zeroproject.alice.files.AliceVerifiedFileCreator

internal enum class AliceWorkspaceTargetState { MATCH, ABSENT, CONFLICT }

/** No effects occur until the stored plan has been reviewed and the user asks to run it. */
internal class AliceGeneratedWorkspaceExecutor(
    private val store: AliceTaskStore,
    private val workspace: AliceWorkspace,
    private val log: AliceTaskLog?
) {
    fun executeNext(task: AliceTaskStore.Task): String {
        if (task.status == "review_required") return "Сначала проверь и утверди план задачи."
        if (task.status == "running_step") return "Шаг остался в состоянии выполнения. Перезапусти приложение для проверки."
        if (task.status == "interrupted")
            return "Шаг требует проверки. Используй «проверь прерванную задачу элис ${task.id.take(8)}»."
        val step = task.steps.getOrNull(task.completedSteps)?.let(AliceWorkspacePlanCodec::parse)
            ?: return "Шаг не поддерживается."
        val claimed = store.beginGeneratedStep(task.id, task.completedSteps)
            ?: return "Шаг не запущен: состояние задачи изменилось."
        val verified = try {
            when (step) {
                is AliceWorkspaceStep.Directory -> workspace.createDirectory(step.path) &&
                    workspace.inspectDirectory(step.path) == AliceWorkspaceTargetState.MATCH
                is AliceWorkspaceStep.File -> workspace.createVerifiedText(step.path, step.content) ==
                    AliceVerifiedFileCreator.Result.VERIFIED
            }
        } catch (_: Exception) {
            false
        }
        val updated = store.finishGeneratedStep(claimed.id, claimed.completedSteps, verified)
            ?: return "Состояние шага изменилось. Проверь результат операции."
        val message = if (verified) "Шаг проверен: ${step.path}. ${updated.completedSteps}/${updated.steps.size}."
            else "Шаг не подтверждён: ${step.path}. Автоматический повтор остановлен."
        log?.append(task.id, task.completedSteps, verified, message)
        return message
    }

    /** Inspects actual state; never creates or modifies workspace files. */
    fun reconcile(task: AliceTaskStore.Task): String {
        if (!task.generated || task.status != "interrupted") return "Нет прерванного шага для проверки."
        val step = task.steps.getOrNull(task.completedSteps)?.let(AliceWorkspacePlanCodec::parse)
            ?: return "Шаг не поддерживается."
        val state = try {
            when (step) {
                is AliceWorkspaceStep.Directory -> workspace.inspectDirectory(step.path)
                is AliceWorkspaceStep.File -> workspace.inspectText(step.path, step.content)
            }
        } catch (_: Exception) {
            AliceWorkspaceTargetState.CONFLICT
        }
        val updated = store.reconcileGeneratedStep(task.id, task.completedSteps, state)
            ?: return "Состояние задачи изменилось."
        val message = when (state) {
            AliceWorkspaceTargetState.MATCH -> "Найден и проверен результат. Прогресс: ${updated.completedSteps}/${updated.steps.size}."
            AliceWorkspaceTargetState.ABSENT -> "Результат отсутствует. Можно продолжить задачу с этого шага."
            AliceWorkspaceTargetState.CONFLICT -> "Файл или папка конфликтует с планом. Ничего не изменено."
        }
        log?.append(task.id, task.completedSteps, state == AliceWorkspaceTargetState.MATCH, message)
        return message
    }
}
