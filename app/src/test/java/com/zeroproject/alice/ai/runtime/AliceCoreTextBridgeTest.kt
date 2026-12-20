package com.zeroproject.alice.ai.runtime

import com.zeroproject.alice.ai.AliceTextModel
import org.junit.Assert.*
import org.junit.Test

class AliceCoreTextBridgeTest {
    private class FakeModel(var ready: Boolean = true, var response: String = "reply") : AliceTextModel {
        val prompts = mutableListOf<String>()
        var fail = false
        override fun isReady() = ready
        override fun generate(prompt: String, onResult: (String) -> Unit, onError: () -> Unit) {
            prompts.add(prompt)
            if (fail) onError() else onResult(response)
        }
    }

    @Test fun forwardsExistingPromptUnchangedThroughCore() {
        val model = FakeModel()
        val bridge = AliceCoreTextBridge(model) { it() }
        val results = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val prompt = "ДОЛГОВРЕМЕННАЯ ПАМЯТЬ:\nТест\nНовое сообщение"
        bridge.generate(prompt, { results.add(it) }, { errors.add(it) })
        assertEquals(listOf(prompt), model.prompts)
        assertEquals(listOf("reply"), results)
        assertTrue(errors.isEmpty())
    }

    @Test fun resultIsDeliveredThroughHostDispatcher() {
        val model = FakeModel()
        val queue = mutableListOf<() -> Unit>()
        val bridge = AliceCoreTextBridge(model) { queue.add(it) }
        val results = mutableListOf<String>()
        bridge.generate("hi", { results.add(it) }, { fail(it) })
        assertTrue(results.isEmpty())
        assertEquals(1, queue.size)
        queue.single().invoke()
        assertEquals(listOf("reply"), results)
    }

    @Test fun notReadyAndBlankPromptAreReportedWithoutGeneration() {
        val model = FakeModel(ready = false)
        val bridge = AliceCoreTextBridge(model) { it() }
        val errors = mutableListOf<String>()
        bridge.generate("hi", { fail("unexpected result") }, { errors.add(it) })
        bridge.generate(" ", { fail("unexpected result") }, { errors.add(it) })
        assertEquals(listOf("Локальный ИИ ещё не загружен", "Сообщение не может быть пустым"), errors)
        assertTrue(model.prompts.isEmpty())
    }

    @Test fun modelErrorsAndEmptyResponsesAreNotPersistableSuccesses() {
        val model = FakeModel()
        val bridge = AliceCoreTextBridge(model) { it() }
        val errors = mutableListOf<String>()
        model.fail = true
        bridge.generate("hi", { fail("unexpected result") }, { errors.add(it) })
        model.fail = false
        model.response = " "
        bridge.generate("hi", { fail("unexpected result") }, { errors.add(it) })
        assertEquals(listOf("Ошибка генерации ответа локального ИИ", "Локальный ИИ вернул пустой ответ"), errors)
    }
}
