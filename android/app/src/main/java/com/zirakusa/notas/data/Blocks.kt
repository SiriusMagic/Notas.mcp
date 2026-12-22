package com.zirakusa.notas.data

/**
 * The note's text cut into what the editor shows: runs of text, and blocks that sit between them on their own lines —
 * a photo or drawing (`[img:file]`), a voice recording (`[audio:file]`), a table (lines that start with `|`) and a
 * divider (`---`). Pure; the editor turns each piece into a text box, a picture, a player, a grid or a line.
 * An attachment mark only counts as a block when the note really has that file ([files]); otherwise it is text.
 */
object Blocks {
    sealed interface Block {
        /** First line and the line after the last one, in the note's lines. */
        val from: Int
        val to: Int
    }
    /** Text lines [from]..[to]; [phantom] = an empty place between two blocks (or after the last) where one can write. */
    data class Text(override val from: Int, override val to: Int, val text: String, val phantom: Boolean = false) : Block
    data class Image(override val from: Int, val file: String) : Block { override val to get() = from + 1 }
    data class Audio(override val from: Int, val file: String) : Block { override val to get() = from + 1 }
    data class Divider(override val from: Int) : Block { override val to get() = from + 1 }
    data class Table(override val from: Int, override val to: Int, val cells: List<List<String>>) : Block

    private val image = Regex("^\\[img:([A-Za-z0-9._-]{1,80})\\]$")
    private val audio = Regex("^\\[audio:([A-Za-z0-9._-]{1,80})\\]$")

    fun imageMark(file: String) = "[img:$file]"
    fun audioMark(file: String) = "[audio:$file]"

    /** True when [line] looks like an attachment mark (for plain text and previews, whether or not the file exists). */
    fun isMark(line: String) = image.matches(line) || audio.matches(line)

    /** The files the text refers to, in order. */
    fun files(text: String): List<String> = text.lines().mapNotNull { image.find(it)?.groupValues?.get(1) ?: audio.find(it)?.groupValues?.get(1) }

    fun split(body: String, files: Set<String>): List<Block> {
        val lines = body.split('\n')
        val out = mutableListOf<Block>()
        var i = 0
        var textFrom = -1
        fun closeText(at: Int) {
            if (textFrom >= 0) out.add(Text(textFrom, at, lines.subList(textFrom, at).joinToString("\n")))
            else if (out.isNotEmpty() || at > 0) out.add(Text(at, at, "", phantom = true))
            textFrom = -1
        }
        while (i < lines.size) {
            val line = lines[i]
            val img = image.find(line)?.groupValues?.get(1)?.takeIf { it in files }
            val aud = audio.find(line)?.groupValues?.get(1)?.takeIf { it in files }
            val block: Block? = when {
                img != null -> Image(i, img)
                aud != null -> Audio(i, aud)
                line == TextEdits.DIVIDER -> Divider(i)
                Tables.isRow(line) -> {
                    var j = i
                    while (j < lines.size && Tables.isRow(lines[j])) j++
                    Table(i, j, Tables.parse(lines.subList(i, j)))
                }
                else -> null
            }
            if (block == null) {
                if (textFrom < 0) textFrom = i
                i++
            } else {
                if (textFrom >= 0 || out.lastOrNull() !is Text) closeText(i)
                out.add(block)
                i = block.to
            }
        }
        if (textFrom >= 0) closeText(lines.size)
        else if (out.lastOrNull() !is Text) out.add(Text(lines.size, lines.size, "", phantom = true))
        return out
    }

    /** Character offset where line [line] starts ([body]'s length for the line after the last). */
    fun offsetOf(body: String, line: Int): Int {
        if (line <= 0) return 0
        var at = 0
        repeat(line) { at = body.indexOf('\n', at).let { n -> if (n < 0) return body.length else n + 1 } }
        return at
    }

    /**
     * The body after the text piece [piece] became [text]. A phantom piece gets its own new line(s) where it stands.
     * Returns the new body and where the piece's text starts in it.
     */
    fun replace(body: String, piece: Text, text: String): Pair<String, Int> {
        val lines = body.split('\n')
        if (!piece.phantom) {
            val start = offsetOf(body, piece.from)
            val end = if (piece.to >= lines.size) body.length else offsetOf(body, piece.to) - 1
            return body.substring(0, start) + text + body.substring(end) to start
        }
        if (text.isEmpty()) return body to offsetOf(body, piece.from)
        return if (piece.from >= lines.size) {
            val sep = if (body.isEmpty()) "" else "\n"
            body + sep + text to body.length + sep.length
        } else {
            val at = offsetOf(body, piece.from)
            body.substring(0, at) + text + "\n" + body.substring(at) to at
        }
    }

    /** The body with lines [from]..[to] replaced by [lines] (none = removed). */
    fun replaceLines(body: String, from: Int, to: Int, lines: List<String>): String {
        val all = body.split('\n').toMutableList()
        val end = to.coerceAtMost(all.size)
        repeat(end - from) { all.removeAt(from) }
        all.addAll(from, lines)
        return all.joinToString("\n")
    }

    /** The body without the line that marks [file] (the attachment was deleted). */
    fun removeMark(body: String, file: String): String =
        body.split('\n').filterNot { it == imageMark(file) || it == audioMark(file) }.joinToString("\n")
}

/** Tables kept as `| a | b |` lines: read, write and add or remove rows and columns (all pure). */
object Tables {
    fun isRow(line: String) = line.length >= 2 && line.startsWith("|") && line.endsWith("|")

    fun parse(lines: List<String>): List<List<String>> {
        val rows = lines.map { it.removePrefix("|").removeSuffix("|").split('|').map(String::trim) }
        val width = rows.maxOfOrNull { it.size } ?: 1
        return rows.map { r -> r + List(width - r.size) { "" } }
    }

    /** One `| … |` line per row; a cell cannot hold «|» or a new line. */
    fun render(cells: List<List<String>>): List<String> = cells.map { row ->
        "|" + row.joinToString("|") { " " + clean(it) + " " } + "|"
    }

    fun clean(cell: String) = cell.replace('|', '/').replace('\n', ' ').trim()

    /** Typing in a cell: «|» and new lines become «/» and a space (spaces stay while typing; [render] trims). */
    fun set(cells: List<List<String>>, row: Int, column: Int, value: String) =
        cells.mapIndexed { r, line -> if (r != row) line else line.mapIndexed { c, v -> if (c == column) value.replace('|', '/').replace('\n', ' ') else v } }

    fun addRow(cells: List<List<String>>, after: Int) =
        cells.toMutableList().apply { add((after + 1).coerceIn(0, size), List(cells.firstOrNull()?.size ?: 1) { "" }) }

    /** Removes a row; the last row is never removed (remove the table instead). */
    fun removeRow(cells: List<List<String>>, row: Int) = if (cells.size <= 1) cells else cells.filterIndexed { r, _ -> r != row }

    fun addColumn(cells: List<List<String>>, after: Int) =
        cells.map { it.toMutableList().apply { add((after + 1).coerceIn(0, size), "") } }

    fun removeColumn(cells: List<List<String>>, column: Int) =
        if ((cells.firstOrNull()?.size ?: 0) <= 1) cells else cells.map { r -> r.filterIndexed { c, _ -> c != column } }
}
