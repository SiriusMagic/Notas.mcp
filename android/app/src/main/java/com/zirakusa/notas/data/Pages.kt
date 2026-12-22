package com.zirakusa.notas.data

/**
 * «Compartir como PDF / imagen»: how a note's pieces fall on pages (pure, tested in PagesTest). Each piece has a height;
 * a piece taller than a page (a big photo) gets a page of its own and is shrunk to fit. Too many pages, or a picture
 * longer than [MAX_IMAGE_HEIGHT], is «demasiado larga».
 */
object Pages {
    const val MAX_PAGES = 200
    const val MAX_IMAGE_HEIGHT = 30_000

    /** Ranges of piece indexes per page, or null when the note needs more than [MAX_PAGES]. */
    fun split(heights: List<Int>, pageHeight: Int): List<IntRange>? {
        require(pageHeight > 0)
        val pages = mutableListOf<IntRange>()
        var first = 0
        var used = 0
        heights.forEachIndexed { i, h ->
            if (used > 0 && used + h > pageHeight) { pages.add(first until i); first = i; used = 0 }
            used += h
        }
        if (heights.isNotEmpty()) pages.add(first until heights.size)
        if (pages.isEmpty()) pages.add(0 until 0)
        return pages.takeIf { it.size <= MAX_PAGES }
    }

    /** Whether one long picture of [total] pixels can be made. */
    fun imageFits(total: Int) = total in 1..MAX_IMAGE_HEIGHT
}
