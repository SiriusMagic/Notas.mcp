package com.zirakusa.notas.data

import kotlin.math.hypot

/**
 * «Dibujo»: the pens and the stroke eraser, without any drawing code (the screen draws). Each pen has five widths
 * ([LEVELS]) between its thinnest and thickest, and its own see-through.
 */
object Strokes {
    const val LEVELS = 5

    /** Acero (thin and sharp), lápiz, acuarela (wide and see-through), marcador, borrador de píxel, borrador de trazo. */
    enum class Pen(val min: Float, val max: Float, val alpha: Float, val erases: Boolean = false, val wholeStrokes: Boolean = false) {
        STEEL(2f, 6f, 1f), PENCIL(3f, 10f, 0.85f), WATERCOLOR(10f, 40f, 0.3f), MARKER(16f, 48f, 0.45f),
        ERASER(20f, 60f, 1f, erases = true), STROKE_ERASER(12f, 40f, 1f, erases = true, wholeStrokes = true),
    }

    /** The width of [pen] at [level] (1 = thinnest … [LEVELS] = thickest; out-of-range levels are clamped). */
    fun width(pen: Pen, level: Int): Float {
        val l = level.coerceIn(1, LEVELS)
        return pen.min + (pen.max - pen.min) * (l - 1) / (LEVELS - 1)
    }

    /** True when the point ([x], [y]) is within [radius] of the line through [points] (x0, y0, x1, y1, …). */
    fun touches(points: FloatArray, x: Float, y: Float, radius: Float): Boolean {
        if (points.size < 2) return false
        if (points.size < 4) return hypot(points[0] - x, points[1] - y) <= radius
        var i = 0
        while (i + 3 < points.size) {
            if (distance(points[i], points[i + 1], points[i + 2], points[i + 3], x, y) <= radius) return true
            i += 2
        }
        return false
    }

    /** Indexes of the strokes the stroke eraser's path ([path]: x0, y0, …) went over, to remove them whole. */
    fun erased(strokes: List<FloatArray>, path: FloatArray, radius: Float): Set<Int> = strokes.indices.filter { s ->
        (0 until path.size / 2).any { touches(strokes[s], path[it * 2], path[it * 2 + 1], radius) }
    }.toSet()

    private fun distance(ax: Float, ay: Float, bx: Float, by: Float, x: Float, y: Float): Float {
        val dx = bx - ax; val dy = by - ay
        val len = dx * dx + dy * dy
        val t = if (len == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / len).coerceIn(0f, 1f)
        return hypot(ax + t * dx - x, ay + t * dy - y)
    }
}
