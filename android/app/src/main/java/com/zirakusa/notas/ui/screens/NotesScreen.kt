package com.zirakusa.notas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.familia.ui.FamiliaEmptyState
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.Section
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.Tab
import com.zirakusa.notas.ui.TasksState
import com.zirakusa.notas.ui.theme.NotesColors

/**
 * Main screen: drawer button, «Notas | Tareas» tabs (or swipe between the two pages), view and sort menu, big title,
 * the list, and search, ✦ and the «+» button at the bottom (a long press on «+» offers a picture, voice or template note).
 */
@Composable fun NotesScreen(state: NotesState, tasks: TasksState, title: String, date: (Note) -> String, allowNotifications: () -> Unit = {},
    marks: (Note) -> Set<com.zirakusa.notas.data.Attachment.Kind> = { emptySet() }, now: Long = System.currentTimeMillis(), onDrawer: () -> Unit) {
    var ai by remember { mutableStateOf(false) }
    var template by remember { mutableStateOf(false) }
    val pager = rememberPagerState(state.tab.ordinal) { Tab.entries.size }
    LaunchedEffect(state.tab) { if (pager.currentPage != state.tab.ordinal) pager.animateScrollToPage(state.tab.ordinal) }
    LaunchedEffect(pager.settledPage) { if (state.tab.ordinal != pager.settledPage) { state.tab = Tab.entries[pager.settledPage]; state.clearSelection() } }
    Box(Modifier.fillMaxSize().background(NotesColors.Background).statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.padding(horizontal = 16.dp)) { if (state.selecting) SelectionTop(state) else TopRow(state, tasks, onDrawer) }
            HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = !state.selecting) { page ->
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    val big = if (page == Tab.TASKS.ordinal) stringResource(R.string.tasks) else title
                    Text(big, Modifier.padding(vertical = 16.dp), fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (page == Tab.TASKS.ordinal) TasksList(tasks, state.query) { state.query = "" } else Body(state, date, marks, now)
                }
            }
        }
        if (state.selecting) SelectionBar(state, Modifier.align(Alignment.BottomCenter))
        else BottomBar(state, Modifier.align(Alignment.BottomCenter), NewActions(
            onAi = { ai = true }, onNew = { if (state.tab == Tab.TASKS) tasks.startNew() else state.newNote() },
            onPhoto = { state.newNoteStarting(NotesState.Start.PICK_PHOTO) }, onCamera = { state.newNoteStarting(NotesState.Start.TAKE_PHOTO) },
            onVoice = { state.newNoteStarting(NotesState.Start.RECORD) }, onTemplate = { template = true }))
        TaskDialog(tasks, allowNotifications)
        if (ai) AiStart(state) { ai = false }
        if (template) TemplateDialog({ t, b -> template = false; state.newNoteWith(t, b) }) { template = false }
    }
}

@Composable private fun TopRow(state: NotesState, tasks: TasksState, onDrawer: () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 8.dp),
    verticalAlignment = Alignment.CenterVertically) {
    RoundButton(Icons.Outlined.ViewSidebar, stringResource(R.string.folders), onClick = onDrawer)
    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Segmented(listOf(stringResource(R.string.notes), stringResource(R.string.tasks)), state.tab.ordinal) { state.tab = Tab.entries[it] }
    }
    ViewMenu(state, tasks)
}

/** While selecting: back (leave selection), how many, and select all. */
@Composable private fun SelectionTop(state: NotesState) = Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    RoundButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onClick = state::clearSelection)
    Text(pluralStringResource(R.plurals.selected, state.selected.size, state.selected.size), Modifier.weight(1f).padding(horizontal = 16.dp),
        fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val all = stringResource(R.string.select_all)
    Box(Modifier.size(52.dp).clip(CircleShape).background(NotesColors.Card).clickable(onClickLabel = all, onClick = state::selectAll),
        contentAlignment = Alignment.Center) { Tick(state.selected.size == state.visible.size) }
}

@Composable private fun Body(state: NotesState, date: (Note) -> String, marks: (Note) -> Set<com.zirakusa.notas.data.Attachment.Kind>, now: Long) {
    if (state.section == Section.Trash && state.visible.isNotEmpty() && !state.selecting) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(pluralStringResource(R.plurals.trash_info, NotesRules.TRASH_DAYS.toInt(), NotesRules.TRASH_DAYS.toInt()), Modifier.weight(1f), color = NotesColors.Muted)
        TextButton(state::emptyTrash) { Text(stringResource(R.string.empty_trash), color = NotesColors.Danger) }
    }
    val notes = state.visible
    if (state.query.isNotBlank() && notes.isNotEmpty())
        Text(pluralStringResource(R.plurals.found, notes.size, notes.size), color = NotesColors.Muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
    if (notes.isEmpty()) EmptyNotes(state)
    else NoteList(if (state.section == Section.Trash) listOf(null to notes) else NotesRules.grouped(notes, now, state.sort), state.layout,
        PaddingValues(bottom = 120.dp), CardActions(date, state.selected, state.selecting,
            onTap = { if (state.selecting) state.toggleSelect(it) else state.open(it) }, onLongPress = state::toggleSelect,
            marks = marks, pastel = state.cardColors, groupName = { groupName(it) }))
}

@Composable fun groupName(g: NotesRules.Group): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return when (g) {
    NotesRules.Group.Pinned -> stringResource(R.string.group_pinned)
    NotesRules.Group.Recent -> stringResource(R.string.group_recent)
    NotesRules.Group.Week -> stringResource(R.string.group_week)
    NotesRules.Group.Month -> stringResource(R.string.group_month)
    is NotesRules.Group.InMonth -> java.time.YearMonth.of(g.year, g.month)
        .format(java.time.format.DateTimeFormatter.ofPattern("LLLL yyyy", locale)).replaceFirstChar { it.titlecase() }
    }
}

/** Nothing here: what goes here and what to do (a search that finds nothing, the trash, or a folder with no notes yet). */
@Composable private fun EmptyNotes(state: NotesState) = when {
    state.query.isNotBlank() -> FamiliaEmptyState(Icons.Outlined.SearchOff, stringResource(R.string.no_results), stringResource(R.string.results_empty_text),
        Modifier.padding(top = 40.dp), stringResource(R.string.clear_search), onAction = { state.query = "" })
    state.section == Section.Trash -> FamiliaEmptyState(Icons.Outlined.DeleteOutline, stringResource(R.string.trash_none_title),
        pluralStringResource(R.plurals.trash_info, NotesRules.TRASH_DAYS.toInt(), NotesRules.TRASH_DAYS.toInt()), Modifier.padding(top = 40.dp))
    else -> FamiliaEmptyState(Icons.Outlined.EditNote, stringResource(R.string.no_notes), stringResource(R.string.notes_empty_text),
        Modifier.padding(top = 40.dp), stringResource(R.string.new_note), state::newNote)
}
