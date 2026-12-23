package com.zirakusa.notas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.Blocks
import com.zirakusa.notas.data.Links
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.Repeat
import com.zirakusa.notas.ui.EditorPlatform
import com.zirakusa.notas.ui.Editing
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.theme.NotesColors
import com.zirakusa.notas.ui.theme.Skins
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class Panel { NONE, AI, FORMAT, CAMERA, DRAW, SKIN, MENU, MOVE, REMIND, SHARE, VOICE, RECORD, MINDMAP }

fun stamp(millis: Long, pattern: String): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern))

/**
 * A note, full screen: top bar (back, ↶ ↷, share, background, ⋮, ✓), date with «N palabras», the reminder, title, the
 * text with its photos, recordings, tables and dividers where they were added, and the insert bar at the bottom. Drawn
 * over its background, paper and own picture. A note in the trash is only read.
 */
@Composable fun EditorScreen(state: NotesState, e: Editing, platform: EditorPlatform, now: Long) {
    val ai = remember(e) { state.takeAiOnOpen() }
    var panel by remember { mutableStateOf(if (ai != null) Panel.AI else Panel.NONE) }
    var viewing by remember { mutableStateOf<Attachment?>(null) }
    var editingPhoto by remember { mutableStateOf<Attachment?>(null) }
    var removeReminder by remember { mutableStateOf(false) }
    var removeAudio by remember { mutableStateOf<Attachment?>(null) }
    LaunchedEffect(e) {
        when (state.takeStart()) {
            NotesState.Start.PICK_PHOTO -> platform.pickPhoto()
            NotesState.Start.TAKE_PHOTO -> platform.takePhoto()
            // The voice widget or «Voz» only open the voice panel: nothing is recorded until the person taps «Grabar».
            NotesState.Start.RECORD -> panel = Panel.VOICE
            null -> Unit
        }
    }
    val focus = LocalFocusManager.current
    val skin = Skins.of(e.note.color)
    Box(Modifier.fillMaxSize()) {
        NoteBackground(e.note, skin, state.attachmentDir)
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            TopBar(state, e, skin.light, onPanel = { panel = it }, onDone = { focus.clearFocus(); e.writing = false; state.saveOpen() })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val info = if (e.readOnly) NotesRules.daysLeft(e.note, now).toInt().let { pluralStringResource(R.plurals.days_left, it, it) }
                    else stamp(e.note.updatedAt.takeIf { it > 0 } ?: now, "dd/MM/yyyy, HH:mm")
                    Text(info, color = skin.muted, fontSize = 14.sp)
                    Text("  ·  " + pluralStringResource(R.plurals.words, e.words, e.words), color = skin.muted, fontSize = 14.sp)
                    if (e.note.byArka) Text("  ·  " + stringResource(R.string.made_by_arka), color = skin.muted, fontSize = 14.sp)
                    if (e.note.locked) Icon(Icons.Outlined.Lock, stringResource(R.string.locked), Modifier.padding(start = 8.dp).size(16.dp), tint = skin.muted)
                }
                e.note.remindAt?.let { at -> ReminderRow(at, e.note.repeat, e.note.alarm, { panel = Panel.REMIND }) { removeReminder = true } }
                val writing = Modifier.onFocusChanged { if (it.isFocused) e.writing = true }
                Field(e.draft.title, e::changeTitle, stringResource(R.string.title_hint), e.readOnly,
                    TextStyle(color = skin.text, fontSize = 28.sp, fontWeight = FontWeight.Bold), writing)
                BlockEditor(e, state.attachmentDir, platform, skin, writing, onOpen = { viewing = it }, onRemove = state::detach)
                val marked = Blocks.files(e.body.text).toSet()
                AttachmentList(e.attachments.filter { it.kind != Attachment.Kind.AUDIO && it.file !in marked }, state.attachmentDir) { viewing = it }
                e.attachments.filter { it.kind == Attachment.Kind.AUDIO && it.file !in marked }.forEach { a ->
                    AudioBlock(a, state.attachmentDir, platform.player, skin, !e.readOnly) { removeAudio = a } }
                Spacer(Modifier.padding(bottom = 96.dp))
            }
            val link = if (e.body.selection.collapsed && e.writing) Links.at(e.body.text, e.body.selection.start) else null
            link?.let { LinkBar(it, platform, skin.light) }
            if (!e.readOnly) EditorToolbar(e, platform, light = skin.light) { panel = it }
        }
        Panels(panel, state, e, platform, now, ai?.action) { panel = it }
        viewing?.let { a ->
            AttachmentViewer(a, state.attachmentDir, !e.readOnly, ViewerActions(onDelete = { state.detach(a); viewing = null },
                onEdit = { editingPhoto = a; viewing = null }, onSave = { platform.exportFile(a) })) { viewing = null }
        }
        editingPhoto?.let { a -> PhotoEditor(a, state.attachmentDir, { platform.replacePhoto(a, it); editingPhoto = null }) { editingPhoto = null } }
        removeAudio?.let { a -> AlertDialog({ removeAudio = null },
            confirmButton = { TextButton({ removeAudio = null; platform.player.pause(); state.detach(a) }) { Text(stringResource(R.string.delete), color = NotesColors.Danger) } },
            dismissButton = { TextButton({ removeAudio = null }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.delete_recording)) }, text = { Text(stringResource(R.string.delete_recording_text)) }) }
        if (removeReminder) AlertDialog({ removeReminder = false },
            confirmButton = { TextButton({ removeReminder = false; state.remindOpen(null) }) { Text(stringResource(R.string.remove), color = NotesColors.Danger) } },
            dismissButton = { TextButton({ removeReminder = false }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.remove_reminder)) })
    }
}

@Composable private fun ReminderRow(at: Long, repeat: Repeat, alarm: Boolean, onEdit: () -> Unit, onRemove: () -> Unit) =
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clickable(onClick = onEdit), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Alarm, null, Modifier.padding(end = 6.dp), tint = NotesColors.Accent)
            val extra = listOfNotNull(repeatName(repeat).takeIf { repeat != Repeat.ONCE }, stringResource(R.string.alarm_style).takeIf { alarm })
            Text((listOf(stamp(at, "dd/MM/yyyy, HH:mm")) + extra).joinToString(" · "), color = NotesColors.Accent, fontSize = 14.sp)
        }
        Icon(Icons.Outlined.Close, stringResource(R.string.remove_reminder), Modifier.padding(start = 8.dp).size(18.dp).clickable(onClick = onRemove), tint = NotesColors.Accent)
    }

@Composable private fun TopBar(state: NotesState, e: Editing, light: Boolean, onPanel: (Panel) -> Unit, onDone: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), light = light, onClick = state::closeEditor)
        Spacer(Modifier.weight(1f))
        if (e.readOnly) return@Row TrashMenu(state, e)
        UndoRedo(e, light)
        Spacer(Modifier.width(6.dp))
        ReadingActions(light, { onPanel(Panel.SHARE) }, onPanel)
        Spacer(Modifier.width(6.dp))
        RoundButton(Icons.Outlined.Check, stringResource(R.string.done), light = light, onClick = onDone)
    }

@Composable private fun TrashMenu(state: NotesState, e: Editing) = Box {
    var open by remember { mutableStateOf(false) }
    RoundButton(Icons.Outlined.MoreVert, stringResource(R.string.more)) { open = true }
    DropdownMenu(open, { open = false }) {
        DropdownMenuItem({ Text(stringResource(R.string.restore)) }, { open = false; state.restore(e.note) })
        DropdownMenuItem({ Text(stringResource(R.string.delete_forever), color = NotesColors.Danger) }, { open = false; state.deleteForever(e.note) })
    }
}

@Composable private fun Field(value: String, onChange: (String) -> Unit, hint: String, readOnly: Boolean, style: TextStyle, modifier: Modifier) =
    BasicTextField(
        value, { onChange(it.take(200)) }, modifier.fillMaxWidth().padding(vertical = 10.dp), readOnly = readOnly, textStyle = style,
        cursorBrush = SolidColor(NotesColors.Accent),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, style = style.copy(color = style.color.copy(alpha = 0.45f))); inner() } },
    )

/** «Repetir» names. */
@Composable fun repeatName(r: Repeat): String = stringResource(when (r) {
    Repeat.ONCE -> R.string.repeat_once; Repeat.DAILY -> R.string.repeat_daily; Repeat.WEEKDAYS -> R.string.repeat_weekdays
    Repeat.WEEKLY -> R.string.repeat_weekly; Repeat.BIWEEKLY -> R.string.repeat_biweekly; Repeat.MONTHLY -> R.string.repeat_monthly
    Repeat.YEARLY -> R.string.repeat_yearly
})

