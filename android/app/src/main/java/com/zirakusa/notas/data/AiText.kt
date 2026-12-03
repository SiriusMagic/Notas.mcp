package com.zirakusa.notas.data

import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/**
 * «Generar / Regenerar» (✦) as pure rules: what Notas asks Arka (`transform_text`), how it reads the answer and how a
 * result goes into the note. Notas only names an operation and a style; Arka chooses rules, a model or an API, and
 * Notas never knows which providers exist. Tested in AiTextTest.
 */
object AiText {
    /** What the person can ask for, as Arka's operation and style. */
    enum class Action(val operation: String, val style: String) {
        IMPROVE("improve", "neutral"), TECHNICAL("rewrite", "technical"), COLLOQUIAL("rewrite", "colloquial"),
        ORGANIZE("organize", "neutral"), SUMMARIZE("summarize", "neutral"), EXPAND("expand", "neutral"),
        CORRECT("correct", "neutral"), CUSTOM("custom", "neutral"),
    }

    /** Arka's answers, plus [UNAVAILABLE]: Arka isn't installed, too old, or the call broke. */
    enum class Status {
        SUCCESS, NO_MODEL_AVAILABLE, MODEL_ERROR, QUOTA_EXCEEDED, TIMEOUT, CANCELLED, INVALID_REQUEST, INVALID_JSON,
        PERMISSION_DENIED, UNAVAILABLE,
    }

    /** The part of the note that is sent: the selection, or the whole text when nothing is selected. */
    data class Target(val start: Int, val end: Int, val text: String) {
        fun whole(body: String) = start == 0 && end == body.length
    }

    data class Reply(
        val status: Status, val text: String? = null, val engine: String? = null, val engineName: String? = null,
        val trackingId: String? = null, val message: String? = null, val elapsedMs: Long = 0,
    )

    const val SOURCE = "notes"
    const val MAX_TEXT = 20_000
    const val MAX_INSTRUCTIONS = 300

    fun target(body: String, selectionStart: Int, selectionEnd: Int): Target? {
        val a = minOf(selectionStart, selectionEnd).coerceIn(0, body.length)
        val b = maxOf(selectionStart, selectionEnd).coerceIn(0, body.length)
        val t = if (a < b && body.substring(a, b).isNotBlank()) Target(a, b, body.substring(a, b)) else Target(0, body.length, body)
        return t.takeIf { it.text.isNotBlank() && it.text.length <= MAX_TEXT }
    }

    /** The request: the original text, what to do, and what must not change. [attempt] > 0 is «Regenerar». */
    fun request(id: String, action: Action, text: String, language: String, instructions: String = "", attempt: Int = 0): String =
        JSONObject()
            .put("action", "transform_text")
            .put("request_id", id)
            .put("source", SOURCE)
            .put("operation", action.operation)
            .put("style", action.style)
            .put("language", language)
            .put("input", JSONObject().put("text", text))
            .apply { if (instructions.isNotBlank()) put("instructions", instructions.trim().take(MAX_INSTRUCTIONS)) }
            .put("options", JSONObject()
                .put("preserve_meaning", true).put("preserve_quantities", true).put("preserve_units", true)
                .put("list_marker", TextEdits.BULLET).put("attempt", attempt))
            .toString()

    /** Arka's answer; anything unreadable is [Status.INVALID_JSON], never a crash. */
    fun reply(json: String?): Reply {
        val o = try { json?.let { JSONTokener(it).nextValue() as? JSONObject } } catch (_: JSONException) { null }
            ?: return Reply(Status.INVALID_JSON)
        val status = Status.entries.firstOrNull { it.name == o.optString("status") && it != Status.UNAVAILABLE } ?: return Reply(Status.INVALID_JSON)
        fun text(name: String) = (o.opt(name) as? String)?.takeIf { it.isNotEmpty() }
        val result = text("text")?.take(MAX_TEXT * 2)
        if (status == Status.SUCCESS && result.isNullOrBlank()) return Reply(Status.INVALID_JSON)
        return Reply(status, result, text("engine"), text("engine_name")?.take(60), text("tracking_id")?.take(64), text("message")?.take(200),
            o.optLong("elapsed_ms"))
    }

    /** «Aceptar y reemplazar»: the result in place of [t]; null if the note changed since it was sent. */
    fun replace(body: String, t: Target, result: String): TextEdits.Edit? {
        if (t.end > body.length || body.substring(t.start, t.end) != t.text) return null
        val text = body.substring(0, t.start) + result + body.substring(t.end)
        return TextEdits.Edit(text, t.start + result.length)
    }

    /** «Insertar debajo del original»: the original stays, the result goes on the next line after it. */
    fun insertBelow(body: String, t: Target, result: String): TextEdits.Edit {
        val at = if (t.end <= body.length && body.substring(t.start, t.end) == t.text) t.end else body.length
        if (at > 0 && body[at - 1] == '\n') {                       // the original ended its line: the result is the next one
            return TextEdits.Edit(body.substring(0, at) + result + "\n" + body.substring(at), at + result.length)
        }
        val lineEnd = body.indexOf('\n', at).let { if (it < 0) body.length else it }
        val before = body.substring(0, lineEnd)
        val glue = if (before.isEmpty()) "" else "\n"
        return TextEdits.Edit(before + glue + result + body.substring(lineEnd), before.length + glue.length + result.length)
    }

    private val spanish = setOf("el", "la", "los", "las", "de", "que", "y", "en", "un", "una", "por", "con", "para", "es", "más", "del")
    private val english = setOf("the", "and", "of", "to", "in", "is", "for", "with", "that", "on", "a", "an", "more", "it")

    /** The text's language («es» or «en») by its common words; [fallback] (the phone's) when unclear. */
    fun language(text: String, fallback: String): String {
        val words = text.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
        val es = words.count { it in spanish }
        val en = words.count { it in english }
        return when {
            es > en -> "es"
            en > es -> "en"
            fallback.length == 2 -> fallback
            else -> "es"
        }
    }

    /** A diagnostics line: ids, operation, sizes, status, engine and time; never the note's text. */
    fun logLine(id: String, action: Action, attempt: Int, chars: Int, reply: Reply, elapsedMs: Long): String =
        "request=$id op=${action.operation} style=${action.style} attempt=$attempt chars=$chars status=${reply.status} " +
            "engine=${reply.engine} tracking=${reply.trackingId} arka_ms=${reply.elapsedMs} total_ms=$elapsedMs"
}
