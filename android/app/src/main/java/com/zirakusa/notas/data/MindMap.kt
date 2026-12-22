package com.zirakusa.notas.data

/**
 * «Mapa mental»: the note's outline drawn as a map. Each non-empty line is a node; its level is the indent (tabs) or,
 * for headings, the heading level; the title is the root. Pure layout (tested in MindMapTest): x by level, y by the
 * order of the leaves, parents centred on their children. The map is only a view; the note is edited as text.
 */
object MindMap {
    data class Node(val label: String, val level: Int, val parent: Int?, val x: Int, val y: Float)

    fun layout(title: String, body: String): List<Node> {
        data class Raw(val label: String, val level: Int)
        val raws = mutableListOf(Raw(title.trim().ifEmpty { "•" }, 0))
        var under = 0   // level of the last heading: plain lines hang from it
        body.lines().filterNot { Blocks.isMark(it) || Tables.isRow(it) || it == TextEdits.DIVIDER }.forEach { line ->
            val text = TextEdits.plain(line).trim().removePrefix("○ ").removePrefix("✓ ").removePrefix("• ").removePrefix("> ")
            if (text.isEmpty()) return@forEach
            val heading = TextEdits.headings.indexOf(TextEdits.markOf(line))
            val level = if (heading >= 0) (heading + 1).also { under = it } else under + 1 + TextEdits.indentOf(line)
            raws.add(Raw(text.take(60), level.coerceAtMost(raws.last().level + 1)))
        }
        val parents = IntArray(raws.size) { -1 }
        for (i in 1 until raws.size) {
            var p = i - 1
            while (p > 0 && raws[p].level >= raws[i].level) p--
            parents[i] = p
        }
        val ys = FloatArray(raws.size)
        var leaf = 0f
        fun place(i: Int): Float {
            val kids = (i + 1 until raws.size).filter { parents[it] == i }
            ys[i] = if (kids.isEmpty()) leaf++ else kids.map { place(it) }.let { (it.first() + it.last()) / 2 }
            return ys[i]
        }
        place(0)
        return raws.mapIndexed { i, r -> Node(r.label, r.level, parents[i].takeIf { it >= 0 }, r.level, ys[i]) }
    }
}
