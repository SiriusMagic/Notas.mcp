package com.zirakusa.notas.ui.screens

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.familia.ui.FamiliaSkeleton
import com.zirakusa.notas.R
import com.zirakusa.notas.data.AiText
import com.zirakusa.notas.data.AiText.Action
import com.zirakusa.notas.data.AiText.Cause
import com.zirakusa.notas.data.AiText.Status
import com.zirakusa.notas.ui.AiClient
import com.zirakusa.notas.ui.AiState
import com.zirakusa.notas.ui.AiState.Step
import com.zirakusa.notas.ui.Editing
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.ui.theme.NotesColors
import kotlinx.coroutines.launch

/**
 * ✦ «Generar / Regenerar» over the selection or the whole note: pick what to do, Arka writes, then a preview with
 * «Aceptar y reemplazar», «Insertar debajo», «Copiar», «Regenerar» and «Cancelar». Closing it cancels a pending request.
 */
@Composable fun AiPanel(e: Editing, client: AiClient, onDone: () -> Unit, start: Action? = null) {
    val scope = rememberCoroutineScope()
    val ai = remember(client) { AiState(client, scope) }
    DisposableEffect(ai) { onDispose { ai.cancel() } }
    LaunchedEffect(ai) { start?.let { ai.start(e, it) } }
    var custom by remember { mutableStateOf(false) }
    BottomPanel(onDone) {
        Text(stringResource(R.string.ai_generate), fontSize = 20.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        when (val step = ai.step) {
            Step.Choose, Step.Empty -> {
                Text(stringResource(if (ai.onSelection(e)) R.string.ai_on_selection else R.string.ai_on_note), color = NotesColors.Muted, fontSize = 15.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action.entries.forEach { a -> Chip(stringResource(label(a))) { if (a == Action.CUSTOM) custom = true else ai.start(e, a) } }
                }
                Text(stringResource(if (step == Step.Empty) R.string.ai_empty else R.string.ai_original_safe), color = NotesColors.Muted, fontSize = 14.sp)
            }
            is Step.Working -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = NotesColors.Accent, strokeWidth = 3.dp)
                    Text(stringResource(R.string.ai_working, stringResource(label(step.action))), fontSize = 16.sp)
                }
                // The shape of the text that is coming, while Arka writes it.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1f, .92f, .6f).forEach { FamiliaSkeleton(Modifier.fillMaxWidth(it).height(14.dp)) }
                }
                Chip(stringResource(R.string.cancel), onClick = ai::cancel)
            }
            is Step.Preview -> Preview(step, ai, e, onDone)
            is Step.Failed -> {
                Text(stringResource(problem(step)), fontSize = 16.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val open = step.status == Status.NO_MODEL_AVAILABLE && step.cause != Cause.BUSY
                    if (open) Chip(stringResource(R.string.ai_open), accent = true, onClick = client::openArka)
                    if (step.status != Status.PERMISSION_DENIED && step.cause != Cause.TOO_LONG) {
                        Chip(stringResource(R.string.ai_retry), accent = !open, onClick = ai::retry)
                    }
                    Chip(stringResource(R.string.cancel), onClick = ai::discard)
                }
            }
        }
    }
    if (custom) InputDialog(stringResource(R.string.ai_custom_title), "", AiText.MAX_INSTRUCTIONS, { custom = false }, { text ->
        custom = false
        if (text.isNotBlank()) ai.start(e, Action.CUSTOM, text)
    })
}

/**
 * ✦ on the list: «Escribir una nota nueva» (Arka writes out the idea in a new note, shown as a preview) or one of the
 * latest notes, which opens with «Generar» ready. Locked notes and the trash are never offered.
 */
@Composable fun AiStart(state: NotesState, onDone: () -> Unit) {
    var idea by remember { mutableStateOf(false) }
    BottomPanel(onDone) {
        Text(stringResource(R.string.ai_notes), fontSize = 20.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Chip(stringResource(R.string.ai_write_new), accent = true) { idea = true }
        val notes = state.visible.filter { !it.locked && it.deletedAt == null }.take(5)
        if (notes.isNotEmpty()) {
            Text(stringResource(R.string.ai_pick_note), color = NotesColors.Muted, fontSize = 15.sp)
            notes.forEach { n ->
                Text(NotesRules.displayTitle(n), Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NotesColors.Chip)
                    .clickable { onDone(); state.openWithAi(n) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(stringResource(R.string.ai_open_note), color = NotesColors.Muted, fontSize = 14.sp)
    }
    if (idea) InputDialog(stringResource(R.string.ai_write_title), "", AiText.MAX_INSTRUCTIONS, { idea = false }, { text ->
        idea = false
        if (text.isNotBlank()) { onDone(); state.writeWithAi(text) }
    })
}

@Composable private fun Preview(step: Step.Preview, ai: AiState, e: Editing, onDone: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember(step) { mutableStateOf(false) }
    val by = step.engineName?.let { stringResource(R.string.ai_by, if (it == AiText.RULES) stringResource(R.string.ai_rules) else it) }
    Text(listOfNotNull(stringResource(label(step.action)), by).joinToString(" · "), color = NotesColors.Muted, fontSize = 14.sp)
    Box(Modifier.fillMaxWidth().heightIn(max = 280.dp).clip(RoundedCornerShape(16.dp)).background(NotesColors.Chip)
        .verticalScroll(rememberScrollState()).padding(14.dp)) {
        SelectionContainer { Text(step.text, fontSize = 16.sp, lineHeight = 23.sp) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(stringResource(R.string.ai_accept), accent = true) { ai.accept(e); onDone() }
        Chip(stringResource(R.string.ai_insert)) { ai.insertBelow(e); onDone() }
        Chip(stringResource(if (copied) R.string.ai_copied else R.string.ai_copy)) {
            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Notas", step.text))) }
            copied = true
        }
        Chip(stringResource(R.string.ai_regenerate), onClick = ai::regenerate)
        Chip(stringResource(R.string.cancel), onClick = ai::discard)
    }
}

@Composable private fun Chip(label: String, accent: Boolean = false, onClick: () -> Unit) =
    Box(Modifier.clip(CircleShape).background(if (accent) NotesColors.Accent else NotesColors.Chip).clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, color = if (accent) NotesColors.OnAccent else Color.Unspecified, fontSize = 15.sp,
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal)
    }

private fun label(a: Action) = when (a) {
    Action.IMPROVE -> R.string.ai_improve
    Action.TECHNICAL -> R.string.ai_technical
    Action.COLLOQUIAL -> R.string.ai_colloquial
    Action.ORGANIZE -> R.string.ai_organize
    Action.SUMMARIZE -> R.string.ai_summarize
    Action.EXPAND -> R.string.ai_expand
    Action.CORRECT -> R.string.ai_correct
    Action.CUSTOM -> R.string.ai_custom
}

private fun problem(f: Step.Failed) = when (f.cause) {
    Cause.OPEN_ARKA -> R.string.ai_open_arka
    Cause.BUSY -> R.string.ai_busy
    Cause.TOO_LONG -> R.string.ai_too_long
    Cause.TOO_MANY -> R.string.ai_too_many
    Cause.UNFINISHED -> R.string.ai_unfinished
    null -> problem(f.status)
}

private fun problem(s: Status) = when (s) {
    Status.NO_MODEL_AVAILABLE -> R.string.ai_no_model
    Status.UNAVAILABLE -> R.string.ai_unavailable
    Status.PERMISSION_DENIED -> R.string.ai_permission
    Status.TIMEOUT -> R.string.ai_timeout
    Status.QUOTA_EXCEEDED -> R.string.ai_quota
    Status.INVALID_REQUEST, Status.INVALID_JSON -> R.string.ai_invalid
    else -> R.string.ai_model_error
}
