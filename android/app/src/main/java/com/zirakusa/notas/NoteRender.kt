package com.zirakusa.notas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.print.PrintAttributes
import android.print.pdf.PrintedPdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withRotation
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.AudioMath
import com.zirakusa.notas.data.Blocks
import com.zirakusa.notas.data.Pages
import com.zirakusa.notas.data.Tables
import com.zirakusa.notas.data.TextEdits
import java.io.File
import java.io.OutputStream

/**
 * «Compartir como PDF / imagen»: the note drawn with the platform's Canvas (no extra library): title, date, the text
 * with its formatting, photos and drawings where they are, recordings as a line, tables and dividers. PDF pages are
 * A4 ([PrintedPdfDocument]); the picture is one long PNG. [watermark] adds a faint «Notas» across it.
 */
class NoteRender(
    private val context: Context, private val title: String, private val date: String, private val body: String,
    private val attachments: List<Attachment>, private val dir: File, private val watermark: String?,
) {
    /** One piece of the note, [width] wide, that knows its height and how to draw itself at the top of [canvas]. */
    private class Piece(val height: Int, val draw: (Canvas) -> Unit)

    private fun pieces(width: Int, scale: Float): List<Piece> {
        val out = mutableListOf<Piece>()
        fun text(raw: CharSequence, size: Float, bold: Boolean = false, color: Int = Color.rgb(34, 34, 34), mono: Boolean = false,
            align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, indent: Int = 0) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size * scale; this.color = color
                typeface = Typeface.create(if (mono) Typeface.MONOSPACE else Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
            val left = (indent * 24 * scale).toInt()
            val layout = StaticLayout.Builder.obtain(raw, 0, raw.length, paint, (width - left).coerceAtLeast(1)).setAlignment(align)
                .setLineSpacing(0f, 1.15f).build()
            out.add(Piece(layout.height + (6 * scale).toInt()) { c -> c.withTranslation(left.toFloat(), 0f) { layout.draw(this) } })
        }
        if (title.isNotBlank()) text(TextEdits.plain(title), 24f, bold = true)
        text(date, 11f, color = Color.GRAY)
        val files = attachments.associateBy { it.file }
        Blocks.split(body, files.keys).forEach { piece ->
            when (piece) {
                is Blocks.Text -> if (!piece.phantom) piece.text.split('\n').forEach { line ->
                    val (align, whole) = TextEdits.alignOf(line)
                    val mark = TextEdits.markOf(whole)
                    val level = TextEdits.headings.indexOf(mark)
                    val inner = whole.trimStart('\t')
                    val rest = (if (level >= 0) inner.removePrefix(mark) else inner).let { if (it == TextEdits.DIVIDER) "———" else it }
                        .replace(TextEdits.UNCHECKED, "○ ").replace(TextEdits.CHECKED, "✓ ").let { if (mark == TextEdits.QUOTE) "▎ " + it.removePrefix(mark) else it }
                    val shown = Spans.of(rest)
                    val gravity = when (align) { TextEdits.Align.CENTER -> Layout.Alignment.ALIGN_CENTER; TextEdits.Align.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                        else -> Layout.Alignment.ALIGN_NORMAL }
                    if (shown.isEmpty()) out.add(Piece((10 * scale).toInt()) {})
                    else text(shown, if (level >= 0) listOf(22f, 19f, 17f, 15f)[level] else 13f, bold = level >= 0, align = gravity,
                        indent = TextEdits.indentOf(whole), color = if (mark == TextEdits.QUOTE) Color.rgb(90, 90, 90) else Color.rgb(34, 34, 34))
                }
                is Blocks.Image -> picture(File(dir, piece.file), width)?.let { (bmp, h) ->
                    out.add(Piece(h + (10 * scale).toInt()) { c -> c.drawBitmap(bmp, null, RectF(0f, 0f, width.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG)) })
                }
                is Blocks.Audio -> text("♪ " + context.getString(R.string.voice_note) + "  " + AudioMath.clock(files[piece.file]?.durationMs ?: 0), 12f, color = Color.DKGRAY)
                is Blocks.Divider -> out.add(Piece((18 * scale).toInt()) { c ->
                    c.drawLine(0f, 9 * scale, width.toFloat(), 9 * scale, Paint().apply { color = Color.LTGRAY; strokeWidth = scale })
                })
                is Blocks.Table -> Tables.render(piece.cells).forEach { text(it, 11f, mono = true) }
            }
        }
        // Photos and drawings from before 1.0.0 that have no mark in the text go at the end, as the editor shows them.
        attachments.filter { it.kind != Attachment.Kind.AUDIO && it.file !in Blocks.files(body) }.forEach { a ->
            picture(File(dir, a.file), width)?.let { (bmp, h) ->
                out.add(Piece(h + (10 * scale).toInt()) { c -> c.drawBitmap(bmp, null, RectF(0f, 0f, width.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG)) })
            }
        }
        return out
    }

    private fun picture(file: File, width: Int): Pair<Bitmap, Int>? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= width) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        return bmp to (bmp.height * width / bmp.width.toFloat()).toInt()
    }

    private fun mark(canvas: Canvas, w: Int, h: Int, scale: Float) {
        val text = watermark ?: return
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 0, 0, 0); textSize = 40 * scale; typeface = Typeface.DEFAULT_BOLD }
        val step = 220 * scale
        canvas.withRotation(-30f, w / 2f, h / 2f) {
            var y = -h.toFloat()
            while (y < h * 2) { var x = -w.toFloat(); while (x < w * 2) { drawText(text, x, y, paint); x += step * 1.6f }; y += step }
        }
    }

    /** A4 pages (points), [MARGIN] around; null when the note needs more than [Pages.MAX_PAGES]. */
    private fun layoutPages(): Pair<List<Piece>, List<IntRange>>? {
        val pieces = pieces(PAGE_W - 2 * MARGIN, 1f)
        val fit = pieces.map { it.height.coerceAtMost(PAGE_H - 2 * MARGIN) }
        return Pages.split(fit, PAGE_H - 2 * MARGIN)?.let { pieces to it }
    }

    private fun drawPage(canvas: Canvas, pieces: List<Piece>, range: IntRange, scale: Float) {
        canvas.drawColor(Color.WHITE)
        canvas.withScale(scale, scale) {
            translate(MARGIN.toFloat(), MARGIN.toFloat())
            range.forEach { i ->
                val p = pieces[i]
                val room = (PAGE_H - 2 * MARGIN).toFloat()
                val shrink = if (p.height > room) room / p.height else 1f
                withScale(shrink, shrink) { p.draw(this) }
                translate(0f, p.height.coerceAtMost(PAGE_H - 2 * MARGIN).toFloat())
            }
        }
        mark(canvas, (PAGE_W * scale).toInt(), (PAGE_H * scale).toInt(), scale)
    }

    /** Writes the PDF; false when the note is too long. */
    fun writePdf(out: OutputStream): Boolean {
        val (pieces, pages) = layoutPages() ?: return false
        val attrs = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setResolution(PrintAttributes.Resolution("notas", "notas", 300, 300)).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build()
        val doc = PrintedPdfDocument(context, attrs)
        try {
            pages.forEach { range ->
                val page = doc.startPage(doc.pages.size)
                drawPage(page.canvas, pieces, range, page.canvas.width / PAGE_W.toFloat())
                doc.finishPage(page)
            }
            doc.writeTo(out)
        } finally { doc.close() }
        return true
    }

    /** Small pictures of the PDF pages for the preview ([width] px each); null when too long. */
    fun previewPages(width: Int): List<Bitmap>? {
        val (pieces, pages) = layoutPages() ?: return null
        val scale = width / PAGE_W.toFloat()
        return pages.map { range -> createBitmap(width, (PAGE_H * scale).toInt()).also { drawPage(Canvas(it), pieces, range, scale) } }
    }

    /** The note as one long picture [width] px wide; null when it would be longer than [Pages.MAX_IMAGE_HEIGHT]. */
    fun image(width: Int = 1080): Bitmap? {
        val scale = width / 400f
        val pad = (20 * scale).toInt()
        val pieces = pieces(width - 2 * pad, scale)
        val height = pieces.sumOf { it.height } + 2 * pad
        if (!Pages.imageFits(height)) return null
        val bmp = createBitmap(width, height)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        c.withTranslation(pad.toFloat(), pad.toFloat()) { pieces.forEach { it.draw(this); translate(0f, it.height.toFloat()) } }
        mark(c, width, height, scale / 2)
        return bmp
    }

    companion object {
        /** A4 in points (1/72 inch). */
        const val PAGE_W = 595
        const val PAGE_H = 842
        const val MARGIN = 40
    }
}

/** The inline marks of one line (**bold**, *italic*, __underline__, ~~strike~~, size, colour, highlight) as Android spans. */
object Spans {
    private val rules: List<Pair<Regex, (String) -> Any?>> = listOf(
        Regex("\\*\\*(.+?)\\*\\*") to { _ -> StyleSpan(Typeface.BOLD) },
        Regex("~~(.+?)~~") to { _ -> StrikethroughSpan() },
        Regex("__(.+?)__") to { _ -> UnderlineSpan() },
        Regex("(?<!\\*)\\*(?=[^\\s*])(.+?)(?<=[^\\s*])\\*(?!\\*)") to { _ -> StyleSpan(Typeface.ITALIC) },
        Regex("\\[size=(\\d{1,2})\\](.+?)\\[/size\\]") to { v -> v.toIntOrNull()?.let { AbsoluteSizeSpan(it * 3 / 4, true) } },
        Regex("\\[color=(#[0-9A-Fa-f]{6})\\](.+?)\\[/color\\]") to { v -> ForegroundColorSpan(v.toColorInt()) },
        Regex("\\[bg=(#[0-9A-Fa-f]{6})\\](.+?)\\[/bg\\]") to { v -> BackgroundColorSpan(v.toColorInt()) },
    )

    /** [line] with its marks; the marks are taken away and their style stays. */
    fun of(line: String): CharSequence {
        val sb = SpannableStringBuilder(line)
        for ((regex, span) in rules) {
            var guard = 0
            while (guard++ < 200) {
                val m = regex.find(sb) ?: break
                val inner = m.groups[m.groups.size - 1]!!
                val value = if (m.groups.size > 2) m.groupValues[1] else ""
                val start = m.range.first
                val innerLen = inner.range.last - inner.range.first + 1
                sb.delete(inner.range.last + 1, m.range.last + 1)
                sb.delete(start, inner.range.first)
                span(value)?.let { sb.setSpan(it, start, start + innerLen, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            }
        }
        return sb
    }
}
