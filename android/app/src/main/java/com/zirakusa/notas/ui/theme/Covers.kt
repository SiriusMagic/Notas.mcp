package com.zirakusa.notas.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Folder covers (index kept in the folder; 0 = no cover, the folder icon) and the pastel colours of «Tarjetas de
 * colores». Our own colours; the tools may pick 0–[MAX].
 */
object Covers {
    private fun fade(a: Long, b: Long) = Brush.linearGradient(listOf(Color(a), Color(b)))
    private fun solid(c: Long) = Brush.linearGradient(listOf(Color(c), Color(c)))

    val all: List<Brush?> = listOf(
        null,
        solid(0xFFF5C518), solid(0xFFFF8A65), solid(0xFFF06292), solid(0xFFA78BFA), solid(0xFF4FA3F7), solid(0xFF4CC38A),
        fade(0xFFFFD86F, 0xFFFC6262), fade(0xFF8EC5FC, 0xFFE0C3FC), fade(0xFF43E97B, 0xFF38F9D7), fade(0xFF0E1A2B, 0xFF2B3F5C),
        fade(0xFFFBF9F4, 0xFFD6D4CF),
    )
    const val MAX = 11

    fun of(index: Int): Brush? = all.getOrNull(index)

    /** Soft card colours for «Tarjetas de colores», picked by the note's id so a note keeps its colour. */
    private val pastels = listOf(0xFFFFF4C2, 0xFFFFE0D1, 0xFFFFD9E6, 0xFFE9DEFF, 0xFFD9ECFF, 0xFFD6F5E6, 0xFFF1EBDD).map { Color(it) }
    fun pastel(id: Long): Color = pastels[(id % pastels.size).toInt().let { if (it < 0) -it else it }]
}
