package com.zirakusa.notas.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.zirakusa.notas.data.TextEdits

/**
 * Shows the plain-text marks of a note as formatting, without changing a single character position:
 * headings bigger, **bold**, *italic*, __underline__, ~~strike~~, size, colour and highlight, centred or right-aligned
 * lines, indent, quotes with a bar, ☐/☑ as round boxes (done lines crossed out) and tables in monospace. The marks
 * themselves are drawn faint (or invisible), so what is stored stays plain text.
 */
class NoteFormat(private val muted: Color, private val accent: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString) = TransformedText(format(text.text), OffsetMapping.Identity)

    fun format(raw: String): AnnotatedString {
        val shown = StringBuilder(raw)
        val hidden = SpanStyle(color = Color.Transparent, fontSize = 1.sp)
        val faint = SpanStyle(color = muted.copy(alpha = 0.5f))
        val styles = mutableListOf<Triple<Any, Int, Int>>()
        fun span(s: Any, from: Int, to: Int) { if (to > from) styles.add(Triple(s, from, to)) }
        var start = 0
        for (line in raw.split('\n')) {
            val end = start + line.length
            val (align, inner) = TextEdits.alignOf(line)
            val innerStart = start + (line.indexOf(inner).takeIf { align != TextEdits.Align.LEFT } ?: 0)
            if (align != TextEdits.Align.LEFT) {
                span(hidden, start, innerStart); span(hidden, innerStart + inner.length, end)
            }
            val tabs = TextEdits.indentOf(inner)
            span(hidden, innerStart, innerStart + tabs)
            val textAlign = when (align) { TextEdits.Align.CENTER -> TextAlign.Center; TextEdits.Align.RIGHT -> TextAlign.End; else -> null }
            if (textAlign != null || tabs > 0) span(ParagraphStyle(textAlign = textAlign ?: TextAlign.Unspecified,
                textIndent = if (tabs > 0) TextIndent((tabs * 24).sp, (tabs * 24).sp) else null), start, end + if (end < raw.length) 1 else 0)
            val at = innerStart + tabs
            val rest = inner.substring(tabs)
            val mark = TextEdits.markOf(inner)
            val lineEnd = innerStart + inner.length
            when {
                mark in TextEdits.headings -> {
                    val level = TextEdits.headings.indexOf(mark)
                    span(hidden, at, at + mark.length)
                    span(SpanStyle(fontSize = listOf(26, 23, 20, 18)[level].sp, fontWeight = FontWeight.Bold), at + mark.length, lineEnd)
                }
                mark == TextEdits.UNCHECKED -> { shown.setCharAt(at, '○'); span(SpanStyle(color = muted, fontWeight = FontWeight.Bold), at, at + 1) }
                mark == TextEdits.CHECKED -> {
                    shown.setCharAt(at, '◉')
                    span(SpanStyle(color = accent, fontWeight = FontWeight.Bold), at, at + 1)
                    span(SpanStyle(color = muted, textDecoration = TextDecoration.LineThrough), at + 2, lineEnd)
                }
                mark == TextEdits.QUOTE -> {
                    shown.setCharAt(at, '▎')
                    span(SpanStyle(color = accent, fontWeight = FontWeight.Bold), at, at + 1)
                    span(SpanStyle(color = muted, fontStyle = FontStyle.Italic), at + 2, lineEnd)
                }
                rest == TextEdits.DIVIDER -> { for (i in 0 until 3) shown.setCharAt(at + i, '—'); span(SpanStyle(color = muted), at, lineEnd) }
                rest.startsWith("|") -> {
                    span(SpanStyle(fontFamily = FontFamily.Monospace), at, lineEnd)
                    rest.forEachIndexed { i, c -> if (c == '|') span(faint, at + i, at + i + 1) }
                }
            }
            start = end + 1
        }
        for ((mark, style) in marks) {
            val pattern = if (mark == "*") "(?<!\\*)\\*(?=[^\\s*])(.+?)(?<=[^\\s*])\\*(?!\\*)"
            else Regex.escape(mark) + "(?=\\S)(.+?)(?<=\\S)" + Regex.escape(mark)
            Regex(pattern).findAll(raw).forEach { m ->
                span(faint, m.range.first, m.range.first + mark.length)
                span(faint, m.range.last + 1 - mark.length, m.range.last + 1)
                span(style, m.range.first + mark.length, m.range.last + 1 - mark.length)
            }
        }
        for ((regex, style) in tags) regex.findAll(raw).forEach { m ->
            val inner = m.groups[2]!!.range
            style(m.groupValues[1])?.let { span(it, inner.first, inner.last + 1) }
            span(hidden, m.range.first, inner.first); span(hidden, inner.last + 1, m.range.last + 1)
        }
        return buildAnnotatedString {
            append(shown.toString())
            styles.forEach { (s, from, to) ->
                when (s) {
                    is SpanStyle -> addStyle(s, from, to.coerceAtMost(length))
                    is ParagraphStyle -> addStyle(s, from, to.coerceAtMost(length))
                }
            }
        }
    }

    private val marks = listOf(
        "**" to SpanStyle(fontWeight = FontWeight.Bold),
        "~~" to SpanStyle(textDecoration = TextDecoration.LineThrough),
        "__" to SpanStyle(textDecoration = TextDecoration.Underline),
        "*" to SpanStyle(fontStyle = FontStyle.Italic),
    )

    private fun hex(v: String) = runCatching { Color(v.toColorInt()) }.getOrNull()

    private val tags: List<Pair<Regex, (String) -> SpanStyle?>> = listOf(
        Regex("\\[size=(\\d{1,2})\\]([^\\n]+?)\\[/size\\]") to { v -> v.toIntOrNull()?.takeIf { it in TextEdits.sizes }?.let { SpanStyle(fontSize = it.sp) } },
        Regex("\\[color=(#[0-9A-Fa-f]{6})\\]([^\\n]+?)\\[/color\\]") to { v -> hex(v)?.let { SpanStyle(color = it) } },
        Regex("\\[bg=(#[0-9A-Fa-f]{6})\\]([^\\n]+?)\\[/bg\\]") to { v -> hex(v)?.let { SpanStyle(background = it.copy(alpha = 0.55f)) } },
    )
}
