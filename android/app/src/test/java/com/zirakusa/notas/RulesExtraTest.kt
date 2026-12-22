package com.zirakusa.notas

import com.zirakusa.notas.data.Crop
import com.zirakusa.notas.data.Links
import com.zirakusa.notas.data.MindMap
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.NoteSort
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.Pages
import com.zirakusa.notas.data.Repeat
import com.zirakusa.notas.data.Repeats
import com.zirakusa.notas.data.SearchHistory
import com.zirakusa.notas.data.Section
import com.zirakusa.notas.data.Task
import com.zirakusa.notas.data.TaskSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Sorting, date groups, words, repeats, links, pages, mind map, crop and search history (all pure). */
class RulesExtraTest {
    private val utc = ZoneOffset.UTC
    private fun at(y: Int, m: Int, d: Int, h: Int = 9) = LocalDateTime.of(y, m, d, h, 0).toInstant(utc).toEpochMilli()

    @Test fun notesSortByEditCreationOrReminder() {
        val a = Note(1, "a", createdAt = 3, updatedAt = 10)
        val b = Note(2, "b", createdAt = 1, updatedAt = 30, remindAt = 500)
        val c = Note(3, "c", createdAt = 2, updatedAt = 20, remindAt = 100)
        val p = Note(4, "p", createdAt = 0, updatedAt = 0, pinned = true)
        val all = listOf(a, b, c, p)
        assertEquals(listOf(4L, 2, 3, 1), NotesRules.visible(all, Section.All).map { it.id })
        assertEquals(listOf(4L, 1, 3, 2), NotesRules.visible(all, Section.All, sort = NoteSort.CREATED).map { it.id })
        assertEquals(listOf(4L, 3, 2, 1), NotesRules.visible(all, Section.All, sort = NoteSort.REMINDER).map { it.id })
    }

    @Test fun tasksSortByReminder() {
        val t = listOf(Task(1, "a", createdAt = 5), Task(2, "b", createdAt = 1, remindAt = 50), Task(3, "c", createdAt = 2, remindAt = 20),
            Task(4, "d", done = true, createdAt = 9, remindAt = 1))
        assertEquals(listOf(1L, 3, 2, 4), NotesRules.visibleTasks(t).map { it.id })
        assertEquals(listOf(3L, 2, 1, 4), NotesRules.visibleTasks(t, sort = TaskSort.REMINDER).map { it.id })
    }

    @Test fun dateGroups() {
        val now = at(2026, 12, 22, 18)
        val notes = listOf(Note(1, pinned = true, updatedAt = 1), Note(2, updatedAt = at(2026, 12, 22)), Note(3, updatedAt = at(2026, 12, 19)),
            Note(4, updatedAt = at(2026, 12, 1)), Note(5, updatedAt = at(2026, 10, 3)), Note(6, updatedAt = at(2026, 10, 1)))
        val groups = NotesRules.grouped(notes, now, NoteSort.EDITED, utc)
        assertEquals(listOf(NotesRules.Group.Pinned, NotesRules.Group.Recent, NotesRules.Group.Week, NotesRules.Group.Month,
            NotesRules.Group.InMonth(2026, 10)), groups.map { it.first })
        assertEquals(2, groups.last().second.size)
        assertEquals(listOf(null), NotesRules.grouped(notes, now, NoteSort.REMINDER, utc).map { it.first })
    }

    @Test fun wordsAndProgress() {
        assertEquals(4, NotesRules.words("Lista", "## Compras\n☐ **pan** y\n[img:a.jpg]\n—"))
        assertEquals(0, NotesRules.words("", ""))
        assertEquals(1 to 3, NotesRules.progress("☐ a\n☑ b\n\t☐ c\nx"))
        assertNull(NotesRules.progress("sin casillas"))
    }

    @Test fun repeats() {
        val fri = at(2026, 12, 25)
        assertEquals(at(2026, 12, 28), Repeats.next(fri, Repeat.WEEKDAYS, utc))
        assertEquals(at(2026, 12, 26), Repeats.next(fri, Repeat.DAILY, utc))
        assertEquals(at(2027, 1, 8), Repeats.next(fri, Repeat.BIWEEKLY, utc))
        assertEquals(at(2027, 2, 28), Repeats.next(at(2027, 1, 31), Repeat.MONTHLY, utc))
        assertEquals(at(2027, 12, 25), Repeats.next(fri, Repeat.YEARLY, utc))
        assertNull(Repeats.next(fri, Repeat.ONCE, utc))
        assertEquals(at(2026, 12, 29), Repeats.upcoming(at(2026, 12, 1), Repeat.WEEKLY, at(2026, 12, 23), utc))
        assertNull(Repeats.upcoming(at(2026, 12, 1), Repeat.ONCE, at(2026, 12, 23), utc))
    }

    @Test fun linksAreFound() {
        val text = "Web www.ejemplo.ec, correo ana@correo.com y teléfono +593 99 123 4567. Año 2026."
        val links = Links.find(text)
        assertEquals(listOf(Links.Kind.URL, Links.Kind.EMAIL, Links.Kind.PHONE), links.map { it.kind })
        assertEquals("https://www.ejemplo.ec", links[0].value)
        assertEquals("+593991234567", links[2].value)
        assertEquals(Links.Kind.EMAIL, Links.at(text, text.indexOf("correo.com"))?.kind)
        assertNull(Links.at(text, text.indexOf("2026")))
    }

    @Test fun pages() {
        assertEquals(listOf(0..1, 2..2), Pages.split(listOf(40, 50, 30), 100))
        assertEquals(listOf(0..0, 1..1), Pages.split(listOf(300, 20), 100))             // a tall photo gets its own page
        assertNull(Pages.split(List(500) { 100 }, 100))
        assertTrue(Pages.imageFits(1000)); assertFalse(Pages.imageFits(40_000))
    }

    @Test fun mindMap() {
        val nodes = MindMap.layout("Viaje", "# Ropa\n• camisas\n\t• azul\n# Papeles\npasaporte")
        assertEquals(listOf("Viaje", "Ropa", "camisas", "azul", "Papeles", "pasaporte"), nodes.map { it.label })
        assertEquals(listOf(null, 0, 1, 2, 0, 4), nodes.map { it.parent })
        assertEquals(listOf(0, 1, 2, 3, 1, 2), nodes.map { it.level })
        assertEquals(nodes[3].y, nodes[1].y)                                           // a parent centred on its only child
    }

    @Test fun crop() {
        val r = Crop.Rect(10f, 10f, 60f, 60f)
        assertEquals(Crop.Rect(50f, 50f, 100f, 100f), Crop.drag(r, Crop.Handle.MOVE, 500f, 500f, 100f, 100f, 20f))
        assertEquals(Crop.Rect(10f, 10f, 30f, 30f), Crop.drag(r, Crop.Handle.BOTTOM_RIGHT, -90f, -90f, 100f, 100f, 20f))
        assertEquals(Crop.Handle.TOP_LEFT, Crop.handleAt(r, 12f, 8f, 6f))
        assertEquals(Crop.Handle.MOVE, Crop.handleAt(r, 30f, 30f, 6f))
        assertNull(Crop.handleAt(r, 90f, 90f, 6f))
        assertEquals(listOf(20, 20, 100, 100), Crop.toPixels(r, 2f, 200, 200).toList())
    }

    @Test fun searchHistory() {
        var h = SearchHistory.add(emptyList(), "  café ")
        h = SearchHistory.add(h, "pan"); h = SearchHistory.add(h, "CAFE")
        assertEquals(listOf("CAFE", "pan"), h)
        assertEquals(h, SearchHistory.decode(SearchHistory.encode(h)))
        assertEquals(10, (1..20).fold(emptyList<String>()) { acc, i -> SearchHistory.add(acc, "q$i") }.size)
        assertEquals(h, SearchHistory.add(h, "   "))
    }
}
