package com.zirakusa.notas.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoFixNormal
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.zirakusa.notas.R
import com.zirakusa.notas.data.Strokes
import com.zirakusa.notas.data.Strokes.Pen
import com.zirakusa.notas.ui.theme.NotesColors

/** One line drawn with a finger, with its pen and width. */
class Line(val points: List<Offset>, val color: Color, val pen: Pen, val width: Float = Strokes.width(pen, 3))

private val inks = listOf(Color(0xFF111111), Color(0xFFE53935), Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFF5C518), Color(0xFF8E24AA))

private fun List<Offset>.flat() = FloatArray(size * 2).also { a -> forEachIndexed { i, o -> a[i * 2] = o.x; a[i * 2 + 1] = o.y } }

/**
 * Drawing on white paper with acero, lápiz, acuarela, marcador and the two erasers (de píxel paints white, de trazo removes
 * whole lines it touches), each with five widths. ✓ hands over the picture, ✕ throws it away, ↶ undoes the last change.
 */
@Composable fun DrawingPanel(onSave: (Bitmap) -> Unit, onClose: () -> Unit) {
    val lines = remember { mutableStateListOf<Line>() }
    val undo = remember { mutableStateListOf<List<Line>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var pen by remember { mutableStateOf(Pen.STEEL) }
    var level by remember { mutableIntStateOf(3) }
    var ink by remember { mutableStateOf(inks[0]) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun finish() {
        val pts = current; current = emptyList()
        if (pts.isEmpty()) return
        if (pen.wholeStrokes) {
            val gone = Strokes.erased(lines.map { it.points.flat() }, pts.flat(), Strokes.width(pen, level) / 2)
            if (gone.isEmpty()) return
            undo.add(lines.toList()); val keep = lines.filterIndexed { i, _ -> i !in gone }; lines.clear(); lines.addAll(keep)
        } else { undo.add(lines.toList()); lines.add(Line(pts, if (pen.erases) Color.White else ink, pen, Strokes.width(pen, level))) }
    }
    Column(Modifier.fillMaxSize().background(NotesColors.Background).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Outlined.Close, stringResource(R.string.cancel), onClick = onClose)
            Box(Modifier.weight(1f))
            RoundButton(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.undo), enabled = undo.isNotEmpty()) {
                val back = undo.removeAt(undo.lastIndex); lines.clear(); lines.addAll(back)
            }
            Box(Modifier.size(12.dp))
            RoundButton(Icons.Outlined.Check, stringResource(R.string.done), enabled = lines.isNotEmpty()) { onSave(render(lines, size)) }
        }
        Canvas(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                .onSizeChanged { size = it }
                .pointerInput(pen, ink, level) {
                    detectDragGestures(
                        onDragStart = { current = listOf(it) },
                        onDrag = { change, _ -> current = current + change.position },
                        onDragEnd = { finish() },
                    )
                },
        ) {
            val drawing = if (pen.wholeStrokes || current.isEmpty()) lines.toList()
                else lines + Line(current, if (pen.erases) Color.White else ink, pen, Strokes.width(pen, level))
            drawing.forEach { line ->
                if (line.points.size > 1) drawPath(path(line.points), line.color.copy(alpha = line.pen.alpha),
                    style = Stroke(line.width, cap = if (line.pen == Pen.STEEL) StrokeCap.Square else StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        // «Grosor»: five widths of the chosen pen.
        val widthLabel = stringResource(R.string.pen_width)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            (1..Strokes.LEVELS).forEach { l ->
                Box(Modifier.padding(horizontal = 8.dp).size(36.dp).clip(CircleShape).background(if (l == level) NotesColors.Accent else NotesColors.Card)
                    .clickable(onClickLabel = "$widthLabel $l") { level = l }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size((4 + l * 4).dp).clip(CircleShape).background(if (l == level) NotesColors.OnAccent else NotesColors.Text))
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            val next = inks[(inks.indexOf(ink) + 1) % inks.size]
            Box(Modifier.size(40.dp).clip(CircleShape).background(ink).border(3.dp, NotesColors.Text, CircleShape).clickable(onClickLabel = stringResource(R.string.ink)) { ink = next })
            Tool(Icons.Outlined.Create, R.string.steel, pen == Pen.STEEL) { pen = Pen.STEEL }
            Tool(Icons.Outlined.Edit, R.string.pencil, pen == Pen.PENCIL) { pen = Pen.PENCIL }
            Tool(Icons.Outlined.WaterDrop, R.string.watercolor, pen == Pen.WATERCOLOR) { pen = Pen.WATERCOLOR }
            Tool(Icons.Outlined.Brush, R.string.marker, pen == Pen.MARKER) { pen = Pen.MARKER }
            Tool(Icons.Outlined.AutoFixNormal, R.string.eraser, pen == Pen.ERASER) { pen = Pen.ERASER }
            Tool(Icons.Outlined.LayersClear, R.string.stroke_eraser, pen == Pen.STROKE_ERASER) { pen = Pen.STROKE_ERASER }
        }
    }
}

@Composable private fun Tool(icon: ImageVector, label: Int, on: Boolean, onClick: () -> Unit) =
    Box(Modifier.size(44.dp).clip(CircleShape).background(if (on) NotesColors.Accent else NotesColors.Card).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { Icon(icon, stringResource(label), tint = if (on) NotesColors.OnAccent else NotesColors.Text) }

private fun path(points: List<Offset>) = Path().apply { moveTo(points[0].x, points[0].y); points.drop(1).forEach { lineTo(it.x, it.y) } }

/** The drawing as a picture the size of the paper. */
fun render(lines: List<Line>, size: IntSize): Bitmap {
    val bitmap = createBitmap(size.width.coerceAtLeast(1), size.height.coerceAtLeast(1))
    val canvas = android.graphics.Canvas(bitmap).apply { drawColor(android.graphics.Color.WHITE) }
    lines.filter { it.points.size > 1 }.forEach { line ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = line.color.copy(alpha = line.pen.alpha).toArgb(); strokeWidth = line.width
            style = Paint.Style.STROKE; strokeCap = if (line.pen == Pen.STEEL) Paint.Cap.SQUARE else Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val p = android.graphics.Path().apply { moveTo(line.points[0].x, line.points[0].y); line.points.drop(1).forEach { lineTo(it.x, it.y) } }
        canvas.drawPath(p, paint)
    }
    return bitmap
}
