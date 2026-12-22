package com.zirakusa.notas.data

/** «Recortar» a photo: the kept rectangle, moved and resized inside the picture (pure, tested in CropTest). */
object Crop {
    data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width get() = right - left
        val height get() = bottom - top
    }
    enum class Handle { MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    /** Drags [handle] by (dx, dy), keeping the rectangle inside [width]×[height] and at least [min] on each side. */
    fun drag(r: Rect, handle: Handle, dx: Float, dy: Float, width: Float, height: Float, min: Float): Rect = when (handle) {
        Handle.MOVE -> {
            val x = dx.coerceIn(-r.left, width - r.right)
            val y = dy.coerceIn(-r.top, height - r.bottom)
            Rect(r.left + x, r.top + y, r.right + x, r.bottom + y)
        }
        Handle.TOP_LEFT -> r.copy(left = (r.left + dx).coerceIn(0f, r.right - min), top = (r.top + dy).coerceIn(0f, r.bottom - min))
        Handle.TOP_RIGHT -> r.copy(right = (r.right + dx).coerceIn(r.left + min, width), top = (r.top + dy).coerceIn(0f, r.bottom - min))
        Handle.BOTTOM_LEFT -> r.copy(left = (r.left + dx).coerceIn(0f, r.right - min), bottom = (r.bottom + dy).coerceIn(r.top + min, height))
        Handle.BOTTOM_RIGHT -> r.copy(right = (r.right + dx).coerceIn(r.left + min, width), bottom = (r.bottom + dy).coerceIn(r.top + min, height))
    }

    /** Which handle a touch at (x, y) grabs: a corner within [reach], else the inside, else null. */
    fun handleAt(r: Rect, x: Float, y: Float, reach: Float): Handle? {
        fun near(px: Float, py: Float) = kotlin.math.abs(x - px) <= reach && kotlin.math.abs(y - py) <= reach
        return when {
            near(r.left, r.top) -> Handle.TOP_LEFT
            near(r.right, r.top) -> Handle.TOP_RIGHT
            near(r.left, r.bottom) -> Handle.BOTTOM_LEFT
            near(r.right, r.bottom) -> Handle.BOTTOM_RIGHT
            x in r.left..r.right && y in r.top..r.bottom -> Handle.MOVE
            else -> null
        }
    }

    /** The rectangle from screen units to the picture's pixels ([scale] = pixels per screen unit), inside the picture. */
    fun toPixels(r: Rect, scale: Float, width: Int, height: Int): IntArray {
        val l = (r.left * scale).toInt().coerceIn(0, width - 1)
        val t = (r.top * scale).toInt().coerceIn(0, height - 1)
        val w = (r.width * scale).toInt().coerceIn(1, width - l)
        val h = (r.height * scale).toInt().coerceIn(1, height - t)
        return intArrayOf(l, t, w, h)
    }
}
