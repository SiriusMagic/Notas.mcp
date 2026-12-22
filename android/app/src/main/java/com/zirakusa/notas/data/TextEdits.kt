package com.zirakusa.notas.data

/**
 * The editor's text tools as pure functions over the text and its selection (no Android, tested in TextEditsTest).
 * Notes stay plain text with a few marks, so they can be searched, shared and read by an AI as they are:
 * `# `…`#### ` headings H1–H4, `**bold**`, `*italic*`, `__underline__`, `~~strike~~`, `• ` list, `1. ` numbered list,
 * `☐ ` / `☑ ` checklist, `> ` quote, `---` divider, `| a | b |` table rows, tabs at the start of a line for the indent,
 * `[size=20]…[/size]`, `[color=#E53935]…[/color]`, `[bg=#FFF176]…[/bg]` (highlight) and `[center]…[/center]` /
 * `[right]…[/right]` for a line's alignment.
 */
object TextEdits {
    data class Edit(val text: String, val start: Int, val end: Int = start)

    const val UNCHECKED = "☐ "
    const val CHECKED = "☑ "
    const val BULLET = "• "
    const val QUOTE = "> "
    const val DIVIDER = "---"
    const val TAB = '\t'
    /** «Tamaño»: the sizes offered in «Aa» (the body is 18). */
    val sizes = listOf(10, 12, 14, 16, 18, 20, 24, 28, 32, 36)
    private val numbered = Regex("^(\\d{1,4})\\. ")
    val headings = listOf("# ", "## ", "### ", "#### ")
    private val fixedPrefixes = headings + listOf(BULLET, UNCHECKED, CHECKED, QUOTE)
    private val colorValue = Regex("^#[0-9A-Fa-f]{6}$")

    enum class Align(val tag: String?) { LEFT(null), CENTER("center"), RIGHT("right") }

    /** Tabs at the start of [line] (its indent level). */
    fun indentOf(line: String) = line.takeWhile { it == TAB }.length

    /** The indent plus the list, quote or heading mark at the start of [line], or "". */
    fun prefixOf(line: String): String {
        val tabs = line.takeWhile { it == TAB }
        val rest = line.substring(tabs.length)
        val mark = numbered.find(rest)?.value ?: fixedPrefixes.sortedByDescending { it.length }.firstOrNull { rest.startsWith(it) }.orEmpty()
        return tabs + mark
    }

    /** The mark of [line] without its indent. */
    fun markOf(line: String) = prefixOf(line).trimStart(TAB)

    /** Puts [prefix] on the cursor's line, replacing any other mark (keeping the indent); the same mark again removes it. */
    fun togglePrefix(e: Edit, prefix: String): Edit = onLine(e) { line ->
        val whole = prefixOf(line)
        val tabs = whole.takeWhile { it == TAB }
        val old = whole.substring(tabs.length)
        val same = if (prefix == "1. ") old.firstOrNull()?.isDigit() == true else old == prefix
        when {
            same -> tabs to whole.length
            prefix == "1. " -> tabs + numberFor(e) to whole.length
            else -> tabs + prefix to whole.length
        }
    }

    /** Checklist button: no box → ☐ → ☑ → no box. */
    fun cycleCheck(e: Edit): Edit = onLine(e) { line ->
        val whole = prefixOf(line)
        val tabs = whole.takeWhile { it == TAB }
        when (whole.substring(tabs.length)) {
            UNCHECKED -> tabs + CHECKED to whole.length
            CHECKED -> tabs to whole.length
            else -> tabs + UNCHECKED to whole.length
        }
    }

    /** «Sangría» (+1) and «Quitar sangría» (−1) on every line of the selection; at most 6 levels. */
    fun indent(e: Edit, by: Int): Edit {
        val (s, t) = e.start.coerceAtMost(e.end) to e.end.coerceAtLeast(e.start)
        val first = lineStartOf(e.text, s)
        val lastEnd = e.text.indexOf('\n', t).let { if (it < 0) e.text.length else it }
        var start = e.start; var end = e.end
        var at = first
        val out = e.text.substring(first, lastEnd).split('\n').joinToString("\n") { line ->
            val level = indentOf(line)
            val shift = (level + by).coerceIn(0, 6) - level
            if (start >= at) start = maxOf(at, start + shift)
            if (end >= at) end = maxOf(at, end + shift)
            at += line.length + shift + 1
            TAB.toString().repeat(level + shift) + line.substring(level)
        }
        val text = e.text.substring(0, first) + out + e.text.substring(lastEnd)
        return Edit(text, start.coerceIn(0, text.length), end.coerceIn(0, text.length))
    }

    /** Bold / italic: wraps the selection (or unwraps it); with nothing selected leaves the cursor between the marks. */
    fun wrap(e: Edit, mark: String): Edit = wrap(e, mark, mark)

    /** Wraps the selection in [open] … [close], or takes them away when they are already around it. */
    fun wrap(e: Edit, open: String, close: String): Edit {
        val (s, t) = e.start.coerceAtMost(e.end) to e.end.coerceAtLeast(e.start)
        val text = e.text
        if (s >= open.length && t + close.length <= text.length &&
            text.substring(s - open.length, s) == open && text.substring(t, t + close.length) == close) {
            return Edit(text.removeRange(t, t + close.length).removeRange(s - open.length, s), s - open.length, t - open.length)
        }
        val out = text.substring(0, s) + open + text.substring(s, t) + close + text.substring(t)
        return Edit(out, s + open.length, t + open.length)
    }

    /**
     * «Tamaño», «Color de texto» and «Resaltar»: wraps the selection in `[size=N]`, `[color=#RRGGBB]` or `[bg=#RRGGBB]`.
     * When the selection already has that kind of mark right around it, the value is replaced (or the mark removed when
     * [value] is null). Bad values change nothing.
     */
    fun style(e: Edit, kind: String, value: String?): Edit {
        require(kind == "size" || kind == "color" || kind == "bg")
        if (value != null && !validStyle(kind, value)) return e
        val (s, t) = e.start.coerceAtMost(e.end) to e.end.coerceAtLeast(e.start)
        val close = "[/$kind]"
        val openAt = if (s > 0) e.text.lastIndexOf("[$kind=", s - 1).takeIf { it >= 0 } else null
        val openEnd = openAt?.let { e.text.indexOf(']', it) }
        if (openAt != null && openEnd != null && openEnd + 1 == s && e.text.startsWith(close, t)) {
            val inner = e.text.substring(s, t)
            val replaced = if (value == null) inner else "[$kind=$value]$inner$close"
            val text = e.text.substring(0, openAt) + replaced + e.text.substring(t + close.length)
            val begin = if (value == null) openAt else openAt + kind.length + value.length + 3
            return Edit(text, begin, begin + inner.length)
        }
        if (value == null) return e
        return wrap(e, "[$kind=$value]", close)
    }

    fun validStyle(kind: String, value: String) = when (kind) {
        "size" -> value.toIntOrNull() in sizes
        else -> colorValue.matches(value)
    }

    /** Alignment of the cursor's line: wraps it in `[center]…[/center]` or `[right]…[/right]`, or takes the wrap off. */
    fun align(e: Edit, to: Align): Edit {
        val lineStart = lineStartOf(e.text, e.start)
        val lineEnd = e.text.indexOf('\n', lineStart).let { if (it < 0) e.text.length else it }
        val (old, inner) = alignOf(e.text.substring(lineStart, lineEnd))
        val open = to.tag?.let { "[$it]" }.orEmpty()
        val close = to.tag?.let { "[/$it]" }.orEmpty()
        val oldOpen = old.tag?.let { it.length + 2 } ?: 0
        val text = e.text.substring(0, lineStart) + open + inner + close + e.text.substring(lineEnd)
        fun move(p: Int) = if (p < lineStart) p else if (p > lineEnd) p - (lineEnd - lineStart) + open.length + inner.length + close.length
            else lineStart + open.length + (p - lineStart - oldOpen).coerceIn(0, inner.length)
        return Edit(text, move(e.start), move(e.end))
    }

    /** The alignment of [line] and its text without the alignment marks. */
    fun alignOf(line: String): Pair<Align, String> {
        for (a in listOf(Align.CENTER, Align.RIGHT)) {
            val open = "[${a.tag}]"; val close = "[/${a.tag}]"
            if (line.startsWith(open) && line.endsWith(close) && line.length >= open.length + close.length)
                return a to line.substring(open.length, line.length - close.length)
        }
        return Align.LEFT to line
    }

    /** «Línea»: a divider on its own line at the cursor, the cursor on the line under it. */
    fun divider(e: Edit): Edit = insertLine(e, DIVIDER)

    /** Puts [line] (a divider or an attachment mark) on its own line at the cursor, and the cursor on the line under it. */
    fun insertLine(e: Edit, line: String): Edit {
        val s = e.start.coerceAtMost(e.end)
        val before = if (s > 0 && e.text[s - 1] != '\n') "\n" else ""
        return insert(e, "$before$line\n")
    }

    /** Replaces the selection with [insert] and leaves the cursor after it. */
    fun insert(e: Edit, insert: String): Edit {
        val (s, t) = e.start.coerceAtMost(e.end) to e.end.coerceAtLeast(e.start)
        return Edit(e.text.substring(0, s) + insert + e.text.substring(t), s + insert.length)
    }

    /** A table of [columns]×[rows] on its own lines, the cursor in the first cell. */
    fun table(e: Edit, columns: Int = 3, rows: Int = 3): Edit {
        val s = e.start.coerceAtMost(e.end)
        val before = if (s > 0 && e.text[s - 1] != '\n') "\n" else ""
        val row = "|" + "  |".repeat(columns)
        val block = before + List(rows) { row }.joinToString("\n") + "\n"
        val inserted = insert(e, block)
        return inserted.copy(start = s + before.length + 2, end = s + before.length + 2)
    }

    /**
     * Enter on a list or quote line continues it with the same indent (☑ continues as ☐, numbers go up); Enter on a
     * line that is only the mark ends the list. Returns [new] unchanged for any other change.
     */
    fun continueList(old: Edit, new: Edit): Edit {
        val at = new.start
        if (new.text.length != old.text.length + 1 || at == 0 || new.text[at - 1] != '\n' ||
            new.text.removeRange(at - 1, at) != old.text) return new
        val lineStart = new.text.lastIndexOf('\n', at - 2) + 1
        val line = new.text.substring(lineStart, at - 1)
        val prefix = prefixOf(line)
        val tabs = prefix.takeWhile { it == TAB }
        val mark = prefix.substring(tabs.length)
        if (prefix.isEmpty() || mark.startsWith("#")) return new
        if (line == prefix) return Edit(new.text.removeRange(lineStart, at), lineStart)       // empty item: list ends
        val next = tabs + when (mark) {
            "" -> ""
            CHECKED -> UNCHECKED
            BULLET, UNCHECKED, QUOTE -> mark
            else -> "${mark.dropLast(2).toInt() + 1}. "
        }
        return Edit(new.text.substring(0, at) + next + new.text.substring(at), at + next.length)
    }

    /**
     * A tap on a ☐/☑ box (the cursor jumps to just before or after the box, text unchanged) ticks it and leaves the
     * cursor at the end of that line. Null when [new] is not such a tap.
     */
    fun tapOnBox(old: Edit, new: Edit): Edit? {
        if (new.text != old.text || new.start != new.end || new.start == old.start) return null
        val lineStart = lineStartOf(new.text, new.start)
        val line = new.text.substring(lineStart).substringBefore('\n')
        val box = lineStart + indentOf(line)
        if (new.start < box || new.start - box > 1) return null
        val mark = markOf(line)
        if (mark != UNCHECKED && mark != CHECKED) return null
        val text = new.text.replaceRange(box, box + 2, if (mark == UNCHECKED) CHECKED else UNCHECKED)
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        return Edit(text, lineEnd)
    }

    /** «Cuerpo»: takes the heading mark off the cursor's line. */
    fun body(e: Edit): Edit = onLine(e) { line -> val old = prefixOf(line); (if (old in headings) "" else old) to old.length }

    /** Heading level (1–4) of the cursor's line, or 0 for body text. */
    fun headingAt(e: Edit): Int {
        val start = lineStartOf(e.text, e.start)
        return headings.indexOf(prefixOf(e.text.substring(start).substringBefore('\n'))).let { it + 1 }
    }

    /** Alignment of the cursor's line. */
    fun alignAt(e: Edit): Align {
        val start = lineStartOf(e.text, e.start)
        return alignOf(e.text.substring(start).substringBefore('\n')).first
    }

    private val styleTags = Regex("\\[(size|color|bg)=[^\\]\\n]{1,10}\\]|\\[/(size|color|bg)\\]|\\[/?(center|right)\\]")

    /** The text without size, colour, highlight and alignment marks (same lines). */
    fun stripStyles(text: String) = text.replace(styleTags, "")

    /**
     * Text for cards, sharing and AI: without heading, style, size, colour and alignment marks and without the marks of
     * photos, drawings and recordings; boxes as ○ / ✓, the indent as spaces and the divider as a line.
     */
    fun plain(text: String): String = text.lineSequence().filterNot { Blocks.isMark(it) }.joinToString("\n") { line ->
        val tabs = indentOf(line)
        val mark = markOf(line)
        val rest = line.substring(tabs).let { r -> if (mark in headings) r.removePrefix(mark) else r }
        val shown = if (rest == DIVIDER) "———" else rest
        "  ".repeat(tabs) + stripStyles(shown).replace("**", "").replace("~~", "").replace("__", "")
            .replace(UNCHECKED, "○ ").replace(CHECKED, "✓ ")
    }

    /** «1. », or one more than the number on the line above. */
    private fun numberFor(e: Edit): String {
        val lineStart = lineStartOf(e.text, e.start)
        if (lineStart == 0) return "1. "
        val prevStart = e.text.lastIndexOf('\n', lineStart - 2) + 1
        val prev = numbered.find(e.text.substring(prevStart, lineStart - 1).trimStart(TAB))?.groupValues?.get(1)?.toInt() ?: 0
        return "${prev + 1}. "
    }

    /** Changes the start of the cursor's line: [change] gets the line and returns (new mark, length of the old mark). */
    private fun onLine(e: Edit, change: (String) -> Pair<String, Int>): Edit {
        val lineStart = lineStartOf(e.text, e.start)
        val lineEnd = e.text.indexOf('\n', lineStart).let { if (it < 0) e.text.length else it }
        val (mark, oldLength) = change(e.text.substring(lineStart, lineEnd))
        val text = e.text.substring(0, lineStart) + mark + e.text.substring(lineStart + oldLength)
        val shift = mark.length - oldLength
        fun move(p: Int) = if (p < lineStart + oldLength) (lineStart + mark.length).coerceAtLeast(lineStart) else p + shift
        return Edit(text, move(e.start), move(e.end))
    }

    fun lineStartOf(text: String, cursor: Int): Int {
        val c = cursor.coerceIn(0, text.length)
        return if (c == 0) 0 else text.lastIndexOf('\n', c - 1) + 1
    }
}
