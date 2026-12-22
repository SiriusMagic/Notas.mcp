package com.zirakusa.notas.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardVoice
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zirakusa.notas.R
import com.zirakusa.notas.data.AudioMath
import com.zirakusa.notas.data.MindMap
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.Paper
import com.zirakusa.notas.ui.EditorPlatform
import com.zirakusa.notas.ui.Recorder
import com.zirakusa.notas.ui.ShareKind
import com.zirakusa.notas.ui.theme.NotesColors
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID

/** What «Estilo» changes. */
class StyleActions(val skin: (Int) -> Unit, val paper: (Paper) -> Unit, val pickPicture: () -> Unit, val backdrop: (Int, Int) -> Unit, val removePicture: () -> Unit)

/** «Estilo»: the backgrounds, the paper (lines, grid, dots) and your own picture with blur and transparency. */
@Composable fun StylePanel(note: Note, a: StyleActions, onDone: () -> Unit) {
    SkinPanel(note.color, a.skin, onDone) {
        Text(stringResource(R.string.paper), color = NotesColors.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Paper.NONE to R.string.paper_none, Paper.LINES to R.string.paper_lines, Paper.GRID to R.string.paper_grid, Paper.DOTS to R.string.paper_dots)
                .forEach { (p, label) ->
                    val on = note.paper == p
                    Text(stringResource(label), Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) NotesColors.Accent else NotesColors.Chip)
                        .clickable { a.paper(p) }.padding(vertical = 12.dp), color = if (on) NotesColors.OnAccent else NotesColors.Text,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
        }
        Text(stringResource(R.string.own_background), color = NotesColors.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Outlined.Image, stringResource(R.string.pick_background), onClick = a.pickPicture)
            Tile(Icons.Outlined.Delete, stringResource(R.string.remove_background), enabled = note.backdrop != null, onClick = a.removePicture)
        }
        if (note.backdrop != null) {
            var blur by remember(note.id) { mutableFloatStateOf(note.backdropBlur.toFloat()) }
            var fade by remember(note.id) { mutableFloatStateOf(note.backdropFade.toFloat()) }
            Text(stringResource(R.string.blur), fontSize = 15.sp)
            Slider(blur, { blur = it }, valueRange = 0f..25f, onValueChangeFinished = { a.backdrop(blur.toInt(), fade.toInt()) },
                colors = SliderDefaults.colors(thumbColor = NotesColors.Accent, activeTrackColor = NotesColors.Accent))
            Text(stringResource(R.string.transparency), fontSize = 15.sp)
            Slider(fade, { fade = it }, valueRange = 0f..90f, onValueChangeFinished = { a.backdrop(blur.toInt(), fade.toInt()) },
                colors = SliderDefaults.colors(thumbColor = NotesColors.Accent, activeTrackColor = NotesColors.Accent))
            if (android.os.Build.VERSION.SDK_INT < 31) Text(stringResource(R.string.blur_needs_12), color = NotesColors.Muted, fontSize = 13.sp)
        }
    }
}

/**
 * «Compartir»: as text (as always), or a preview of the PDF or the picture, with or without the «Notas» mark, then
 * «Compartir» or «Guardar» (where you choose).
 */
@Composable fun SharePanel(platform: EditorPlatform, watermarkDefault: Boolean, onDone: () -> Unit) {
    var kind by remember { mutableStateOf<ShareKind?>(null) }
    var mark by remember { mutableStateOf(watermarkDefault) }
    val chosen = kind
    if (chosen == null) BottomPanel(onDone) {
        Text(stringResource(R.string.share), fontSize = 20.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Outlined.ShortText, stringResource(R.string.share_text)) { onDone(); platform.share() }
            Tile(Icons.Outlined.PictureAsPdf, stringResource(R.string.share_pdf)) { kind = ShareKind.PDF }
            Tile(Icons.Outlined.Image, stringResource(R.string.share_image)) { kind = ShareKind.IMAGE }
        }
    } else Dialog(onDone, DialogProperties(usePlatformDefaultWidth = false)) {
        val pages: List<Bitmap>? = remember(chosen, mark) {
            if (chosen == ShareKind.PDF) platform.previewPdf(mark, 720) else platform.previewImage(mark)?.let { listOf(it) }
        }
        Column(Modifier.fillMaxSize().background(NotesColors.Background).systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Outlined.Close, stringResource(R.string.close), onClick = onDone)
                Text(stringResource(if (chosen == ShareKind.PDF) R.string.share_pdf else R.string.share_image), Modifier.weight(1f).padding(start = 14.dp), fontSize = 22.sp)
            }
            Row(Modifier.clickable { mark = !mark }, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.watermark), Modifier.weight(1f))
                Switch(mark, { mark = it })
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (pages == null) Text(stringResource(R.string.too_long), Modifier.align(Alignment.Center), color = NotesColors.Danger)
                else LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(pages) { Image(it.asImageBitmap(), stringResource(R.string.preview), Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))) }
                    if (chosen == ShareKind.PDF) item { Text(pluralStringResource(R.plurals.pages_count, pages.size, pages.size), color = NotesColors.Muted) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile(Icons.Outlined.Share, stringResource(R.string.share), enabled = pages != null) { onDone(); platform.send(chosen, mark) }
                Tile(Icons.Outlined.SaveAlt, stringResource(R.string.save), enabled = pages != null) { onDone(); platform.save(chosen, mark) }
            }
        }
    }
}

/** 🎤: «Grabar» (asks for the microphone first, with the reason), «Elegir grabación» from the phone, or «Dictar» to text. */
@Composable fun VoicePanel(platform: EditorPlatform, onRecord: () -> Unit, onDone: () -> Unit) {
    var explain by remember { mutableStateOf(false) }
    BottomPanel(onDone) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Outlined.Mic, stringResource(R.string.record)) { if (platform.canRecord()) onRecord() else explain = true }
            Tile(Icons.Outlined.FolderOpen, stringResource(R.string.pick_recording)) { onDone(); platform.pickRecording() }
            Tile(Icons.Outlined.KeyboardVoice, stringResource(R.string.dictate)) { onDone(); platform.dictate() }
        }
    }
    if (explain) AlertDialog({ explain = false },
        confirmButton = { TextButton({ explain = false; platform.askMicrophone { ok -> if (ok) onRecord() else onDone() } }) { Text(stringResource(R.string.continue_)) } },
        dismissButton = { TextButton({ explain = false }) { Text(stringResource(R.string.cancel)) } },
        icon = { Icon(Icons.Outlined.RecordVoiceOver, null) },
        title = { Text(stringResource(R.string.mic_title)) }, text = { Text(stringResource(R.string.mic_text)) })
}

/** Recording: the time, the sound level as bars, ■ to keep it in the note, ✕ to throw it away. Stops by itself at 30 minutes. */
@Composable fun RecordPanel(platform: EditorPlatform, onSaved: (String, Long) -> Unit, dir: File, onDone: () -> Unit) {
    val recorder = remember { Recorder(platform.audio, { File(dir.apply { mkdirs() }, "${UUID.randomUUID()}.m4a") }) }
    var started by remember { mutableStateOf<Boolean?>(null) }
    fun keep(result: Pair<File, Long>?) { result?.let { (f, ms) -> onSaved(f.name, ms) }; onDone() }
    LaunchedEffect(Unit) {
        started = recorder.start()
        while (recorder.recording) { delay(100); recorder.tick()?.let { keep(it); return@LaunchedEffect } }
    }
    DisposableEffect(Unit) { onDispose { if (recorder.recording) recorder.cancel() } }
    BottomPanel({ recorder.cancel(); onDone() }) {
        if (recorder.failed || started == false) {
            Text(stringResource(R.string.audio_failed), color = NotesColors.Danger)
            return@BottomPanel
        }
        Text(AudioMath.clock(recorder.elapsed), Modifier.fillMaxWidth(), fontSize = 40.sp, fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        val bars = AudioMath.bars(recorder.levels, 40)
        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
            val w = size.width / bars.size
            bars.forEachIndexed { i, level ->
                val h = (level * size.height).coerceAtLeast(3.dp.toPx())
                drawRoundRect(NotesColors.Accent, Offset(i * w + w * 0.2f, (size.height - h) / 2), Size(w * 0.6f, h),
                    androidx.compose.ui.geometry.CornerRadius(w / 2))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Outlined.Close, stringResource(R.string.discard)) { recorder.cancel(); onDone() }
            Box(Modifier.size(72.dp).clip(CircleShape).background(NotesColors.Danger).clickable { keep(recorder.stop()) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Stop, stringResource(R.string.stop_recording), Modifier.size(36.dp), tint = Color.White)
            }
            Box(Modifier.width(52.dp))
        }
    }
}

/** «Mapa mental»: the note's headings and lines as a tree you can move and zoom (only to look at; the note stays text). */
@Composable fun MindMapView(title: String, body: String, onDone: () -> Unit) = Dialog(onDone, DialogProperties(usePlatformDefaultWidth = false)) {
    val nodes = remember(title, body) { MindMap.layout(title, body) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().background(NotesColors.Background).systemBarsPadding()) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ -> scale = (scale * zoom).coerceIn(0.4f, 3f); offset += pan }
        }.graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }) {
            val colW = 200f; val rowH = 64f
            Canvas(Modifier.fillMaxSize()) {
                nodes.forEach { n ->
                    n.parent?.let { p ->
                        val from = nodes[p]
                        drawLine(NotesColors.Muted, Offset((from.x * colW + 170).dp.toPx(), (from.y * rowH + 90).dp.toPx()),
                            Offset((n.x * colW + 16).dp.toPx(), (n.y * rowH + 90).dp.toPx()), 2.dp.toPx())
                    }
                }
            }
            nodes.forEach { n ->
                Text(n.label.ifEmpty { "—" }, Modifier.padding(start = (n.x * colW + 16).dp, top = (n.y * rowH + 72).dp).width(154.dp).heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(12.dp)).background(if (n.level == 0) NotesColors.Accent else NotesColors.Card)
                    .border(1.dp, NotesColors.Chip, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
                    color = if (n.level == 0) NotesColors.OnAccent else NotesColors.Text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Outlined.Close, stringResource(R.string.close), onClick = onDone)
            Text(stringResource(R.string.mind_map), Modifier.padding(start = 14.dp), fontSize = 22.sp)
        }
    }
}
