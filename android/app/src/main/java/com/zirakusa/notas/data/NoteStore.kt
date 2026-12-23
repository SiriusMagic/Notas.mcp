package com.zirakusa.notas.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

/** Where notes, folders, tasks, attachments and small settings live. The app uses [SqlNoteStore]. */
interface NoteStore {
    /** Private folder of the photos and drawings ([Attachment.file] is a name inside it). */
    val attachmentDir: File
    fun notes(): List<Note>
    fun folders(): List<Folder>
    /** Inserts when [Note.id] is 0, else updates. Returns the id. */
    fun save(note: Note): Long
    /** Removes the notes, their attachments and the attachment files. */
    fun deleteForever(ids: Collection<Long>)
    fun addFolder(name: String, byArka: Boolean = false): Long
    fun renameFolder(id: Long, name: String)
    /** Keeps name, cover and position of an existing folder. */
    fun saveFolder(folder: Folder)
    /** «Administrar › Ordenar»: the folders in this order (ids not listed keep their place after them). */
    fun reorderFolders(ids: List<Long>)
    /** Removes the folder; its notes go back to «Sin categoría». */
    fun deleteFolder(id: Long)
    /** The tasks that are not in the trash. */
    fun tasks(): List<Task>
    /** The tasks' «Eliminadas recientemente». */
    fun trashedTasks(): List<Task>
    /** Inserts when [Task.id] is 0, else updates. Returns the id. */
    fun saveTask(task: Task): Long
    /** Removes a task for good (only from the phone, after the person confirmed). */
    fun deleteTask(id: Long)
    /** The note's «Versión anterior» (before an AI replaced its text), or null. */
    fun previousVersion(noteId: Long): PreviousVersion?
    /** Keeps [version] as the note's only previous version. */
    fun keepPrevious(version: PreviousVersion)
    fun clearPrevious(noteId: Long)
    fun attachments(noteId: Long): List<Attachment>
    /** Every attachment of every note (for the local backup). */
    fun allAttachments(): List<Attachment>
    fun addAttachment(attachment: Attachment): Long
    /** Removes one attachment and its file. */
    fun deleteAttachment(id: Long)
    fun setting(key: String): String?
    fun putSetting(key: String, value: String)
}

/** Local SQLite file (`notas.db`), always with parameters (never SQL built from text). */
class SqlNoteStore(context: Context, name: String? = "notas.db") : SQLiteOpenHelper(context, name, null, VERSION), NoteStore {
    override val attachmentDir = File(context.filesDir, "attachments").apply { mkdirs() }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE folders (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        db.execSQL(
            "CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL, " +
                "folder_id INTEGER, locked INTEGER NOT NULL DEFAULT 0, pinned INTEGER NOT NULL DEFAULT 0, created_at " +
                "INTEGER NOT NULL, updated_at INTEGER NOT NULL, deleted_at INTEGER)"
        )
        db.execSQL(
            "CREATE TABLE tasks (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, " +
                "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        onUpgrade(db, 1, VERSION)
    }

    /**
     * 1 → 2 (Notas 0.2.0): note colour and reminders, task reminders and the attachments table.
     * 2 → 3 (Notas 1.0.0): reminder repeat and style, paper and own background of notes; folder order and cover; task
     * repeat; length of voice recordings.
     * 3 → 4 (Notas 1.0.0, fix): tasks' trash and the notes' «Versión anterior» (kept when an AI replaces a text).
     * 4 → 5 (Notas 1.0.0, fix): when the AI last changed the note, so consecutive AI replaces keep the person's text.
     * 5 → 6 (Notas 1.0.1): which notes, folders and tasks Arka created.
     */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE notes ADD COLUMN color INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE notes ADD COLUMN remind_at INTEGER")
            db.execSQL("ALTER TABLE tasks ADD COLUMN remind_at INTEGER")
            db.execSQL(
                "CREATE TABLE attachments (id INTEGER PRIMARY KEY AUTOINCREMENT, note_id INTEGER NOT NULL, kind TEXT NOT NULL, " +
                    "file TEXT NOT NULL, created_at INTEGER NOT NULL)"
            )
        }
        if (oldVersion < 3) {
            listOf(
                "ALTER TABLE notes ADD COLUMN repeat TEXT NOT NULL DEFAULT 'once'",
                "ALTER TABLE notes ADD COLUMN alarm INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE notes ADD COLUMN paper TEXT NOT NULL DEFAULT 'none'",
                "ALTER TABLE notes ADD COLUMN backdrop TEXT",
                "ALTER TABLE notes ADD COLUMN backdrop_blur INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE notes ADD COLUMN backdrop_fade INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE folders ADD COLUMN position INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE folders ADD COLUMN cover INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE folders ADD COLUMN cover_file TEXT",
                "ALTER TABLE tasks ADD COLUMN repeat TEXT NOT NULL DEFAULT 'once'",
                "ALTER TABLE attachments ADD COLUMN duration_ms INTEGER NOT NULL DEFAULT 0",
            ).forEach(db::execSQL)
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN deleted_at INTEGER")
            db.execSQL("CREATE TABLE note_versions (note_id INTEGER PRIMARY KEY, title TEXT NOT NULL, body TEXT NOT NULL, saved_at INTEGER NOT NULL)")
        }
        if (oldVersion < 5) db.execSQL("ALTER TABLE note_versions ADD COLUMN ai_at INTEGER NOT NULL DEFAULT 0")
        if (oldVersion < 6) listOf("notes", "folders", "tasks").forEach { db.execSQL("ALTER TABLE $it ADD COLUMN by_arka INTEGER NOT NULL DEFAULT 0") }
    }

    override fun notes(): List<Note> = readableDatabase.query("notes", null, null, null, null, null, "updated_at DESC").use { c ->
        buildList { while (c.moveToNext()) add(c.toNote()) }
    }

    override fun folders(): List<Folder> = readableDatabase.query("folders", null, null, null, null, null, "position, name COLLATE NOCASE").use { c ->
        buildList {
            while (c.moveToNext()) add(Folder(c.long("id"), c.getString(c.getColumnIndexOrThrow("name")), c.long("position").toInt(),
                c.long("cover").toInt(), c.stringOrNull("cover_file"), c.long("by_arka") == 1L))
        }
    }

    override fun save(note: Note): Long {
        val values = ContentValues().apply {
            put("title", note.title); put("body", note.body); put("folder_id", note.folderId)
            put("locked", if (note.locked) 1 else 0); put("pinned", if (note.pinned) 1 else 0); put("color", note.color)
            put("remind_at", note.remindAt); put("created_at", note.createdAt); put("updated_at", note.updatedAt)
            put("deleted_at", note.deletedAt); put("repeat", note.repeat.key); put("alarm", if (note.alarm) 1 else 0)
            put("paper", note.paper.key); put("backdrop", note.backdrop); put("backdrop_blur", note.backdropBlur)
            put("backdrop_fade", note.backdropFade); put("by_arka", if (note.byArka) 1 else 0)
        }
        if (note.id == 0L) return writableDatabase.insertOrThrow("notes", null, values)
        writableDatabase.update("notes", values, "id = ?", arrayOf(note.id.toString()))
        return note.id
    }

    override fun deleteForever(ids: Collection<Long>) {
        val backdrops = notes().filter { it.id in ids }.mapNotNull { it.backdrop }
        val files = ids.flatMap { attachments(it) }.map { it.file } + backdrops
        writableDatabase.run {
            beginTransaction()
            try {
                ids.forEach { val arg = arrayOf(it.toString()); delete("attachments", "note_id = ?", arg); delete("notes", "id = ?", arg)
                    delete("note_versions", "note_id = ?", arg) }
                setTransactionSuccessful()
            } finally { endTransaction() }
        }
        files.forEach { File(attachmentDir, it).delete() }
    }

    override fun addFolder(name: String, byArka: Boolean): Long {
        val last = readableDatabase.rawQuery("SELECT COALESCE(MAX(position), -1) FROM folders", null).use { if (it.moveToFirst()) it.getInt(0) else -1 }
        return writableDatabase.insertOrThrow("folders", null, ContentValues().apply { put("name", name); put("position", last + 1); put("by_arka", if (byArka) 1 else 0) })
    }

    override fun saveFolder(folder: Folder) {
        val old = folders().firstOrNull { it.id == folder.id } ?: return
        writableDatabase.update("folders", ContentValues().apply {
            put("name", folder.name); put("position", folder.position); put("cover", folder.cover); put("cover_file", folder.coverFile)
        }, "id = ?", arrayOf(folder.id.toString()))
        if (old.coverFile != null && old.coverFile != folder.coverFile) File(attachmentDir, old.coverFile).delete()
    }

    override fun reorderFolders(ids: List<Long>) = writableDatabase.run {
        val order = ids + folders().map { it.id }.filter { it !in ids }
        beginTransaction()
        try {
            order.forEachIndexed { i, id -> update("folders", ContentValues().apply { put("position", i) }, "id = ?", arrayOf(id.toString())) }
            setTransactionSuccessful()
        } finally { endTransaction() }
    }

    override fun renameFolder(id: Long, name: String) {
        writableDatabase.update("folders", ContentValues().apply { put("name", name) }, "id = ?", arrayOf(id.toString()))
    }

    override fun deleteFolder(id: Long) = writableDatabase.run {
        folders().firstOrNull { it.id == id }?.coverFile?.let { File(attachmentDir, it).delete() }
        beginTransaction()
        try {
            update("notes", ContentValues().apply { putNull("folder_id") }, "folder_id = ?", arrayOf(id.toString()))
            delete("folders", "id = ?", arrayOf(id.toString()))
            setTransactionSuccessful()
        } finally { endTransaction() }
    }

    override fun tasks(): List<Task> = readTasks("deleted_at IS NULL")
    override fun trashedTasks(): List<Task> = readTasks("deleted_at IS NOT NULL")

    private fun readTasks(where: String): List<Task> = readableDatabase.query("tasks", null, where, null, null, null, "created_at DESC").use { c ->
        buildList {
            while (c.moveToNext()) add(Task(c.long("id"), c.getString(c.getColumnIndexOrThrow("text")), c.long("done") == 1L,
                c.long("created_at"), c.long("updated_at"), c.longOrNull("remind_at"), Repeat.of(c.stringOrNull("repeat")) ?: Repeat.ONCE,
                c.longOrNull("deleted_at"), c.long("by_arka") == 1L))
        }
    }

    override fun previousVersion(noteId: Long): PreviousVersion? =
        readableDatabase.query("note_versions", null, "note_id = ?", arrayOf(noteId.toString()), null, null, null).use { c ->
            if (c.moveToFirst()) PreviousVersion(noteId, c.getString(c.getColumnIndexOrThrow("title")), c.getString(c.getColumnIndexOrThrow("body")),
                c.long("saved_at"), c.long("ai_at")) else null
        }

    override fun keepPrevious(version: PreviousVersion) {
        writableDatabase.insertWithOnConflict("note_versions", null, ContentValues().apply {
            put("note_id", version.noteId); put("title", version.title); put("body", version.body); put("saved_at", version.savedAt); put("ai_at", version.aiAt)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun clearPrevious(noteId: Long) { writableDatabase.delete("note_versions", "note_id = ?", arrayOf(noteId.toString())) }

    override fun saveTask(task: Task): Long {
        val values = ContentValues().apply {
            put("text", task.text); put("done", if (task.done) 1 else 0); put("created_at", task.createdAt)
            put("updated_at", task.updatedAt); put("remind_at", task.remindAt); put("repeat", task.repeat.key)
            put("deleted_at", task.deletedAt); put("by_arka", if (task.byArka) 1 else 0)
        }
        if (task.id == 0L) return writableDatabase.insertOrThrow("tasks", null, values)
        writableDatabase.update("tasks", values, "id = ?", arrayOf(task.id.toString()))
        return task.id
    }

    override fun deleteTask(id: Long) { writableDatabase.delete("tasks", "id = ?", arrayOf(id.toString())) }

    override fun attachments(noteId: Long): List<Attachment> = readAttachments("note_id = ?", arrayOf(noteId.toString()))

    override fun allAttachments(): List<Attachment> = readAttachments(null, null)

    private fun readAttachments(where: String?, args: Array<String>?): List<Attachment> =
        readableDatabase.query("attachments", null, where, args, null, null, "created_at, id").use { c ->
            buildList {
                while (c.moveToNext()) {
                    val kind = runCatching { Attachment.Kind.valueOf(c.getString(c.getColumnIndexOrThrow("kind"))) }.getOrDefault(Attachment.Kind.PHOTO)
                    add(Attachment(c.long("id"), c.long("note_id"), kind, c.getString(c.getColumnIndexOrThrow("file")), c.long("created_at"), c.long("duration_ms")))
                }
            }
        }

    override fun addAttachment(attachment: Attachment): Long = writableDatabase.insertOrThrow("attachments", null, ContentValues().apply {
        put("note_id", attachment.noteId); put("kind", attachment.kind.name); put("file", attachment.file); put("created_at", attachment.createdAt)
        put("duration_ms", attachment.durationMs)
    })

    override fun deleteAttachment(id: Long) {
        val file = readableDatabase.query("attachments", arrayOf("file"), "id = ?", arrayOf(id.toString()), null, null, null)
            .use { if (it.moveToFirst()) it.getString(0) else null } ?: return
        writableDatabase.delete("attachments", "id = ?", arrayOf(id.toString()))
        File(attachmentDir, file).delete()
    }

    override fun setting(key: String): String? =
        readableDatabase.query("settings", arrayOf("value"), "key = ?", arrayOf(key), null, null, null).use { if (it.moveToFirst()) it.getString(0) else null }

    override fun putSetting(key: String, value: String) {
        writableDatabase.insertWithOnConflict("settings", null, ContentValues().apply { put("key", key); put("value", value) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun Cursor.long(column: String) = getLong(getColumnIndexOrThrow(column))
    private fun Cursor.longOrNull(column: String) = getColumnIndexOrThrow(column).let { if (isNull(it)) null else getLong(it) }
    private fun Cursor.stringOrNull(column: String) = getColumnIndexOrThrow(column).let { if (isNull(it)) null else getString(it) }

    private fun Cursor.toNote() = Note(
        id = long("id"), title = getString(getColumnIndexOrThrow("title")), body = getString(getColumnIndexOrThrow("body")),
        folderId = longOrNull("folder_id"), locked = long("locked") == 1L, pinned = long("pinned") == 1L,
        color = long("color").toInt(), remindAt = longOrNull("remind_at"), createdAt = long("created_at"),
        updatedAt = long("updated_at"), deletedAt = longOrNull("deleted_at"), repeat = Repeat.of(stringOrNull("repeat")) ?: Repeat.ONCE,
        alarm = long("alarm") == 1L, paper = Paper.of(stringOrNull("paper")) ?: Paper.NONE, backdrop = stringOrNull("backdrop"),
        backdropBlur = long("backdrop_blur").toInt(), backdropFade = long("backdrop_fade").toInt(), byArka = long("by_arka") == 1L,
    )

    private companion object { const val VERSION = 6 }
}
