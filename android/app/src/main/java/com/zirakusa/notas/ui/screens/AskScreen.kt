package com.zirakusa.notas.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zirakusa.familia.ui.GuardTouches
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Folder
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.Paper
import com.zirakusa.notas.data.Repeat
import com.zirakusa.notas.data.Veil
import com.zirakusa.notas.mcp.AskNotes
import com.zirakusa.notas.mcp.Change
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.theme.Covers
import com.zirakusa.notas.ui.theme.NotesColors
import com.zirakusa.notas.ui.theme.Skins
import com.zirakusa.notas.ui.theme.skin

/**
 * What the AI asked, whole: the note or task it is about and how it would be, every line of it. Only a tap here does it.
 * [onChanged]: something changed (the tasks read again).
 */
@Composable fun AskDialog(state: NotesState, onChanged: () -> Unit) {
    val context = LocalContext.current
    state.asks.notice?.let { text -> LaunchedEffect(text) { Toast.makeText(context, text, Toast.LENGTH_LONG).show(); state.asks.notice = null } }
    val asked = state.asks.shown ?: return
    val danger = asked.confirm.tool.endsWith("_delete")
    Dialog(state.asks::close) {
        GuardTouches()
        Sheet {
            Text(stringResource(AskNotes.title(asked.confirm)), fontSize = 20.sp, color = NotesColors.Text)
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) { parts(asked.change) }
            Answers(R.string.confirm, danger, { state.asks.decide(false) }) { if (state.asks.decide(true)) onChanged() }
        }
    }
}

/** Text that came from another app («Guardar como nota»): shown whole, kept only with a tap here. */
@Composable fun OfferDialog(state: NotesState) {
    val text = state.offered ?: return
    Dialog({ state.offered = null }) {
        GuardTouches()
        Sheet {
            Text(stringResource(R.string.offer_title), fontSize = 20.sp, color = NotesColors.Text)
            LazyColumn(Modifier.weight(1f, fill = false)) { lines(text) }
            Answers(R.string.offer_save, false, { state.offered = null }) { state.offered = null; state.closeForIntent(); state.newNoteWith("", text) }
        }
    }
}

@Composable private fun Sheet(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    Column(Modifier.clip(RoundedCornerShape(28.dp)).background(NotesColors.Raised).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)

@Composable private fun Answers(yes: Int, danger: Boolean, onNo: () -> Unit, onYes: () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    TextButton(onNo, Modifier.weight(1f)) { Text(stringResource(R.string.ask_no), color = NotesColors.Text) }
    TextButton(onYes, Modifier.weight(1f).clip(CircleShape).background(if (danger) NotesColors.Danger else NotesColors.Accent)) {
        Text(stringResource(yes), color = NotesColors.OnAccent)
    }
}

private fun LazyListScope.parts(c: Change) {
    val note = c.note; val after = c.noteAfter
    if (c.tool == "notes_update" && note != null && after != null) {
        if (c.replaces) {
            label(R.string.ask_now); whole(note)
            label(R.string.ask_then); whole(after)
            item { Hint(stringResource(R.string.ask_previous)) }
        } else { label(R.string.ask_note); head(note); label(R.string.ask_append); lines(c.append.orEmpty()) }
        return
    }
    if (note != null) {
        label(R.string.ask_note)
        if (c.tool == "notes_delete") {
            whole(note)
            if (c.attachments > 0) item { Hint(pluralStringResource(R.plurals.ask_attachments, c.attachments, c.attachments)) }
        } else head(note)
    }
    c.task?.let { t -> label(R.string.ask_task); lines(t.text) }
    if (c.tool.endsWith("_delete")) item { Hint(stringResource(R.string.ask_trash)) }
    when (c.tool) {
        "notes_move" -> { fromTo(folderName(note!!.folderId, c.folders), folderName(after!!.folderId, c.folders)) }
        "notes_set_reminder" -> fromTo({ reminder(note!!.remindAt, note.repeat, note.alarm) }, { reminder(after!!.remindAt, after.repeat, after.alarm) })
        "tasks_set_reminder" -> fromTo({ reminder(c.task!!.remindAt, c.task.repeat, false) }, { reminder(c.taskAfter!!.remindAt, c.taskAfter.repeat, false) })
        "notes_set_style" -> {
            fromTo({ stringResource(R.string.paper) + ": " + paper(note!!.paper) }, { stringResource(R.string.paper) + ": " + paper(after!!.paper) })
            if (after!!.color != note!!.color) item {
                Swatches(stringResource(R.string.background), listOf(note.color, after.color)) { Modifier.skin(Skins.of(it)) }
            }
        }
        "folders_rename" -> fromTo({ c.folders.single().name }, { c.foldersAfter.single().name })
        "folders_set_cover" -> {
            item { Line(c.folders.single().name) }
            item { Swatches(stringResource(R.string.cover), listOf(c.folders.single().cover, c.foldersAfter.single().cover)) { i -> Covers.of(i)?.let { Modifier.background(it) } ?: Modifier.background(NotesColors.Chip) } }
        }
        "folders_reorder" -> { label(R.string.ask_now); items(c.folders) { Line(it.name) }; label(R.string.ask_then); items(c.foldersAfter) { Line(it.name) } }
    }
}

private fun LazyListScope.label(text: Int) = item { Text(stringResource(text), Modifier.padding(top = 8.dp), color = NotesColors.Accent, fontSize = 13.sp) }
private fun LazyListScope.fromTo(from: @Composable () -> String, to: @Composable () -> String) {
    label(R.string.ask_now); item { Line(from()) }; label(R.string.ask_then); item { Line(to()) }
}
/** Line by line, as it is written (with its marks): a long note stays light and every line can be read. */
private fun LazyListScope.lines(text: String) = items(text.split('\n')) { Line(it) }
private fun LazyListScope.whole(n: Note) {
    if (n.title.isNotBlank()) item { Text(Veil.plain(n.title), color = NotesColors.Text, fontSize = 18.sp) }
    if (n.body.isNotEmpty()) lines(n.body)
}
private fun LazyListScope.head(n: Note) = item { Line(NotesRules.displayTitle(n)) }

@Composable private fun Line(text: String) = Text(Veil.plain(text), color = NotesColors.Text, fontSize = 16.sp)
@Composable private fun Hint(text: String) = Text(text, Modifier.padding(top = 8.dp), color = NotesColors.Muted, fontSize = 14.sp)
@Composable private fun Swatches(name: String, values: List<Int>, paint: @Composable (Int) -> Modifier) = Row(Modifier.padding(top = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(name, color = NotesColors.Text, fontSize = 16.sp)
    values.forEachIndexed { i, v ->
        if (i > 0) Text("→", color = NotesColors.Muted)
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).then(paint(v)))
    }
}

private fun folderName(id: Long?, folders: List<Folder>): @Composable () -> String = { folders.firstOrNull { it.id == id }?.name ?: stringResource(R.string.uncategorized) }
@Composable private fun reminder(at: Long?, repeat: Repeat, alarm: Boolean): String = if (at == null) stringResource(R.string.ask_no_reminder)
    else listOfNotNull(stamp(at, "dd/MM/yyyy, HH:mm"), repeatName(repeat).takeIf { repeat != Repeat.ONCE }, stringResource(R.string.alarm_style).takeIf { alarm }).joinToString(" · ")
@Composable private fun paper(p: Paper) = stringResource(when (p) {
    Paper.NONE -> R.string.paper_none; Paper.LINES -> R.string.paper_lines; Paper.GRID -> R.string.paper_grid; Paper.DOTS -> R.string.paper_dots
})
