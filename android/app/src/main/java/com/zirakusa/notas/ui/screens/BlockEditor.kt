package com.zirakusa.notas.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.AudioMath
import com.zirakusa.notas.data.Blocks
import com.zirakusa.notas.data.Links
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.Paper
import com.zirakusa.notas.data.Tables
import com.zirakusa.notas.ui.EditorPlatform
import com.zirakusa.notas.ui.Editing
import com.zirakusa.notas.ui.LinkAction
import com.zirakusa.notas.ui.NoteFormat
import com.zirakusa.notas.ui.SoundPlayer
import com.zirakusa.notas.ui.theme.NotesColors
import com.zirakusa.notas.ui.theme.Skin
import com.zirakusa.notas.ui.theme.skin
import kotlinx.coroutines.delay
import java.io.File

/** The note's background: its colour, its paper (lines, grid, dots) and its own picture, softened. */
@Composable fun NoteBackground(note: Note, skin: Skin, dir: File) = Box(Modifier.fillMaxSize()) {
    val pattern = when (note.paper) { Paper.LINES -> Skin.Pattern.LINES; Paper.GRID -> Skin.Pattern.GRID; Paper.DOTS -> Skin.Pattern.DOTS; Paper.NONE -> skin.pattern }
    val ink = if (note.paper == Paper.NONE) skin.ink else if (skin.light) Color(0x33000000) else Color(0x33FFFFFF)
    Box(Modifier.fillMaxSize().skin(skin.copy(pattern = Skin.Pattern.NONE)))
    note.backdrop?.let { file ->
        // Blur needs Android 12; on older phones the picture shows sharp (only softened by its transparency).
        val blur = if (Build.VERSION.SDK_INT >= 31) Modifier.blur(note.backdropBlur.coerceIn(0, 25).dp) else Modifier
        AsyncImage(File(dir, file), null, Modifier.fillMaxSize().then(blur).alpha(1f - note.backdropFade.coerceIn(0, 90) / 100f), contentScale = ContentScale.Crop)
    }
    Box(Modifier.fillMaxSize().skin(skin.copy(brush = SolidColor(Color.Transparent), pattern = pattern, ink = ink)))
}

/**
 * The text of the note in pieces, with its photos, recordings, tables and dividers where their marks are. Each text
 * piece is its own box but edits the one note text (same undo, same lists); empty boxes between blocks let you write
 * between them.
 */
@Composable fun BlockEditor(e: Editing, dir: File, platform: EditorPlatform, skin: Skin, modifier: Modifier, onOpen: (Attachment) -> Unit,
    onRemove: (Attachment) -> Unit) {
    val files = e.attachments.associateBy { it.file }
    val pieces = e.pieces
    val format = remember(skin) { NoteFormat(skin.muted, NotesColors.Accent) }
    val style = TextStyle(color = skin.text, fontSize = 18.sp, lineHeight = 27.sp)
    var removing by remember { mutableStateOf<Attachment?>(null) }
    pieces.forEachIndexed { i, piece ->
        key(piece::class, piece.from) {
            when (piece) {
                is Blocks.Text -> {
                    val only = pieces.size == 1
                    BasicTextField(e.valueOf(piece), { e.changePiece(piece, it) }, modifier.fillMaxWidth().padding(vertical = if (piece.phantom) 0.dp else 6.dp),
                        readOnly = e.readOnly, textStyle = style, cursorBrush = SolidColor(NotesColors.Accent), visualTransformation = format,
                        decorationBox = { inner -> Box { if (only && piece.text.isEmpty()) Text(stringResource(R.string.body_hint), color = skin.muted, fontSize = 18.sp); inner() } })
                }
                is Blocks.Image -> files[piece.file]?.let { a ->
                    AsyncImage(File(dir, a.file), null, Modifier.padding(vertical = 6.dp).fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(14.dp))
                        .clickable { onOpen(a) }, contentScale = ContentScale.Fit)
                }
                is Blocks.Audio -> files[piece.file]?.let { a -> AudioBlock(a, dir, platform.player, skin, !e.readOnly) { removing = a } }
                is Blocks.Divider -> DividerBlock(skin, !e.readOnly) { e.replaceLines(piece.from, piece.to, emptyList()) }
                is Blocks.Table -> TableBlock(piece.cells, skin, !e.readOnly) { e.replaceLines(piece.from, piece.to, Tables.render(it)) }
            }
        }
        if (i == pieces.lastIndex && piece !is Blocks.Text) Box(Modifier.padding(bottom = 4.dp))
    }
    removing?.let { a ->
        AlertDialog({ removing = null },
            confirmButton = { TextButton({ removing = null; platform.player.pause(); onRemove(a) }) {
                Text(stringResource(R.string.delete), color = NotesColors.Danger) } },
            dismissButton = { TextButton({ removing = null }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.delete_recording)) }, text = { Text(stringResource(R.string.delete_recording_text)) })
    }
}

/** A recording: ▶/❚❚, how far, the bar to move through it and its length; ⋯ deletes it (after asking). */
@Composable fun AudioBlock(a: Attachment, dir: File, player: SoundPlayer, skin: Skin, canDelete: Boolean, onDelete: () -> Unit) {
    val file = File(dir, a.file)
    var playing by remember { mutableStateOf(player.playing(file)) }
    var position by remember { mutableFloatStateOf(player.position(file).toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        while (playing) {
            if (!dragging) position = player.position(file).toFloat()
            playing = player.playing(file)
            delay(200)
        }
    }
    val total = a.durationMs.coerceAtLeast(1).toFloat()
    Row(Modifier.padding(vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(skin.ink.copy(alpha = 0.12f)).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton({
            if (playing) { player.pause(); playing = false } else playing = player.play(file, position.toInt().takeIf { it < total - 300 } ?: 0)
        }) { Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, stringResource(if (playing) R.string.pause else R.string.play), tint = NotesColors.Accent) }
        Text(AudioMath.clock(position.toLong()), color = skin.muted, fontSize = 13.sp)
        Slider(position.coerceIn(0f, total), { dragging = true; position = it }, Modifier.weight(1f).padding(horizontal = 8.dp), valueRange = 0f..total,
            onValueChangeFinished = { dragging = false; player.seek(position.toInt()) },
            colors = SliderDefaults.colors(thumbColor = NotesColors.Accent, activeTrackColor = NotesColors.Accent))
        Text(AudioMath.clock(a.durationMs), color = skin.muted, fontSize = 13.sp)
        if (canDelete) IconButton(onDelete) { Icon(Icons.Outlined.Delete, stringResource(R.string.delete_recording), tint = skin.muted) }
    }
}

@Composable private fun DividerBlock(skin: Skin, canRemove: Boolean, onRemove: () -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically) {
    HorizontalDivider(Modifier.weight(1f), thickness = 1.dp, color = skin.muted.copy(alpha = 0.6f))
    if (canRemove) IconButton(onRemove, Modifier.size(32.dp)) { Icon(Icons.Outlined.Close, stringResource(R.string.remove_divider), Modifier.size(16.dp), tint = skin.muted) }
}

/** An editable table: each cell a small box; ⋯ adds or removes rows and columns. */
@Composable private fun TableBlock(cells: List<List<String>>, skin: Skin, canEdit: Boolean, onChange: (List<List<String>>) -> Unit) {
    var menu by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var focus by remember { mutableStateOf(0 to 0) }
    Row(Modifier.padding(vertical = 6.dp)) {
        Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) { Column(Modifier.border(1.dp, skin.muted.copy(alpha = 0.5f), RoundedCornerShape(8.dp))) {
            cells.forEachIndexed { r, row ->
                Row {
                    row.forEachIndexed { c, cell ->
                        BasicTextField(cell, { onChange(Tables.set(cells, r, c, it)) },
                            Modifier.width(110.dp).border(0.5.dp, skin.muted.copy(alpha = 0.35f)).padding(8.dp)
                                .onFocusChanged { if (it.isFocused) focus = r to c }, readOnly = !canEdit,
                            textStyle = TextStyle(color = skin.text, fontSize = 15.sp, fontFamily = FontFamily.Default), cursorBrush = SolidColor(NotesColors.Accent),
                            singleLine = true)
                    }
                }
            }
        } }
        if (canEdit) Box {
            IconButton({ menu = focus }) { Icon(Icons.Outlined.MoreHoriz, stringResource(R.string.table_edit), tint = skin.muted) }
            DropdownMenu(menu != null, { menu = null }) {
                val (r, c) = menu ?: (0 to 0)
                listOf(
                    R.string.table_add_row to { onChange(Tables.addRow(cells, cells.lastIndex)) },
                    R.string.table_add_column to { onChange(Tables.addColumn(cells, (cells.firstOrNull()?.size ?: 1) - 1)) },
                    R.string.table_remove_row to { onChange(Tables.removeRow(cells, r.coerceAtMost(cells.lastIndex))) },
                    R.string.table_remove_column to { onChange(Tables.removeColumn(cells, c)) },
                ).forEach { (label, run) -> DropdownMenuItem({ Text(stringResource(label)) }, { menu = null; run() }) }
            }
        }
    }
}

/** Under a phone number, e-mail or web address at the cursor: open it, call, write, add as contact or copy. */
@Composable fun LinkBar(link: Links.Link, platform: EditorPlatform, light: Boolean) = Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    horizontalArrangement = Arrangement.Center) {
    IconPill(light) {
        when (link.kind) {
            Links.Kind.URL -> PillIcon(Icons.Outlined.OpenInNew, stringResource(R.string.link_open), light) { platform.link(link, LinkAction.OPEN) }
            Links.Kind.EMAIL -> {
                PillIcon(Icons.Outlined.OpenInNew, stringResource(R.string.link_mail), light) { platform.link(link, LinkAction.OPEN) }
                PillIcon(Icons.Outlined.PersonAdd, stringResource(R.string.link_contact), light) { platform.link(link, LinkAction.CONTACT) }
            }
            Links.Kind.PHONE -> {
                PillIcon(Icons.Outlined.Call, stringResource(R.string.link_call), light) { platform.link(link, LinkAction.CALL) }
                PillIcon(Icons.Outlined.Sms, stringResource(R.string.link_message), light) { platform.link(link, LinkAction.MESSAGE) }
                PillIcon(Icons.Outlined.PersonAdd, stringResource(R.string.link_contact), light) { platform.link(link, LinkAction.CONTACT) }
            }
        }
        PillIcon(Icons.Outlined.ContentCopy, stringResource(R.string.copy), light) { platform.link(link, LinkAction.COPY) }
    }
}

