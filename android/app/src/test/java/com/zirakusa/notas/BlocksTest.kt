package com.zirakusa.notas

import com.zirakusa.notas.data.Blocks
import com.zirakusa.notas.data.Tables
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The note cut into text, photos, recordings, tables and dividers, and put back together. */
class BlocksTest {
    private val files = setOf("a.jpg", "b.m4a")

    @Test fun plainTextIsOnePiece() {
        assertEquals(listOf(Blocks.Text(0, 2, "hola\nmundo")), Blocks.split("hola\nmundo", files))
        assertEquals(listOf(Blocks.Text(0, 1, "")), Blocks.split("", files))
    }

    @Test fun blocksSitBetweenTexts() {
        val body = "uno\n[img:a.jpg]\n[audio:b.m4a]\n---\n| x | y |\n| 1 | 2 |\ndos"
        val pieces = Blocks.split(body, files)
        assertEquals(Blocks.Text(0, 1, "uno"), pieces[0])
        assertEquals(Blocks.Image(1, "a.jpg"), pieces[1])
        assertTrue((pieces[2] as Blocks.Text).phantom)                          // a place to write between two blocks
        assertEquals(Blocks.Audio(2, "b.m4a"), pieces[3])
        assertEquals(Blocks.Divider(4 - 1), pieces[5])
        val table = pieces[7] as Blocks.Table
        assertEquals(listOf(listOf("x", "y"), listOf("1", "2")), table.cells)
        assertEquals(Blocks.Text(6, 7, "dos"), pieces.last())
    }

    @Test fun unknownFilesStayText() {
        assertEquals(listOf(Blocks.Text(0, 1, "[img:otro.jpg]")), Blocks.split("[img:otro.jpg]", files))
        assertEquals(listOf(Blocks.Text(0, 1, "[img:../x]")), Blocks.split("[img:../x]", setOf("../x")))
    }

    @Test fun writingInAPieceChangesOnlyIt() {
        val body = "uno\n[img:a.jpg]\ndos"
        val pieces = Blocks.split(body, files)
        assertEquals("uno y más\n[img:a.jpg]\ndos" to 0, Blocks.replace(body, pieces[0] as Blocks.Text, "uno y más"))
        assertEquals("uno\n[img:a.jpg]\nDOS" to 16, Blocks.replace(body, pieces[2] as Blocks.Text, "DOS"))
        val end = Blocks.split("uno\n[img:a.jpg]", files).last() as Blocks.Text
        assertEquals("uno\n[img:a.jpg]\nfin" to 16, Blocks.replace("uno\n[img:a.jpg]", end, "fin"))
        val between = Blocks.split("[img:a.jpg]\n[audio:b.m4a]", files)[1] as Blocks.Text
        assertEquals("[img:a.jpg]\nmedio\n[audio:b.m4a]" to 12, Blocks.replace("[img:a.jpg]\n[audio:b.m4a]", between, "medio"))
    }

    @Test fun linesAndMarks() {
        assertEquals("a\n| 1 |\nb", Blocks.replaceLines("a\n|x|\n|y|\nb", 1, 3, listOf("| 1 |")))
        assertEquals("a\nb", Blocks.removeMark("a\n[img:a.jpg]\nb", "a.jpg"))
        assertEquals(listOf("a.jpg", "b.m4a"), Blocks.files("[img:a.jpg]\nx\n[audio:b.m4a]"))
    }

    @Test fun tablesGrowAndShrink() {
        var t = Tables.parse(listOf("|  |  |"))
        t = Tables.set(t, 0, 1, "a|b\nc")
        assertEquals(listOf("|  | a/b c |"), Tables.render(t))
        t = Tables.addRow(t, 0); t = Tables.addColumn(t, 1)
        assertEquals(2, t.size); assertEquals(3, t[0].size)
        t = Tables.removeColumn(Tables.removeRow(t, 1), 0)
        assertEquals(listOf(listOf("a/b c", "")), t)
        assertEquals(t, Tables.removeRow(t, 0))                                 // the last row stays
    }
}
