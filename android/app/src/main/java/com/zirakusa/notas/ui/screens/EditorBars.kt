package com.zirakusa.notas.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zirakusa.notas.R
import com.zirakusa.notas.data.AiText
import com.zirakusa.notas.data.TextEdits
import com.zirakusa.notas.ui.EditorPlatform
import com.zirakusa.notas.ui.Editing
import com.zirakusa.notas.ui.NotesState

@Composable fun UndoRedo(e: Editing, light: Boolean) = IconPill(light) {
    PillIcon(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.undo), light, e.history.canUndo, onClick = e::undo)
    PillIcon(Icons.AutoMirrored.Outlined.Redo, stringResource(R.string.redo), light, e.history.canRedo, onClick = e::redo)
}

/** Share, «Estilo» (background, paper, own picture) and ⋮. */
@Composable fun ReadingActions(light: Boolean, onShare: () -> Unit, onPanel: (Panel) -> Unit) = IconPill(light) {
    PillIcon(Icons.Outlined.Share, stringResource(R.string.share), light, onClick = onShare)
    PillIcon(Icons.Outlined.Checkroom, stringResource(R.string.style), light) { onPanel(Panel.SKIN) }
    PillIcon(Icons.Outlined.MoreVert, stringResource(R.string.more), light) { onPanel(Panel.MENU) }
}

/** The insert bar at the bottom: ✦ Generar, Aa, picture, drawing, checklist, voice, table and divider. */
@Composable fun EditorToolbar(e: Editing, platform: EditorPlatform, light: Boolean, onPanel: (Panel) -> Unit) =
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        IconPill(light) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PillIcon(Icons.Outlined.AutoAwesome, stringResource(R.string.ai_generate), light) { onPanel(Panel.AI) }
                PillIcon(Icons.Outlined.TextFields, stringResource(R.string.format), light) { onPanel(Panel.FORMAT) }
                PillIcon(Icons.Outlined.Image, stringResource(R.string.picture), light) { onPanel(Panel.CAMERA) }
                PillIcon(Icons.Outlined.Draw, stringResource(R.string.drawing), light) { onPanel(Panel.DRAW) }
                PillIcon(Icons.Outlined.TaskAlt, stringResource(R.string.checklist), light) { e.tool(TextEdits::cycleCheck) }
                PillIcon(Icons.Outlined.Mic, stringResource(R.string.voice), light) { onPanel(Panel.VOICE) }
                PillIcon(Icons.Outlined.GridOn, stringResource(R.string.table), light) { e.tool { TextEdits.table(it) } }
                PillIcon(Icons.Outlined.HorizontalRule, stringResource(R.string.divider), light) { e.tool(TextEdits::divider) }
            }
        }
    }

/** Whichever panel is open over the note. */
@Composable fun Panels(panel: Panel, state: NotesState, e: Editing, platform: EditorPlatform, now: Long, aiAction: AiText.Action? = null,
    onPanel: (Panel) -> Unit) {
    val close = { onPanel(Panel.NONE) }
    when (panel) {
        Panel.NONE -> Unit
        Panel.AI -> AiPanel(e, platform.ai, close, aiAction)
        Panel.FORMAT -> FormatPanel(e, close)
        Panel.CAMERA -> CameraPanel(platform, close)
        Panel.SKIN -> StylePanel(e.note, StyleActions(
            skin = { i -> state.changeOpen { it.copy(color = i) } }, paper = state::paperOpen, pickPicture = platform::pickBackdrop,
            backdrop = { blur, fade -> state.backdropOpen(e.note.backdrop, blur, fade) }, removePicture = { state.backdropOpen(null, 0, 0) }), close)
        Panel.DRAW -> DrawingPanel({ platform.saveDrawing(it); close() }, close)
        Panel.MOVE -> MovePanel(state, close)
        Panel.REMIND -> ReminderPicker(e.note.remindAt, e.note.repeat, e.note.alarm, { at, repeat, alarm ->
            if (at != null) platform.allowNotifications(); state.remindOpen(at, repeat, alarm); close() }, close)
        Panel.SHARE -> SharePanel(platform, state.watermark, close)
        Panel.VOICE -> VoicePanel(platform, onRecord = { onPanel(Panel.RECORD) }, onDone = close)
        Panel.RECORD -> { androidx.compose.runtime.DisposableEffect(Unit) { state.recording = true; onDispose { state.recording = false } }; RecordPanel(platform, { file, ms -> state.attach(com.zirakusa.notas.data.Attachment.Kind.AUDIO, file, ms) }, state.attachmentDir, close) }
        Panel.MINDMAP -> MindMapView(e.draft.title, e.draft.body, close)
        Panel.MENU -> NoteMenu(
            e, created = stampCreated(e.note.createdAt.takeIf { it > 0 } ?: now),
            reminder = e.note.remindAt?.let { stampCreated(it) },
            a = MenuActions(
                pin = { state.changeOpen { it.copy(pinned = !it.pinned) } }, background = { onPanel(Panel.SKIN) },
                lock = { state.changeOpen { it.copy(locked = !it.locked) } }, share = { onPanel(Panel.SHARE) }, home = platform::pinToHome,
                remind = { onPanel(Panel.REMIND) }, compress = platform::compressImages, move = { onPanel(Panel.MOVE) },
                delete = state::trashOpen, mindMap = { onPanel(Panel.MINDMAP) },
                previous = if (state.previous != null) state::restorePrevious else null,
            ),
            onDone = close,
        )
    }
}

private fun stampCreated(millis: Long): String = stamp(millis, "dd/MM/yyyy HH:mm")

/** «Mover nota»: «Sin categoría» or one of the folders. */
@Composable fun MovePanel(state: NotesState, onDone: () -> Unit) = BottomPanel(onDone) {
    androidx.compose.material3.Text(stringResource(R.string.move_note), fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp))
    val current = state.editing?.note?.folderId
    (listOf<Pair<Long?, String>>(null to stringResource(R.string.uncategorized)) + state.folders.map { it.id to it.name }).forEach { (id, name) ->
        androidx.compose.material3.Text(name, Modifier.fillMaxWidth().clickable { state.moveOpen(id); onDone() }.padding(vertical = 12.dp),
            color = if (id == current) com.zirakusa.notas.ui.theme.NotesColors.Accent else com.zirakusa.notas.ui.theme.NotesColors.Text,
            fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp))
    }
}
