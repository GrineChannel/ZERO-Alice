package com.zeroproject.alice.ai.runtime

import android.os.Handler
import android.os.Looper
import com.zeroproject.alice.AliceLocalEngine
import com.zeroproject.alice.ai.AliceTextModel

/** Connects real LiteRTLM/Gemma generation to the independent Alice core. */
class AliceGemmaEngineAdapter(private val delegate: AliceLocalEngine) : AliceConversationEngine {
    override val engineId: String = AliceEngineCatalog.GEMMA

    private val mainHandler = Handler(Looper.getMainLooper())
    private val textBridge = AliceCoreTextBridge(
        localModel = object : AliceTextModel {
            override fun isReady(): Boolean = delegate.isReady()

            override fun generate(prompt: String, onResult: (String) -> Unit, onError: () -> Unit) {
                delegate.sendMessage(
                    text = prompt,
                    onResponse = onResult,
                    onError = { onError() }
                )
            }
        },
        dispatch = { action ->
            if (Looper.myLooper() == Looper.getMainLooper()) {
                action()
            } else {
                mainHandler.post { action() }
                Unit
            }
        }
    )

    override fun isReady(): Boolean = delegate.isReady()

    override fun initialize(onReady: () -> Unit, onError: (String) -> Unit) =
        delegate.initialize(onReady, onError)

    override fun generate(prompt: String, onResult: (String) -> Unit, onError: (String) -> Unit) =
        textBridge.generate(prompt, onResult, onError)

    override fun resetConversation(onComplete: () -> Unit, onError: (String) -> Unit) =
        delegate.resetChatConversation(onComplete, onError)

    // Keep memory extraction on its existing isolated LiteRTLM conversation.
    override fun analyzeMemory(prompt: String, onResult: (String) -> Unit, onError: (String) -> Unit) =
        delegate.analyzeMemory(prompt, onResult, onError)

    override fun close() = delegate.close()
}
