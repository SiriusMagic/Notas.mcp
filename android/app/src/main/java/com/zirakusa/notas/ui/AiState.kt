package com.zirakusa.notas.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zirakusa.notas.data.AiText
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Notas' only link to an AI: Arka, by IPC. Notas has no models, providers or keys of its own. */
interface AiClient {
    /** Arka's answer JSON, or null when Arka can't be reached. Cancellable: a cancelled wait returns at once. */
    suspend fun transform(request: String): String?
    /** Asks Arka to stop [requestId]; returns at once (never blocks the screen). */
    fun cancel(requestId: String) = Unit
    /** «Abrir Arka», from a failure that needs it. */
    fun openArka() = Unit
    /** Diagnostics: one line per request, without the note's text. */
    fun log(line: String) = Unit

    object Missing : AiClient { override suspend fun transform(request: String): String? = null }
}

/**
 * ✦ «Generar / Regenerar»: choose → Arka writes (with a visible wait and «Cancelar») → preview. The note is only
 * changed by «Aceptar y reemplazar» or «Insertar debajo», each one undo step; anything else leaves the original as it was.
 */
class AiState(
    private val client: AiClient,
    private val scope: CoroutineScope,
    private val language: String = Locale.getDefault().language,
    private val timeoutMs: Long = TIMEOUT_MS,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { "notas-" + UUID.randomUUID().toString().take(13) },
) {
    sealed interface Step {
        data object Choose : Step
        /** Nothing to send: the note (or the selection) is empty. */
        data object Empty : Step
        data class Working(val action: AiText.Action) : Step
        data class Preview(val action: AiText.Action, val text: String, val engineName: String?) : Step
        data class Failed(val action: AiText.Action, val status: AiText.Status, val cause: AiText.Cause? = null) : Step
    }

    var step by mutableStateOf<Step>(Step.Choose); private set
    private var target: AiText.Target? = null
    private var action = AiText.Action.IMPROVE
    private var instructions = ""
    private var attempt = 0
    private var job: Job? = null
    private var requestId: String? = null

    /** True when only the selected text will be sent. */
    fun onSelection(e: Editing): Boolean =
        AiText.target(e.body.text, e.body.selection.start, e.body.selection.end)?.whole(e.body.text) == false

    fun start(e: Editing, chosen: AiText.Action, extra: String = "") {
        if (step is Step.Working) return
        val t = AiText.target(e.body.text, e.body.selection.start, e.body.selection.end) ?: run { step = Step.Empty; return }
        target = t; action = chosen; instructions = extra; attempt = 0
        send()
    }

    /** A new version with the same operation and style. */
    fun regenerate() { if (target != null && step !is Step.Working) { attempt++; send() } }

    fun retry() { if (target != null && step is Step.Failed) send() }

    private fun send() {
        val t = target ?: return
        val id = newId().also { requestId = it }
        val chosen = action
        val sentAttempt = attempt
        val json = AiText.request(id, chosen, t.text, AiText.language(t.text, language), instructions, sentAttempt)
        step = Step.Working(chosen)
        val began = clock()
        job = scope.launch {
            val answer = withTimeoutOrNull(timeoutMs) { Answer(ask(json)) }
            val reply = when {
                answer == null -> { client.cancel(id); AiText.Reply(AiText.Status.TIMEOUT) }
                answer.json == null -> AiText.Reply(AiText.Status.UNAVAILABLE)
                else -> AiText.reply(answer.json)
            }
            client.log(AiText.logLine(id, chosen, sentAttempt, t.text.length, reply, clock() - began))
            if (requestId != id) return@launch
            step = when (reply.status) {
                AiText.Status.SUCCESS -> Step.Preview(chosen, reply.text.orEmpty(), reply.engineName)
                AiText.Status.CANCELLED -> Step.Choose
                else -> Step.Failed(chosen, reply.status, AiText.cause(reply))
            }
        }
    }

    private class Answer(val json: String?)

    private suspend fun ask(json: String): String? = try {
        client.transform(json)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** «Cancelar» while Arka writes: stop waiting and tell Arka; the note is untouched. */
    fun cancel() {
        val id = requestId ?: return
        requestId = null
        if (step is Step.Working) {
            job?.cancel()
            client.cancel(id)
            step = Step.Choose
        }
    }

    /** «Aceptar y reemplazar»: in place of what was sent (at the end if the note changed meanwhile). */
    fun accept(e: Editing) = use { t, text -> e.tool { AiText.replace(it.text, t, text) ?: AiText.insertBelow(it.text, t.copy(end = Int.MAX_VALUE), text) } }

    fun insertBelow(e: Editing) = use { t, text -> e.tool { AiText.insertBelow(it.text, t, text) } }

    /** «Cancelar» on the preview: the result is dropped, the original stays. */
    fun discard() { if (step !is Step.Working) reset() }

    private fun use(apply: (AiText.Target, String) -> Unit) {
        val preview = step as? Step.Preview ?: return
        val t = target ?: return
        apply(t, preview.text)
        reset()
    }

    private fun reset() { step = Step.Choose; target = null; requestId = null; attempt = 0 }

    companion object {
        /** A little longer than Arka's own limit, so Arka's TIMEOUT normally arrives first. */
        const val TIMEOUT_MS = 130_000L
    }
}
