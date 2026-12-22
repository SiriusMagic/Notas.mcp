package com.zirakusa.notas

import com.zirakusa.notas.data.TextEdits
import com.zirakusa.notas.data.TextEdits.Edit
import org.junit.Assert.assertEquals
import org.junit.Test

/** «Aa» 1.0.0: size, colour, highlight, alignment, indent, quote and divider as plain-text marks. */
class FormatEditsTest {
    @Test fun sizeColourAndHighlightWrapAndChange() {
        val sized = TextEdits.style(Edit("Hola mundo", 5, 10), "size", "24")
        assertEquals("Hola [size=24]mundo[/size]", sized.text)
        assertEquals("mundo", sized.text.substring(sized.start, sized.end))
        val bigger = TextEdits.style(sized, "size", "36")
        assertEquals("Hola [size=36]mundo[/size]", bigger.text)
        assertEquals("Hola mundo", TextEdits.style(bigger, "size", null).text)
        assertEquals("[color=#E53935]a[/color]", TextEdits.style(Edit("a", 0, 1), "color", "#E53935").text)
        assertEquals("[bg=#FFF176]a[/bg]", TextEdits.style(Edit("a", 0, 1), "bg", "#FFF176").text)
        assertEquals("a", TextEdits.style(Edit("a", 0, 1), "size", "999").text)          // not offered: nothing changes
        assertEquals("a", TextEdits.style(Edit("a", 0, 1), "color", "red;drop").text)
    }

    @Test fun alignmentWrapsTheLine() {
        val c = TextEdits.align(Edit("uno\ndos\ntres", 5), TextEdits.Align.CENTER)
        assertEquals("uno\n[center]dos[/center]\ntres", c.text)
        assertEquals(TextEdits.Align.CENTER, TextEdits.alignAt(c))
        val r = TextEdits.align(c, TextEdits.Align.RIGHT)
        assertEquals("uno\n[right]dos[/right]\ntres", r.text)
        assertEquals("uno\ndos\ntres", TextEdits.align(r, TextEdits.Align.LEFT).text)
    }

    @Test fun indentKeepsListsAndContinues() {
        val e = TextEdits.indent(Edit("☐ uno\n☐ dos", 8), 1)
        assertEquals("☐ uno\n\t☐ dos", e.text)
        assertEquals(9, e.start)
        assertEquals("☐ uno\n☐ dos", TextEdits.indent(e, -1).text)
        assertEquals("\t☐ ", TextEdits.prefixOf("\t☐ dos"))
        val next = TextEdits.continueList(Edit("\t☐ dos", 6), Edit("\t☐ dos\n", 7))
        assertEquals("\t☐ dos\n\t☐ ", next.text)
        val ticked = TextEdits.tapOnBox(Edit("\t☐ dos", 6), Edit("\t☐ dos", 1))!!
        assertEquals("\t☑ dos", ticked.text)
        assertEquals("\t☑ dos", TextEdits.cycleCheck(Edit("\t☐ dos", 3)).text)
        assertEquals("\t• x", TextEdits.togglePrefix(Edit("\tx", 1), TextEdits.BULLET).text)
        val all = TextEdits.indent(Edit("a\nb\nc", 0, 5), 1)
        assertEquals("\ta\n\tb\n\tc", all.text)
    }

    @Test fun quoteAndDivider() {
        assertEquals("> cita", TextEdits.togglePrefix(Edit("cita", 0), TextEdits.QUOTE).text)
        assertEquals("> a\n> ", TextEdits.continueList(Edit("> a", 3), Edit("> a\n", 4)).text)
        val d = TextEdits.divider(Edit("uno", 3))
        assertEquals("uno\n---\n", d.text)
        assertEquals(d.text.length, d.start)
    }

    @Test fun plainDropsTheNewMarks() {
        val text = "[center]**Hola**[/center]\n[size=20]grande[/size] y [color=#112233]azul[/color]\n\t• sub\n---\n[img:a.jpg]\n> cita"
        assertEquals("Hola\ngrande y azul\n  • sub\n———\n> cita", TextEdits.plain(text))
    }
}
