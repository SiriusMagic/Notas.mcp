package com.zirakusa.notas

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.zirakusa.notas.data.AiText.Action
import com.zirakusa.notas.data.AiText.Status
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.ui.AiClient
import com.zirakusa.notas.ui.AiState
import com.zirakusa.notas.ui.AiState.Step
import com.zirakusa.notas.ui.Draft
import com.zirakusa.notas.ui.Editing
import com.zirakusa.notas.ui.UndoHistory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * ✦ «Generar / Regenerar» with a stand-in for Arka: what is sent, the preview, accepting, inserting, discarding,
 * «Regenerar», «Cancelar», a timeout, no model and no Arka. The note only changes on «Aceptar» or «Insertar».
 */
@RunWith(RobolectricTestRunner::class)
class AiStateTest {
    private val list = "3 Papas\n1 pavo\n7 guineos\n1 papa más\n1 libra de pavo más"
    private val technical = "Lista de compras\n• 4 unidades de papa.\n• 1 pavo.\n• 1 libra adicional de pavo.\n• 7 unidades de guineo."

    /** Answers like Arka: SUCCESS with [text], or another status. */
    private class FakeArka(var answer: suspend (JSONObject) -> String? = { null }) : AiClient {
        val sent = mutableListOf<JSONObject>()
        val cancelled = mutableListOf<String>()
        val logs = mutableListOf<String>()
        override suspend fun transform(request: String): String? = JSONObject(request).also { sent += it }.let { answer(it) }
        override fun cancel(requestId: String) { cancelled += requestId }
        override fun log(line: String) { logs += line }
    }

    private fun ok(text: String, engine: String = "rules", name: String = "Reglas de Arka") =
        JSONObject().put("status", "SUCCESS").put("code", 0).put("text", text).put("engine", engine).put("engine_name", name)
            .put("tracking_id", "arka-1").toString()

    private fun status(s: String) = JSONObject().put("status", s).put("tracking_id", "arka-2").toString()

    private fun editing(body: String) = Editing(Note(title = "Mercado", body = body), UndoHistory(Draft("Mercado", body)))
    private fun state(arka: AiClient, timeout: Long = AiState.TIMEOUT_MS) =
        AiState(arka, CoroutineScope(Dispatchers.Unconfined), "es", timeout, newId = { "notas-1" })

    @Test fun sendsTheNoteAndOnlyChangesItOnAccept() {
        val arka = FakeArka { ok(technical) }
        val e = editing(list)
        val ai = state(arka)
        assertFalse(ai.onSelection(e))
        ai.start(e, Action.TECHNICAL)
        val sent = arka.sent.single()
        assertEquals("rewrite", sent.getString("operation"))
        assertEquals("technical", sent.getString("style"))
        assertEquals("notes", sent.getString("source"))
        assertEquals(list, sent.getJSONObject("input").getString("text"))
        assertEquals(Step.Preview(Action.TECHNICAL, technical, "Reglas de Arka"), ai.step)
        assertEquals(list, e.body.text)                                                       // the original is intact
        ai.accept(e)
        assertEquals(technical, e.body.text)
        assertEquals(Step.Choose, ai.step)
        e.undo()                                                                              // one undo step back
        assertEquals(list, e.body.text)
        assertTrue(arka.logs.single().contains("status=SUCCESS") && !arka.logs.single().contains("papa"))
    }

    @Test fun aSelectionCanBeInsertedBelowOrDiscarded() {
        val arka = FakeArka { "{\"status\":\"SUCCESS\",\"text\":\"Tres papas.\"}" }
        val e = editing("Hoy\n3 papas\nfin")
        e.changeBody(TextFieldValue(e.body.text, TextRange(4, 11)))
        val ai = state(arka)
        assertTrue(ai.onSelection(e))
        ai.start(e, Action.IMPROVE)
        assertEquals("3 papas", arka.sent.single().getJSONObject("input").getString("text"))
        ai.discard()
        assertEquals("Hoy\n3 papas\nfin", e.body.text)
        ai.start(e, Action.IMPROVE)
        ai.insertBelow(e)
        assertEquals("Hoy\n3 papas\nTres papas.\nfin", e.body.text)
    }

    @Test fun regenerateAsksForANewVersionOfTheSameThing() {
        var n = 0
        val arka = FakeArka { ok("Versión ${++n}", "local_model", "Qwen") }
        val e = editing("un texto")
        val ai = state(arka)
        ai.start(e, Action.COLLOQUIAL)
        ai.regenerate()
        ai.regenerate()
        assertEquals(listOf(0, 1, 2), arka.sent.map { it.getJSONObject("options").getInt("attempt") })
        assertTrue(arka.sent.all { it.getString("operation") == "rewrite" && it.getString("style") == "colloquial" })
        assertEquals(Step.Preview(Action.COLLOQUIAL, "Versión 3", "Qwen"), ai.step)
        ai.start(e, Action.CUSTOM, "En forma de tabla")
        assertEquals("En forma de tabla", arka.sent.last().getString("instructions"))
    }

    @Test fun noModelQuotaAndNoArkaAreControlledErrors() {
        val e = editing("un texto")
        val arka = FakeArka { status("NO_MODEL_AVAILABLE") }
        val ai = state(arka)
        ai.start(e, Action.SUMMARIZE)
        assertEquals(Step.Failed(Action.SUMMARIZE, Status.NO_MODEL_AVAILABLE), ai.step)
        arka.answer = { status("QUOTA_EXCEEDED") }
        ai.retry()
        assertEquals(Step.Failed(Action.SUMMARIZE, Status.QUOTA_EXCEEDED), ai.step)
        arka.answer = { error("binder died") }
        ai.retry()
        assertEquals(Step.Failed(Action.SUMMARIZE, Status.UNAVAILABLE), ai.step)
        val missing = state(AiClient.Missing)
        missing.start(e, Action.CORRECT)
        assertEquals(Step.Failed(Action.CORRECT, Status.UNAVAILABLE), missing.step)
        assertEquals("un texto", e.body.text)
        val fresh = state(arka)
        fresh.start(editing(" \n "), Action.CORRECT)
        assertEquals(Step.Empty, fresh.step)
    }

    @Test fun cancelAndTimeoutNeverLeaveTheScreenWaiting() {
        val gate = CompletableDeferred<String?>()
        val arka = FakeArka { gate.await() }
        val e = editing("un texto")
        val ai = state(arka)
        ai.start(e, Action.EXPAND)
        assertEquals(Step.Working(Action.EXPAND), ai.step)
        ai.start(e, Action.CORRECT)                                                           // one request at a time
        assertEquals(1, arka.sent.size)
        ai.cancel()
        assertEquals(Step.Choose, ai.step)
        assertEquals(listOf("notas-1"), arka.cancelled)
        gate.complete(ok("tarde"))                                                            // a late answer is ignored
        assertEquals(Step.Choose, ai.step)
        assertEquals("un texto", e.body.text)

        val slow = FakeArka { awaitCancellation() }
        val timed = state(slow, timeout = 50)
        timed.start(e, Action.EXPAND)
        val until = System.currentTimeMillis() + 5_000
        while (timed.step is Step.Working && System.currentTimeMillis() < until) Thread.sleep(10)
        assertEquals(Step.Failed(Action.EXPAND, Status.TIMEOUT), timed.step)
        assertEquals(listOf("notas-1"), slow.cancelled)                                       // Arka is told to stop
    }
}
