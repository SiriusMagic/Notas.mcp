package com.zirakusa.notas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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

/** «Tareas»: pending first, done ones crossed out below. Tap the circle to tick, tap the text to edit. */
@Composable fun TasksList(tasks: TasksState, query: String, onClearQuery: () -> Unit = {}) {
    val list = tasks.visible(query)
    if (list.isEmpty()) {
        // What goes here and what to do: «Nueva tarea», or «Borrar búsqueda» when the search found nothing.
        if (query.isBlank()) FamiliaEmptyState(Icons.Outlined.TaskAlt, stringResource(R.string.no_tasks), stringResource(R.string.tasks_empty_text),
            Modifier.padding(top = 40.dp), stringResource(R.string.new_task), tasks::startNew)
        else FamiliaEmptyState(Icons.Outlined.SearchOff, stringResource(R.string.no_results), stringResource(R.string.results_empty_text),
            Modifier.padding(top = 40.dp), stringResource(R.string.clear_search), onClearQuery)
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.id }) { TaskRow(it, tasks) }
    }
}

@Composable private fun TaskRow(task: Task, tasks: TasksState) =
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(NotesColors.Card).clickable { tasks.edit(task) }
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
