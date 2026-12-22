package com.zirakusa.notas

import androidx.test.core.app.ApplicationProvider
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.NotesRules.TaskSection
import com.zirakusa.notas.data.PreviousVersion
import com.zirakusa.notas.data.SqlNoteStore
import com.zirakusa.notas.data.Strokes
import com.zirakusa.notas.data.Task
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.ReminderScheduler
import com.zirakusa.notas.ui.TasksState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Task sections, trash, multi-select and search; the pens and the stroke eraser; a note's previous version. */
@RunWith(RobolectricTestRunner::class)
class TasksAndDrawingTest {
    private val zone = ZoneOffset.UTC
    private val now = LocalDateTime.of(2026, 12, 22, 10, 0).toInstant(zone).toEpochMilli()
    private val hour = 3_600_000L
    private val store = SqlNoteStore(ApplicationProvider.getApplicationContext(), null)

    @Test fun sectionsFollowTheReminder() {
        fun t(remind: Long?, done: Boolean = false) = Task(text = "x", remindAt = remind, done = done)
        assertEquals(TaskSection.OVERDUE, NotesRules.taskSection(t(now - hour), now, zone))
        assertEquals(TaskSection.TODAY, NotesRules.taskSection(t(now + hour), now, zone))
        assertEquals(TaskSection.LATER, NotesRules.taskSection(t(now + 20 * hour), now, zone))      // tomorrow
        assertEquals(TaskSection.NO_DATE, NotesRules.taskSection(t(null), now, zone))
        assertEquals(TaskSection.DONE, NotesRules.taskSection(t(now - hour, done = true), now, zone))
        val split = NotesRules.taskSections(listOf(t(null), t(now + 20 * hour), t(now - hour, true), t(now - hour)), now, zone)
        assertEquals(listOf(TaskSection.OVERDUE, TaskSection.LATER, TaskSection.NO_DATE, TaskSection.DONE), split.map { it.first })
        assertTrue(NotesRules.taskExpired(Task(text = "x", deletedAt = 0), 30 * 24 * hour))
        assertFalse(NotesRules.taskExpired(Task(text = "x", deletedAt = 0), 29 * 24 * hour))
        assertFalse(NotesRules.taskExpired(Task(text = "x"), now))
    }

    @Test fun deleteGoesToTrashThenRestoreOrDeleteForever() {
        var clock = now
        val cancelled = mutableListOf<Long>()
        val tasks = TasksState(store, { clock }, object : ReminderScheduler { override fun cancel(kind: String, id: Long) { cancelled += id } })
        val a = store.saveTask(Task(text = "Cable", createdAt = 1, updatedAt = 1, remindAt = now + hour))
        val b = store.saveTask(Task(text = "Spray", createdAt = 2, updatedAt = 2))
        tasks.refresh()
        tasks.delete(tasks.tasks.first { it.id == a })
        assertEquals(listOf("Spray"), tasks.tasks.map { it.text }); assertEquals(listOf(a), cancelled)
        tasks.openTrash()
        assertEquals(listOf("Cable"), tasks.trash.map { it.text }); assertNull(tasks.trash.single().remindAt)
        tasks.restore(tasks.trash.single())
        assertEquals(setOf("Cable", "Spray"), tasks.tasks.map { it.text }.toSet()); assertTrue(tasks.trash.isEmpty())
        tasks.delete(tasks.tasks.first { it.id == b })
        tasks.openTrash(); tasks.deleteForever(tasks.trash.single())                 // the dialog said yes
        assertTrue(store.trashedTasks().isEmpty())
        tasks.delete(tasks.tasks.single())
        clock += 31 * 24 * hour
        tasks.openTrash()
        assertTrue(tasks.trash.isEmpty()); assertTrue(store.trashedTasks().isEmpty()) // past 30 days: removed
    }

    @Test fun multiSelectAndOwnSearch() {
        val tasks = TasksState(store, { now })
        listOf("Cable 8", "Cable 12", "Spray").forEach { store.saveTask(Task(text = it, createdAt = 1, updatedAt = 1)) }
        tasks.refresh()
        tasks.search("cable")
        assertEquals(2, tasks.visible(tasks.query).size)
        tasks.selectAll(tasks.visible(tasks.query)); assertTrue(tasks.selecting)
        tasks.completeSelected()
        assertEquals(2, store.tasks().count { it.done }); assertFalse(tasks.selecting)
        tasks.select(tasks.tasks.first { it.text == "Spray" }); tasks.select(tasks.tasks.first { it.text == "Cable 8" })
        tasks.select(tasks.tasks.first { it.text == "Cable 8" })                       // a second tap takes it out
        tasks.deleteSelected()
        assertEquals(setOf("Cable 8", "Cable 12"), store.tasks().map { it.text }.toSet())
        assertEquals(listOf("Spray"), store.trashedTasks().map { it.text })
        tasks.search("x".repeat(300)); assertEquals(200, tasks.query.length)
    }

    @Test fun pensWidthsAndStrokeEraser() {
        assertEquals(2f, Strokes.width(Strokes.Pen.STEEL, 1)); assertEquals(6f, Strokes.width(Strokes.Pen.STEEL, 5))
        assertEquals(25f, Strokes.width(Strokes.Pen.WATERCOLOR, 3)); assertEquals(48f, Strokes.width(Strokes.Pen.MARKER, 99))
        assertTrue(Strokes.Pen.WATERCOLOR.alpha < Strokes.Pen.MARKER.alpha)
        assertTrue(Strokes.Pen.STROKE_ERASER.wholeStrokes && Strokes.Pen.ERASER.erases && !Strokes.Pen.ERASER.wholeStrokes)
        val line = floatArrayOf(0f, 0f, 100f, 0f)
        assertTrue(Strokes.touches(line, 50f, 5f, 6f)); assertFalse(Strokes.touches(line, 50f, 20f, 6f))
        assertFalse(Strokes.touches(line, 120f, 0f, 6f)); assertTrue(Strokes.touches(floatArrayOf(10f, 10f), 12f, 10f, 3f))
        val strokes = listOf(line, floatArrayOf(0f, 50f, 100f, 50f), floatArrayOf(0f, 100f, 100f, 100f))
        assertEquals(setOf(0, 2), Strokes.erased(strokes, floatArrayOf(10f, 2f, 10f, 98f), 4f))
        assertEquals(setOf(0, 1, 2), Strokes.erased(strokes, floatArrayOf(10f, 0f, 10f, 50f, 10f, 100f), 4f))
        assertTrue(Strokes.erased(strokes, floatArrayOf(10f, 25f), 4f).isEmpty())
    }

    /** «Guardar como nota», the voice widget or a link arrive while a note is open and emptied: it is kept, never deleted. */
    @Test fun externalIntentNeverDeletesAnEmptiedNote() {
        val id = store.save(Note(title = "Hh", body = "Cajetines", createdAt = 1, updatedAt = 1))
        val state = NotesState(store, { now })
        state.open(state.notes.single())
        state.editing!!.change(com.zirakusa.notas.ui.Draft("", ""))
        state.closeForIntent()
        assertNull(state.editing)
        assertEquals("Hh" to "Cajetines", store.notes().single { it.id == id }.let { it.title to it.body })
        state.open(state.notes.single()); state.editing!!.change(com.zirakusa.notas.ui.Draft("Hh", "Cajetines y spray"))
        state.closeForIntent()
        assertEquals("Cajetines y spray", store.notes().single().body)                  // what is written is kept
        state.newNote(); state.closeForIntent()
        assertEquals(1, store.notes().size)                                              // a new empty one is just dropped
    }

    @Test fun previousVersionComesBackAndNothingIsLost() {
        val id = store.save(Note(title = "Obra", body = "Nuevo", createdAt = 1, updatedAt = 1))
        store.keepPrevious(PreviousVersion(id, "Hh", "Cajetines", 5))
        val state = NotesState(store, { now })
        state.open(state.notes.single())
        assertEquals("Cajetines", state.previous!!.body)
        state.restorePrevious()
        assertEquals("Hh" to "Cajetines", store.notes().single().let { it.title to it.body })
        assertEquals("Nuevo", store.previousVersion(id)!!.body)                      // what was there is now the previous one
        state.editing!!.history.let { assertTrue(it.canUndo) }
    }
}
