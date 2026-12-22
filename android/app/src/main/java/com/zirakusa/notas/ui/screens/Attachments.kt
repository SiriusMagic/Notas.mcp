package com.zirakusa.notas.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.Crop
import com.zirakusa.notas.ui.theme.NotesColors
import java.io.File

/** Photos and drawings from before 1.0.0 (no mark in the text) under the text, full width; a tap opens one. */
@Composable fun AttachmentList(items: List<Attachment>, dir: File, onOpen: (Attachment) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        items.forEach { a ->
            AsyncImage(File(dir, a.file), null, Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(14.dp)).clickable { onOpen(a) },
                contentScale = ContentScale.Fit)
        }
    }

/** What the photo viewer offers. */
class ViewerActions(val onDelete: () -> Unit, val onEdit: () -> Unit = {}, val onSave: () -> Unit = {})

/** One photo or drawing over everything: pinch to zoom, «Editar» (crop or draw on it), «Guardar imagen» and delete (asks first). */
@Composable fun AttachmentViewer(a: Attachment, dir: File, canEdit: Boolean, actions: ViewerActions, onClose: () -> Unit) =
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        var asking by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().background(NotesColors.Background).systemBarsPadding()) {
            AsyncImage(File(dir, a.file), null, Modifier.fillMaxSize().pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    offset = if (scale == 1f) Offset.Zero else offset + pan
                }
            }.graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }, contentScale = ContentScale.Fit)
            RoundButton(Icons.Outlined.Close, stringResource(R.string.back), Modifier.align(Alignment.TopStart).padding(12.dp), onClick = onClose)
            Row(Modifier.align(Alignment.TopEnd).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RoundButton(Icons.Outlined.SaveAlt, stringResource(R.string.save_image), onClick = actions.onSave)
                if (canEdit) {
                    RoundButton(Icons.Outlined.Edit, stringResource(R.string.edit_photo), onClick = actions.onEdit)
                    RoundButton(Icons.Outlined.Delete, stringResource(R.string.delete)) { asking = true }
                }
            }
        }
        if (asking) AlertDialog({ asking = false },
            confirmButton = { TextButton({ asking = false; actions.onDelete() }) { Text(stringResource(R.string.delete), color = NotesColors.Danger) } },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.delete_photo)) })
    }

/** A line drawn on a photo, in the photo's own pixels. */
private class Stroke2(val points: List<Offset>, val color: Color)

private val doodleInks = listOf(Color(0xFFE53935), Color(0xFFF5C518), Color(0xFF1E88E5), Color(0xFF43A047), Color.White, Color(0xFF111111))

/**
 * «Editar» a photo: «Recortar» (drag the corners or the frame) or «Dibujar» on it; ✓ saves it as a new picture in place
 * of the old one. Large photos are read at most 2048 px wide.
 */
@Composable fun PhotoEditor(a: Attachment, dir: File, onSave: (Bitmap) -> Unit, onClose: () -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
    val bitmap = remember(a) { decode(File(dir, a.file)) }
    if (bitmap == null) { onClose(); return@Dialog }
    var cropping by remember { mutableStateOf(true) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    var rect by remember { mutableStateOf<Crop.Rect?>(null) }
    val strokes = remember { mutableStateListOf<Stroke2>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var ink by remember { mutableStateOf(doodleInks[0]) }
    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundButton(Icons.Outlined.Close, stringResource(R.string.cancel), onClick = onClose)
            Box(Modifier.weight(1f))
            RoundButton(Icons.Outlined.Check, stringResource(R.string.done)) {
                onSave(finish(bitmap, strokes, rect?.let { r -> fit(bitmap, area).let { (scale, ox, oy) -> Crop.toPixels(Crop.Rect(r.left - ox, r.top - oy, r.right - ox, r.bottom - oy),
                    1f / scale, bitmap.width, bitmap.height) } }))
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { area = it }) {
            val (scale, ox, oy) = fit(bitmap, area)
            val shown = Crop.Rect(ox, oy, ox + bitmap.width * scale, oy + bitmap.height * scale)
            if (rect == null && area != IntSize.Zero) rect = shown
            Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            Canvas(Modifier.fillMaxSize().pointerInput(cropping, ink, area) {
                var grabbed: Crop.Handle? = null
                detectDragGestures(
                    onDragStart = { p ->
                        if (cropping) grabbed = rect?.let { Crop.handleAt(it, p.x, p.y, 36.dp.toPx()) } else current = listOf(p)
                    },
                    onDrag = { change, d ->
                        if (cropping) {
                            val r = rect; val h = grabbed
                            if (r != null && h != null) rect = Crop.drag(Crop.Rect(r.left - ox, r.top - oy, r.right - ox, r.bottom - oy), h, d.x, d.y,
                                shown.width, shown.height, 48.dp.toPx()).let { Crop.Rect(it.left + ox, it.top + oy, it.right + ox, it.bottom + oy) }
                        } else current = current + change.position
                    },
                    onDragEnd = {
                        if (!cropping && current.size > 1) strokes.add(Stroke2(current.map { Offset((it.x - ox) / scale, (it.y - oy) / scale) }, ink))
                        current = emptyList()
                    },
                )
            }) {
                strokes.forEach { s -> drawPath(path(s.points.map { Offset(it.x * scale + ox, it.y * scale + oy) }), s.color, style = Stroke(6.dp.toPx() * 0.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                if (current.size > 1) drawPath(path(current), ink, style = Stroke(6.dp.toPx() * 0.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                rect?.let { r ->
                    val dim = Color(0x99000000)
                    drawRect(dim, Offset(0f, 0f), Size(size.width, r.top))
                    drawRect(dim, Offset(0f, r.bottom), Size(size.width, size.height - r.bottom))
                    drawRect(dim, Offset(0f, r.top), Size(r.left, r.height))
                    drawRect(dim, Offset(r.right, r.top), Size(size.width - r.right, r.height))
                    drawRect(Color.White, Offset(r.left, r.top), Size(r.width, r.height), style = Stroke(2.dp.toPx()))
                    listOf(Offset(r.left, r.top), Offset(r.right, r.top), Offset(r.left, r.bottom), Offset(r.right, r.bottom))
                        .forEach { drawCircle(Color.White, 8.dp.toPx(), it) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Outlined.Crop, stringResource(R.string.crop), light = cropping) { cropping = true }
            RoundButton(Icons.Outlined.Draw, stringResource(R.string.doodle), light = !cropping) { cropping = false }
            if (!cropping) Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(ink).clickable { ink = doodleInks[(doodleInks.indexOf(ink) + 1) % doodleInks.size] })
        }
    }
}

private fun path(points: List<Offset>) = Path().apply { if (points.isNotEmpty()) { moveTo(points[0].x, points[0].y); points.drop(1).forEach { lineTo(it.x, it.y) } } }

/** How the picture sits in [area] (ContentScale.Fit): scale and left/top offset. */
private fun fit(b: Bitmap, area: IntSize): Triple<Float, Float, Float> {
    if (area.width == 0 || area.height == 0) return Triple(1f, 0f, 0f)
    val scale = minOf(area.width / b.width.toFloat(), area.height / b.height.toFloat())
    return Triple(scale, (area.width - b.width * scale) / 2, (area.height - b.height * scale) / 2)
}

private fun decode(f: File): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 2048) sample *= 2
    return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample; inMutable = true })
}

/** The drawn lines on the photo, then the crop ([crop] = left, top, width, height in pixels). */
private fun finish(b: Bitmap, strokes: List<Stroke2>, crop: IntArray?): Bitmap {
    val out = b.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = android.graphics.Canvas(out)
    strokes.forEach { s ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.color.toArgb(); strokeWidth = maxOf(4f, b.width / 150f); style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val p = android.graphics.Path().apply { moveTo(s.points[0].x, s.points[0].y); s.points.drop(1).forEach { lineTo(it.x, it.y) } }
        canvas.drawPath(p, paint)
    }
    return if (crop == null) out else Bitmap.createBitmap(out, crop[0], crop[1], crop[2], crop[3])
}
