package com.zirakusa.notas.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Layout
import com.zirakusa.notas.data.NoteSort
import com.zirakusa.notas.data.Section
import com.zirakusa.notas.data.TaskSort
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.Tab
import com.zirakusa.notas.ui.TasksState
import com.zirakusa.notas.ui.theme.NotesColors

private val layouts = listOf(
    Triple(Layout.LIST, Icons.AutoMirrored.Outlined.ViewList, R.string.view_list),
    Triple(Layout.CARD, Icons.Outlined.ViewAgenda, R.string.view_card),
    Triple(Layout.GRID, Icons.Outlined.GridView, R.string.view_grid),
)

/** The top-right menu: the three views and «Ordenar» for notes; «Ordenar» for tasks. */
@Composable fun ViewMenu(state: NotesState, tasks: TasksState) = Box {
    var open by remember { mutableStateOf(false) }
    val notes = state.tab == Tab.NOTES
    RoundButton(if (notes) layouts.first { it.first == state.layout }.second else Icons.AutoMirrored.Outlined.Sort, stringResource(R.string.view)) { open = true }
    DropdownMenu(open, { open = false }) {
        @Composable fun item(label: Int, on: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector?, pick: () -> Unit) {
            val tint = if (on) NotesColors.Accent else NotesColors.Text
            DropdownMenuItem({ Text(stringResource(label), color = tint) }, { open = false; pick() }, leadingIcon = icon?.let { { Icon(it, null, tint = tint) } })
        }
        if (notes) {
            layouts.forEach { (layout, icon, label) -> item(label, layout == state.layout, icon) { state.changeLayout(layout) } }
            HorizontalDivider(color = NotesColors.Chip)
            listOf(NoteSort.EDITED to R.string.sort_edited, NoteSort.CREATED to R.string.sort_created, NoteSort.REMINDER to R.string.sort_reminder)
                .forEach { (s, label) -> item(label, s == state.sort, null) { state.changeSort(s) } }
        } else listOf(TaskSort.RECENT to R.string.sort_recent, TaskSort.REMINDER to R.string.sort_reminder)
            .forEach { (s, label) -> item(label, s == tasks.sort, null) { tasks.changeSort(s) } }
    }
}

/** What the bottom bar's buttons do. */
class NewActions(val onAi: () -> Unit, val onNew: () -> Unit, val onPhoto: () -> Unit, val onCamera: () -> Unit, val onVoice: () -> Unit, val onTemplate: () -> Unit)

/** Search (with the recent searches while the box is empty), ✦ and «+» (long press: more kinds of note). */
@Composable fun BottomBar(state: NotesState, modifier: Modifier, a: NewActions) = Column(modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
    var focused by remember { mutableStateOf(false) }
    if (focused && state.query.isEmpty() && state.history.isNotEmpty()) History(state)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).height(56.dp).clip(CircleShape).background(NotesColors.Raised).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, null, tint = NotesColors.Muted)
            Spacer(Modifier.width(10.dp))
            val style = TextStyle(color = NotesColors.Text, fontSize = 18.sp)
            BasicTextField(state.query, { state.query = it.take(200) }, Modifier.weight(1f).onFocusChanged { focused = it.isFocused }, singleLine = true,
                textStyle = style, cursorBrush = SolidColor(NotesColors.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { state.remember(state.query) }),
                decorationBox = { inner -> Box { if (state.query.isEmpty()) Text(stringResource(R.string.search), style = style.copy(color = NotesColors.Muted)); inner() } })
        }
        if (state.tab == Tab.NOTES && state.section != Section.Trash) RoundButton(Icons.Outlined.AutoAwesome, stringResource(R.string.ai_notes), onClick = a.onAi)
        if (state.tab == Tab.TASKS) RoundButton(Icons.Outlined.Add, stringResource(R.string.new_task), onClick = a.onNew)
        else if (state.section != Section.Trash) NewButton(a)
    }
}

@Composable private fun History(state: NotesState) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Outlined.History, stringResource(R.string.search_history), tint = NotesColors.Muted)
    state.history.forEach { q ->
        Text(q, Modifier.clip(CircleShape).background(NotesColors.Chip).combinedClickable { state.query = q }.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 15.sp)
    }
    Text(stringResource(R.string.clear_history), Modifier.clip(CircleShape).combinedClickable(onClick = state::clearHistory).padding(10.dp),
        color = NotesColors.Accent, fontSize = 15.sp)
}

/** «+»: a new note; a long press opens the menu of note kinds. */
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun NewButton(a: NewActions) = Box {
    var menu by remember { mutableStateOf(false) }
    val label = stringResource(R.string.new_note)
    Box(Modifier.size(60.dp).clip(RoundedCornerShape(20.dp)).background(NotesColors.Accent).semantics { contentDescription = label }
        .combinedClickable(onLongClick = { menu = true }, onClick = a.onNew), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Add, null, Modifier.size(32.dp), tint = NotesColors.OnAccent)
    }
    DropdownMenu(menu, { menu = false }) {
        listOf(Triple(Icons.Outlined.NoteAdd, R.string.new_note, a.onNew), Triple(Icons.Outlined.Image, R.string.image_note, a.onPhoto),
            Triple(Icons.Outlined.PhotoCamera, R.string.camera_note, a.onCamera), Triple(Icons.Outlined.Mic, R.string.voice_note_new, a.onVoice),
            Triple(Icons.Outlined.ViewAgenda, R.string.from_template, a.onTemplate)).forEach { (icon, text, run) ->
            DropdownMenuItem({ Text(stringResource(text)) }, { menu = false; run() }, leadingIcon = { Icon(icon, null) })
        }
    }
}

/** «Desde plantilla»: a few local templates (text with headings and boxes); nothing is generated. */
@Composable fun TemplateDialog(onPick: (String, String) -> Unit, onDismiss: () -> Unit) = BottomPanel(onDismiss) {
    Text(stringResource(R.string.from_template), fontSize = 20.sp)
    listOf(R.string.template_shopping to R.string.template_shopping_body, R.string.template_meeting to R.string.template_meeting_body,
        R.string.template_diary to R.string.template_diary_body, R.string.template_reading to R.string.template_reading_body).forEach { (t, b) ->
        val title = stringResource(t); val body = stringResource(b)
        Text(title, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NotesColors.Chip).combinedClickable { onPick(title, body) }
            .padding(16.dp), fontSize = 18.sp)
    }
}
