package com.zirakusa.notas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import com.zirakusa.notas.data.NotesRules
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.TaskAlt
import com.zirakusa.familia.ui.FamiliaEmptyState
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Task
import com.zirakusa.notas.ui.TasksState
import com.zirakusa.notas.ui.theme.NotesColors

/**
 * «Tareas»: its own search box, then the sections «Vencidas», «Hoy», «Más tarde», «Sin fecha» and «Completadas». Tap the
 * circle to tick, tap the text to edit, long-press to select several. «Eliminadas recientemente» keeps deleted tasks 30 days.
 */
@Composable fun TasksList(tasks: TasksState, query: String, onClearQuery: () -> Unit = {}) {
    if (tasks.showTrash) { TaskTrash(tasks); return }
    val q = tasks.query.ifBlank { query }
    Column {
        if (tasks.selecting) TaskSelectionBar(tasks, tasks.visible(q))
        else OutlinedTextField(tasks.query, tasks::search, Modifier.fillMaxWidth().padding(bottom = 10.dp), singleLine = true,
            placeholder = { Text(stringResource(R.string.search_tasks)) }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = if (tasks.query.isNotEmpty()) ({ IconButton({ tasks.search("") }) { Icon(Icons.Outlined.Close, stringResource(R.string.clear_search)) } }) else null)
        val sections = tasks.sections(q)
        if (sections.isEmpty()) {
            // What goes here and what to do: «Nueva tarea», or «Borrar búsqueda» when the search found nothing.
            if (q.isBlank()) FamiliaEmptyState(Icons.Outlined.TaskAlt, stringResource(R.string.no_tasks), stringResource(R.string.tasks_empty_text),
                Modifier.padding(top = 40.dp), stringResource(R.string.new_task), tasks::startNew)
            else FamiliaEmptyState(Icons.Outlined.SearchOff, stringResource(R.string.no_results), stringResource(R.string.results_empty_text),
                Modifier.padding(top = 40.dp), stringResource(R.string.clear_search)) { tasks.search(""); onClearQuery() }
            TrashLink(tasks)
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            sections.forEach { (section, list) ->
                item(key = "h-" + section.name) {
                    Text(stringResource(sectionName(section)), Modifier.padding(top = 6.dp), fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        color = if (section == NotesRules.TaskSection.OVERDUE) NotesColors.Danger else NotesColors.Muted)
                }
                items(list, key = { it.id }) { TaskRow(it, tasks) }
            }
            item(key = "trash") { TrashLink(tasks) }
        }
    }
}

private fun sectionName(s: NotesRules.TaskSection) = when (s) {
    NotesRules.TaskSection.OVERDUE -> R.string.tasks_overdue
    NotesRules.TaskSection.TODAY -> R.string.tasks_today
    NotesRules.TaskSection.LATER -> R.string.tasks_later
    NotesRules.TaskSection.NO_DATE -> R.string.tasks_no_date
    NotesRules.TaskSection.DONE -> R.string.tasks_done
}

@Composable private fun TrashLink(tasks: TasksState) =
    TextButton({ tasks.openTrash() }, Modifier.padding(top = 8.dp)) {
        Icon(Icons.Outlined.Delete, null, tint = NotesColors.Muted); Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.trash), color = NotesColors.Muted)
    }

@Composable private fun TaskSelectionBar(tasks: TasksState, list: List<Task>) =
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(NotesColors.Raised).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(tasks::clearSelection) { Icon(Icons.Outlined.Close, stringResource(R.string.cancel)) }
        Text(pluralStringResource(R.plurals.selected, tasks.selected.size, tasks.selected.size), Modifier.weight(1f), fontWeight = FontWeight.Bold)
        IconButton({ tasks.selectAll(list) }) { Icon(Icons.Outlined.SelectAll, stringResource(R.string.select_all)) }
        IconButton({ tasks.completeSelected() }) { Icon(Icons.Outlined.TaskAlt, stringResource(R.string.task_done)) }
        IconButton(tasks::deleteSelected) { Icon(Icons.Outlined.Delete, stringResource(R.string.delete)) }
    }

/** The tasks' «Eliminadas recientemente»: «Restaurar», or «Eliminar definitivamente» after a yes in a dialog. */
@Composable private fun TaskTrash(tasks: TasksState) {
    var asking by remember { mutableStateOf<Task?>(null) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ tasks.openTrash(false) }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
            Text(stringResource(R.string.trash), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text(pluralStringResource(R.plurals.trash_info, NotesRules.TRASH_DAYS.toInt(), NotesRules.TRASH_DAYS.toInt()), color = NotesColors.Muted,
            modifier = Modifier.padding(vertical = 8.dp))
        if (tasks.trash.isEmpty()) Text(stringResource(R.string.trash_none_title), Modifier.padding(top = 24.dp), color = NotesColors.Muted)
        LazyColumn(contentPadding = PaddingValues(bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(tasks.trash, key = { it.id }) { t ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(NotesColors.Card).padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(t.text, Modifier.weight(1f), fontSize = 17.sp, color = NotesColors.Muted)
                    IconButton({ tasks.restore(t) }) { Icon(Icons.Outlined.RestoreFromTrash, stringResource(R.string.restore)) }
                    IconButton({ asking = t }) { Icon(Icons.Outlined.DeleteForever, stringResource(R.string.delete_forever), tint = NotesColors.Danger) }
                }
            }
        }
    }
    asking?.let { t ->
        AlertDialog({ asking = null }, title = { Text(stringResource(R.string.delete_forever_task)) }, text = { Text(t.text) },
            confirmButton = { TextButton({ asking = null; tasks.deleteForever(t) }) { Text(stringResource(R.string.delete_forever), color = NotesColors.Danger) } },
            dismissButton = { TextButton({ asking = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun TaskRow(task: Task, tasks: TasksState) =
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (task.id in tasks.selected) NotesColors.Raised else NotesColors.Card)
            .combinedClickable(onLongClick = { tasks.select(task) }) { if (tasks.selecting) tasks.select(task) else tasks.edit(task) }
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val label = stringResource(if (task.done) R.string.task_undo else R.string.task_done)
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(if (task.done) NotesColors.Accent else NotesColors.Card)
                .border(2.dp, if (task.done) NotesColors.Accent else NotesColors.Muted, CircleShape).clickable(onClickLabel = label) { tasks.toggle(task) },
            contentAlignment = Alignment.Center,
        ) { if (task.done) Icon(Icons.Filled.Check, label, Modifier.size(18.dp), tint = NotesColors.OnAccent) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(task.text, fontSize = 18.sp, color = if (task.done) NotesColors.Muted else NotesColors.Text,
                textDecoration = if (task.done) TextDecoration.LineThrough else null)
            if (task.byArka) Text(stringResource(R.string.by_arka), color = NotesColors.Muted, fontSize = 13.sp)
            task.remindAt?.let { Text(when_(it), color = NotesColors.Accent, fontSize = 13.sp) }
        }
    }

/** «Nueva tarea» (or editing one), with «Añadir un recordatorio.» and «Eliminar» for an existing task. */
@Composable fun TaskDialog(tasks: TasksState, allowNotifications: () -> Unit = {}) {
    val task = tasks.editing ?: return
    var remind by remember(task) { mutableStateOf(task.remindAt) }
    var repeat by remember(task) { mutableStateOf(task.repeat) }
    var picking by remember(task) { mutableStateOf(false) }
    InputDialog(stringResource(if (task.id == 0L) R.string.new_task else R.string.edit_task), task.text, 500, tasks::cancel, { tasks.done(it, remind, repeat) },
        onDelete = if (task.id != 0L) ({ tasks.delete(task) }) else null,
        extra = {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp).clickable { picking = true }, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Alarm, null, tint = if (remind != null) NotesColors.Accent else NotesColors.Muted)
                Spacer(Modifier.width(10.dp))
                Text(remind?.let { at -> when_(at) + if (repeat != com.zirakusa.notas.data.Repeat.ONCE) " · " + repeatName(repeat) else "" } ?: stringResource(R.string.add_reminder), color = if (remind != null) NotesColors.Accent else NotesColors.Text, fontSize = 16.sp)
            }
        })
    if (picking) ReminderPicker(remind, repeat, false, { at, r, _ -> if (at != null) allowNotifications(); remind = at; repeat = if (at == null) com.zirakusa.notas.data.Repeat.ONCE else r; picking = false },
        { picking = false }, withStyle = false)
}

private fun when_(millis: Long): String = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault())
    .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy, HH:mm"))
