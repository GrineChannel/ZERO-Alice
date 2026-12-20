package com.zeroproject.alice.ai.runtime

import com.zeroproject.alice.ai.AliceCoreApi
import com.zeroproject.alice.ai.AliceInferenceError
import com.zeroproject.alice.ai.AliceInferenceRequest
import com.zeroproject.alice.ai.AliceInferenceResult
import com.zeroproject.alice.ai.AliceTextModel

/**
 * Android UI adapter for the independent core. Only local generation is
 * configured here; memory/chat history are never sent to a cloud provider.
 */
internal class AliceCoreTextBridge(
    localModel: AliceTextModel,
    private val dispatch: (() -> Unit) -> Unit
) {
    private val core = AliceCoreApi(localModel = localModel)

    fun generate(prompt: String, onResult: (String) -> Unit, onError: (String) -> Unit) {
        core.generateText(AliceInferenceRequest(prompt)) { result ->
            dispatch {
                when (result) {
                    is AliceInferenceResult.Success -> onResult(result.text)
                    is AliceInferenceResult.Failure -> onError(message(result.error))
                }
            }
        }
    }

    private fun message(error: AliceInferenceError): String = when (error) {
        AliceInferenceError.EMPTY_PROMPT -> "Сообщение не может быть пустым"
        AliceInferenceError.MODEL_UNAVAILABLE -> "Локальный ИИ ещё не загружен"
        AliceInferenceError.EMPTY_RESPONSE -> "Локальный ИИ вернул пустой ответ"
        AliceInferenceError.MODEL_FAILED -> "Ошибка генерации ответа локального ИИ"
        AliceInferenceError.CLOUD_NOT_ALLOWED -> "Облачный режим не разрешён"
    }
}
