package com.zirakusa.notas.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zirakusa.notas.R
import com.zirakusa.notas.mcp.Change
import com.zirakusa.notas.mcp.Confirm
import com.zirakusa.notas.mcp.NotesData
import com.zirakusa.notas.mcp.NotesTools
import com.zirakusa.notas.mcp.PendingAsks
import com.zirakusa.notas.mcp.ToolFailure

/** A question on the screen: what the AI asked and what it would do, both as they were read when it opened. */
class Asked(val confirm: Confirm, val change: Change)

/** The AI's questions in the app: open one, and do exactly what was on the screen, once, or nothing. */
class AskDesk(private val state: NotesState, private val data: NotesData) {
    var pending: PendingAsks? = null
    var shown by mutableStateOf<Asked?>(null); private set
    /** What to tell the person (a text of the app), until it is shown. */
    var notice by mutableStateOf<Int?>(null)
    /** A question got its answer: its notification goes. */
    var onDecided: (String) -> Unit = {}

    /** Opens the question [id]; one that isn't there never closes the one being read. */
    fun review(id: String) {
        val asks = pending ?: return
        if (shown != null) return
        val c = asks.get(id)
        // What the person is writing counts as the note it is about.
        if (c != null) state.saveOpen()
        val change = c?.let { now(it) }
        if (change == null) { asks.take(id); onDecided(id); notice = R.string.ask_gone; return }
        shown = Asked(c, change)
    }

    private fun now(c: Confirm): Change? = try { NotesTools.change(c.tool, c.args, data) } catch (_: ToolFailure) { null }

    /** Not now: it stays in its notification. */
    fun close() { shown = null }

    /** The person's answer to [shown]; true when something changed. */
    fun decide(yes: Boolean): Boolean {
        val seen = shown ?: return false
        shown = null; onDecided(seen.confirm.id)
        val c = pending?.take(seen.confirm.id)
        if (!yes) return false
        if (c == null || !c.same(seen.confirm)) { notice = R.string.ask_gone; return false }
        if (now(c) != seen.change) { notice = R.string.ask_changed; return false }
        seen.change.run(data)
        notice = R.string.ask_done
        state.changedByAsk(seen.change.note?.id)
        return true
    }
}
