package com.zirakusa.notas.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.Blocks
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.TextEdits

/**
 * The note open in the editor. [history] holds title and text for ↶ ↷; [body] is the text with its cursor.
 * [writing] = the keyboard is up (full toolbar, ✓); otherwise the note is being read (share, background, short toolbar).
 */
class Editing(note: Note, val history: UndoHistory, attachments: List<Attachment> = emptyList()) {
    var note by mutableStateOf(note)
    var attachments by mutableStateOf(attachments)
    var writing by mutableStateOf(false)
    var draft by mutableStateOf(history.current)
        private set
    var body by mutableStateOf(TextFieldValue(history.current.body))
        private set
    val readOnly get() = note.deletedAt != null
    private val cursor get() = TextEdits.Edit(body.text, body.selection.start, body.selection.end)

    /** Replaces title and text at once (one undo step). */
    fun change(next: Draft) {
        if (readOnly) return
        body = TextFieldValue(next.body, TextRange(next.body.length)); record(next)
    }

    fun changeTitle(title: String) = record(draft.copy(title = title.replace("\n", "")))

    /** Typing in the text: Enter continues lists, a tap on a box ticks it. */
    fun changeBody(next: TextFieldValue) {
        if (readOnly) return
        val new = TextEdits.Edit(next.text, next.selection.start, next.selection.end)
        TextEdits.tapOnBox(cursor, new)?.let { return apply(it) }
        val continued = TextEdits.continueList(cursor, new)
        if (continued == new) { body = next; record(draft.copy(body = next.text)) } else apply(continued)
    }

    /** Runs one of the toolbar's text tools on the text and cursor. */
    fun tool(edit: (TextEdits.Edit) -> TextEdits.Edit) { if (!readOnly) apply(edit(cursor)) }

    val heading get() = TextEdits.headingAt(cursor)
    val alignment get() = TextEdits.alignAt(cursor)
    /** «N palabras» next to the date. */
    val words get() = NotesRules.words(draft.title, draft.body)

    /** The note cut into text pieces and blocks (photos, recordings, tables, dividers) for the editor. */
    val pieces get() = Blocks.split(body.text, attachments.map { it.file }.toSet())

    /** What the text box of [piece] shows: its text, with the cursor and the keyboard's composing part when they are in it. */
    fun valueOf(piece: Blocks.Text): TextFieldValue {
        if (piece.phantom) return TextFieldValue("")
        val start = Blocks.offsetOf(body.text, piece.from)
        val len = piece.text.length
        fun local(p: Int) = (p - start).coerceIn(0, len)
        val inside = body.selection.start in start..start + len
        val composing = body.composition?.takeIf { it.start >= start && it.end <= start + len }?.let { TextRange(it.start - start, it.end - start) }
        return TextFieldValue(piece.text, if (inside) TextRange(local(body.selection.start), local(body.selection.end)) else TextRange(len), composing)
    }

    /** Typing in the text box of [piece]: the whole text changes there (lists continue, boxes tick, as in [changeBody]). */
    fun changePiece(piece: Blocks.Text, value: TextFieldValue) {
        if (readOnly) return
        if (piece.phantom && value.text.isEmpty()) return
        val (text, start) = Blocks.replace(body.text, piece, value.text)
        val composing = value.composition?.let { TextRange(it.start + start, it.end + start) }
        changeBody(TextFieldValue(text, TextRange(start + value.selection.start, start + value.selection.end), composing))
    }

    /** A table or divider changed: lines [from]..[to] become [lines] (one undo step). */
    fun replaceLines(from: Int, to: Int, lines: List<String>) {
        if (readOnly) return
        val text = Blocks.replaceLines(body.text, from, to, lines)
        apply(TextEdits.Edit(text, Blocks.offsetOf(text, from + lines.size).coerceAtMost(text.length)))
    }

    fun undo() { draft = history.undo(); body = TextFieldValue(draft.body, TextRange(draft.body.length)) }
    fun redo() { draft = history.redo(); body = TextFieldValue(draft.body, TextRange(draft.body.length)) }

    private fun apply(e: TextEdits.Edit) {
        body = TextFieldValue(e.text, TextRange(e.start.coerceIn(0, e.text.length), e.end.coerceIn(0, e.text.length)))
        record(draft.copy(body = e.text))
    }

    private fun record(next: Draft) { history.record(next); draft = history.current }
}
