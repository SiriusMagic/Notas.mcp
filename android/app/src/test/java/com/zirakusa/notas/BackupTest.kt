package com.zirakusa.notas

import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.Backup
import com.zirakusa.notas.data.Folder
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.Paper
import com.zirakusa.notas.data.Repeat
import com.zirakusa.notas.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** «Copias locales»: what goes in, what comes back, and that nothing outside the app can be written. */
@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val folders = listOf(Folder(7, "Obra", 0, 3))
    private val notes = listOf(
        Note(1, "Hh", "Cajetines\n[img:a.jpg]", folderId = 7, createdAt = 1, updatedAt = 2, repeat = Repeat.WEEKLY, remindAt = 9_000, paper = Paper.GRID),
        Note(2, "Clave", "1234", locked = true, createdAt = 3, updatedAt = 4),
        Note(3, "Vieja", "x", createdAt = 5, updatedAt = 6, deletedAt = 7),
        Note(4, "Suelta", "y", createdAt = 8, updatedAt = 9),
    )
    private val files = listOf(Attachment(1, 1, Attachment.Kind.PHOTO, "a.jpg", 1), Attachment(2, 3, Attachment.Kind.AUDIO, "b.m4a", 1, 4000))
    private val tasks = listOf(Task(1, "Cable", createdAt = 1, remindAt = 100))

    @Test fun collectLeavesOutTrashAndLocked() {
        val c = Backup.collect(notes, folders, tasks, files, withLocked = false, now = 10, version = "1.0.0")
        assertEquals(listOf(1L, 4), c.notes.map { it.id })
        assertEquals(listOf("a.jpg"), c.files)
        assertEquals(listOf(1L, 2, 4), Backup.collect(notes, folders, tasks, files, true, 10, "1.0.0").notes.map { it.id })
    }

    @Test fun encodeAndDecodeKeepEverything() {
        val c = Backup.collect(notes, folders, tasks, files, true, 10, "1.0.0")
        val back = Backup.decode(Backup.encode(c))
        assertEquals(c.notes.map { it.copy() }, back.notes)
        assertEquals(c.folders, back.folders)
        assertEquals(4000L, Backup.decode(Backup.encode(c.copy(attachments = files))).attachments[1].durationMs)
        assertEquals("Cable", back.tasks.single().text)
    }

    @Test fun badFilesAreRefused() {
        listOf("{}", "no", """{"format":"notas-backup","version":99}""").forEach { bad ->
            assertTrue(runCatching { Backup.decode(bad) }.exceptionOrNull() is Backup.Invalid)
        }
        val evil = """{"format":"notas-backup","version":1,"notes":[{"id":1,"title":"x","body":"y","backdrop":"../../databases/notas.db"}],
            "attachments":[{"note_id":1,"kind":"PHOTO","file":"../evil.jpg"}]}"""
        val c = Backup.decode(evil)
        assertEquals(null, c.notes.single().backdrop)
        assertTrue(c.attachments.isEmpty())
        assertFalse(Backup.safeName("..")); assertFalse(Backup.safeName("a/b")); assertTrue(Backup.safeName("a-1.jpg"))
    }

    @Test fun restoreAllFolderOrNotes() {
        val c = Backup.collect(notes, folders, tasks, files, true, 10, "1.0.0")
        val all = Backup.plan(c, Backup.Selection.All, existing = emptyList(), folders = emptyList(), now = 500)
        assertEquals(3, all.notes.size); assertEquals(1, all.locked)
        assertEquals(listOf("Obra"), all.newFolders.map { it.name })
        assertEquals(9_000L, all.notes.first().note.remindAt)
        assertEquals(1, all.notes.first().attachments.size)
        assertEquals(listOf("Cable"), all.tasks.map { it.text }); assertEquals(null, all.tasks.single().remindAt)  // past reminder dropped
        val folder = Backup.plan(c, Backup.Selection.InFolder(7), emptyList(), listOf(Folder(1, "obra")), 500)
        assertEquals(listOf("Hh"), folder.notes.map { it.note.title }); assertTrue(folder.newFolders.isEmpty()); assertTrue(folder.tasks.isEmpty())
        val loose = Backup.plan(c, Backup.Selection.InFolder(null), emptyList(), emptyList(), 500)
        assertEquals(listOf("Clave", "Suelta"), loose.notes.map { it.note.title })
        val again = Backup.plan(c, Backup.Selection.Notes(setOf(1, 4)), existing = listOf(notes[0]), folders = folders, now = 500,
            existingTasks = tasks)
        assertEquals(listOf("Suelta"), again.notes.map { it.note.title }); assertEquals(1, again.skipped)
    }

    @Test fun marksFollowRenamedFiles() {
        assertEquals("x\n[img:new.jpg]\n[audio:n.m4a]", Backup.renameMarks("x\n[img:a.jpg]\n[audio:b.m4a]", mapOf("a.jpg" to "new.jpg", "b.m4a" to "n.m4a")))
    }
}
