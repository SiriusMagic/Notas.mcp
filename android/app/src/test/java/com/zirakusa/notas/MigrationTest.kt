package com.zirakusa.notas

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.SqlNoteStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Notes written with Notas 0.1.0 (database version 1) stay after updating, and get the new columns. */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun version1KeepsNotesAndGainsAttachments() {
        val path = context.getDatabasePath("v1.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE folders (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
            db.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL, folder_id INTEGER, locked INTEGER NOT NULL DEFAULT 0, pinned INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, deleted_at INTEGER)")
            db.execSQL("CREATE TABLE tasks (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
            db.execSQL("INSERT INTO notes (title, body, created_at, updated_at) VALUES ('Hh', 'Cajetines', 1, 2)")
            db.execSQL("INSERT INTO tasks (text, created_at, updated_at) VALUES ('Cable 8', 1, 1)")
            db.version = 1
        }
        val store = SqlNoteStore(context, "v1.db")
        val note = store.notes().single()
        assertEquals("Cajetines", note.body); assertEquals(0, note.color); assertNull(note.remindAt)
        assertNull(store.tasks().single().remindAt)
        val file = File(store.attachmentDir, "a.jpg").apply { writeText("x") }
        store.addAttachment(Attachment(noteId = note.id, kind = Attachment.Kind.PHOTO, file = file.name))
        assertEquals(1, store.attachments(note.id).size)
        store.deleteForever(listOf(note.id))
        assertTrue(store.attachments(note.id).isEmpty())
        assertTrue(!file.exists())                                   // the photo goes with the note
        store.deleteAttachment(999)                                  // not found: nothing happens
    }

    /** Notes from 0.11.1 (database version 2) keep everything and get repeat, paper, covers and recording length. */
    @Test fun version2GainsTheNewColumns() {
        val path = context.getDatabasePath("v2.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE folders (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
            db.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL, folder_id INTEGER, locked INTEGER NOT NULL DEFAULT 0, pinned INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, deleted_at INTEGER, color INTEGER NOT NULL DEFAULT 0, remind_at INTEGER)")
            db.execSQL("CREATE TABLE tasks (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, remind_at INTEGER)")
            db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
            db.execSQL("CREATE TABLE attachments (id INTEGER PRIMARY KEY AUTOINCREMENT, note_id INTEGER NOT NULL, kind TEXT NOT NULL, file TEXT NOT NULL, created_at INTEGER NOT NULL)")
            db.execSQL("INSERT INTO folders (name) VALUES ('Obra')")
            db.execSQL("INSERT INTO notes (title, body, folder_id, color, remind_at, created_at, updated_at) VALUES ('Hh', 'Cajetines', 1, 5, 99, 1, 2)")
            db.execSQL("INSERT INTO tasks (text, created_at, updated_at) VALUES ('Cable 8', 1, 1)")
            db.execSQL("INSERT INTO attachments (note_id, kind, file, created_at) VALUES (1, 'PHOTO', 'a.jpg', 1)")
            db.version = 2
        }
        val store = SqlNoteStore(context, "v2.db")
        val note = store.notes().single()
        assertEquals(5, note.color); assertEquals(99L, note.remindAt)
        assertEquals(com.zirakusa.notas.data.Repeat.ONCE, note.repeat); assertEquals(com.zirakusa.notas.data.Paper.NONE, note.paper)
        assertEquals(0, store.folders().single().cover)
        assertEquals(0L, store.attachments(note.id).single().durationMs)
        assertEquals(com.zirakusa.notas.data.Repeat.ONCE, store.tasks().single().repeat)
        val second = store.addFolder("Casa")
        store.reorderFolders(listOf(second))
        assertEquals(listOf("Casa", "Obra"), store.folders().map { it.name })
        store.saveFolder(store.folders().first().copy(cover = 4))
        assertEquals(4, store.folders().first().cover)
        store.save(note.copy(repeat = com.zirakusa.notas.data.Repeat.MONTHLY, alarm = true, paper = com.zirakusa.notas.data.Paper.DOTS, backdrop = "b.jpg", backdropBlur = 30))
        val back = store.notes().single()
        assertEquals(com.zirakusa.notas.data.Repeat.MONTHLY, back.repeat); assertTrue(back.alarm); assertEquals(30, back.backdropBlur)
    }

    /** Notes from the first 1.0.0 build (database version 3) get the tasks' trash and the notes' previous version. */
    @Test fun version3GainsTaskTrashAndPreviousVersions() {
        val path = context.getDatabasePath("v3.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE tasks (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, remind_at INTEGER, repeat TEXT NOT NULL DEFAULT 'once')")
            db.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL, folder_id INTEGER, locked INTEGER NOT NULL DEFAULT 0, pinned INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, deleted_at INTEGER, color INTEGER NOT NULL DEFAULT 0, remind_at INTEGER, repeat TEXT NOT NULL DEFAULT 'once', alarm INTEGER NOT NULL DEFAULT 0, paper TEXT NOT NULL DEFAULT 'none', backdrop TEXT, backdrop_blur INTEGER NOT NULL DEFAULT 0, backdrop_fade INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE TABLE attachments (id INTEGER PRIMARY KEY AUTOINCREMENT, note_id INTEGER NOT NULL, kind TEXT NOT NULL, file TEXT NOT NULL, created_at INTEGER NOT NULL, duration_ms INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE TABLE folders (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, position INTEGER NOT NULL DEFAULT 0, cover INTEGER NOT NULL DEFAULT 0, cover_file TEXT)")
            db.execSQL("INSERT INTO folders (name) VALUES ('Obra')")
            db.execSQL("INSERT INTO tasks (text, created_at, updated_at) VALUES ('Cable 8', 1, 1)")
            db.execSQL("INSERT INTO notes (title, body, created_at, updated_at) VALUES ('Hh', 'Cajetines', 1, 2)")
            db.version = 3
        }
        val store = SqlNoteStore(context, "v3.db")
        val t = store.tasks().single()
        assertNull(t.deletedAt)
        // 1.0.1: nothing from before counts as made by Arka, and what it makes keeps the mark.
        assertTrue(!t.byArka && !store.notes().single().byArka && !store.folders().single().byArka)
        store.addFolder("Viaje", byArka = true); assertTrue(store.folders().last().byArka)
        store.saveTask(t.copy(deletedAt = 5))
        assertTrue(store.tasks().isEmpty()); assertEquals(5L, store.trashedTasks().single().deletedAt)
        val note = store.notes().single()
        assertNull(store.previousVersion(note.id))
        store.keepPrevious(com.zirakusa.notas.data.PreviousVersion(note.id, "Hh", "viejo", 9))
        store.keepPrevious(com.zirakusa.notas.data.PreviousVersion(note.id, "Hh", "otro", 10))     // only the last one is kept
        assertEquals("otro", store.previousVersion(note.id)!!.body)
        assertEquals(0L, store.previousVersion(note.id)!!.aiAt)
        store.keepPrevious(com.zirakusa.notas.data.PreviousVersion(note.id, "Hh", "otro", 10, aiAt = 77))
        assertEquals(77L, store.previousVersion(note.id)!!.aiAt)
        store.deleteForever(listOf(note.id))
        assertNull(store.previousVersion(note.id))                                                   // goes with the note
    }
}
