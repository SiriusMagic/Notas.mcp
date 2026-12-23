package com.zirakusa.notas.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * «Copias locales»: what goes into a backup file and what comes back from it (tested in BackupTest). The file is a ZIP
 * the person saves wherever they choose (system file picker, no storage permission) with `notas.json` (this format)
 * and the attachment files under `files/`. Restoring never replaces anything: it adds what is missing.
 */
object Backup {
    const val FORMAT = "notas-backup"
    const val VERSION = 1
    const val JSON_NAME = "notas.json"
    const val FILES_DIR = "files/"
    private val safe = Regex("^[A-Za-z0-9._-]{1,80}$")

    class Invalid(message: String) : Exception(message)

    data class Content(
        val createdAt: Long, val appVersion: String, val folders: List<Folder>, val notes: List<Note>,
        val attachments: List<Attachment>, val tasks: List<Task>,
    ) {
        val files get() = attachments.map { it.file } + notes.mapNotNull { it.backdrop } + folders.mapNotNull { it.coverFile }
    }

    /** A file name from a backup is used only when it is a plain name (no folders, no «..»): no writing outside. */
    fun safeName(name: String) = safe.matches(name) && name != "." && name != ".."

    /**
     * What to back up: every note that is not in the trash (locked ones only when [withLocked], after the phone's lock
     * said yes), the folders, the tasks, and the attachments of the notes that go.
     */
    fun collect(notes: List<Note>, folders: List<Folder>, tasks: List<Task>, attachments: List<Attachment>, withLocked: Boolean,
        now: Long, version: String): Content {
        val chosen = notes.filter { it.deletedAt == null && (withLocked || !it.locked) }
        val ids = chosen.map { it.id }.toSet()
        return Content(now, version, folders, chosen, attachments.filter { it.noteId in ids }, tasks)
    }

    fun encode(c: Content): String = JSONObject()
        .put("format", FORMAT).put("version", VERSION).put("created_at", c.createdAt).put("app_version", c.appVersion)
        .put("folders", JSONArray(c.folders.map { f ->
            JSONObject().put("id", f.id).put("name", f.name).put("position", f.position).put("cover", f.cover).put("cover_file", f.coverFile ?: JSONObject.NULL)
        }))
        .put("notes", JSONArray(c.notes.map { n ->
            JSONObject().put("id", n.id).put("title", n.title).put("body", n.body).put("folder_id", n.folderId ?: JSONObject.NULL)
                .put("locked", n.locked).put("pinned", n.pinned).put("color", n.color).put("remind_at", n.remindAt ?: JSONObject.NULL)
                .put("created_at", n.createdAt).put("updated_at", n.updatedAt).put("repeat", n.repeat.key).put("alarm", n.alarm)
                .put("paper", n.paper.key).put("backdrop", n.backdrop ?: JSONObject.NULL).put("backdrop_blur", n.backdropBlur)
                .put("backdrop_fade", n.backdropFade).put("by_arka", n.byArka)
        }))
        .put("attachments", JSONArray(c.attachments.map { a ->
            JSONObject().put("note_id", a.noteId).put("kind", a.kind.name).put("file", a.file).put("created_at", a.createdAt).put("duration_ms", a.durationMs)
        }))
        .put("tasks", JSONArray(c.tasks.map { t ->
            JSONObject().put("text", t.text).put("done", t.done).put("created_at", t.createdAt).put("updated_at", t.updatedAt)
                .put("remind_at", t.remindAt ?: JSONObject.NULL).put("repeat", t.repeat.key).put("by_arka", t.byArka)
        }))
        .toString()

    /** Reads `notas.json`; anything that is not a Notas backup, or a newer format, is [Invalid]. */
    fun decode(text: String): Content {
        val o = runCatching { JSONObject(text) }.getOrElse { throw Invalid("not json") }
        if (o.optString("format") != FORMAT) throw Invalid("not a notas backup")
        if (o.optInt("version", 0) !in 1..VERSION) throw Invalid("newer format")
        fun JSONObject.longOrNull(k: String) = if (isNull(k) || !has(k)) null else optLong(k)
        fun JSONObject.fileOrNull(k: String) = if (isNull(k) || !has(k)) null else optString(k).takeIf(::safeName)
        fun arr(k: String) = o.optJSONArray(k) ?: JSONArray()
        fun <T> JSONArray.map(f: (JSONObject) -> T?) = (0 until length()).mapNotNull { optJSONObject(it)?.let(f) }
        val folders = arr("folders").map { f ->
            Folder(f.optLong("id"), f.optString("name").trim().take(60).ifEmpty { return@map null }, f.optInt("position"), f.optInt("cover"), f.fileOrNull("cover_file"))
        }
        val notes = arr("notes").map { n ->
            Note(n.optLong("id"), n.optString("title").take(200), n.optString("body").take(100_000), n.longOrNull("folder_id"),
                n.optBoolean("locked"), n.optBoolean("pinned"), n.optInt("color"), n.longOrNull("remind_at"), n.optLong("created_at"),
                n.optLong("updated_at"), null, Repeat.of(n.optString("repeat")) ?: Repeat.ONCE, n.optBoolean("alarm"),
                Paper.of(n.optString("paper")) ?: Paper.NONE, n.fileOrNull("backdrop"), n.optInt("backdrop_blur").coerceIn(0, 100),
                n.optInt("backdrop_fade").coerceIn(0, 100), n.optBoolean("by_arka"))
        }
        val attachments = arr("attachments").map { a ->
            val kind = runCatching { Attachment.Kind.valueOf(a.optString("kind")) }.getOrNull() ?: return@map null
            Attachment(0, a.optLong("note_id"), kind, a.fileOrNull("file") ?: return@map null, a.optLong("created_at"), a.optLong("duration_ms"))
        }
        val tasks = arr("tasks").map { t ->
            Task(0, t.optString("text").trim().take(500).ifEmpty { return@map null }, t.optBoolean("done"), t.optLong("created_at"),
                t.optLong("updated_at"), t.longOrNull("remind_at"), Repeat.of(t.optString("repeat")) ?: Repeat.ONCE, byArka = t.optBoolean("by_arka"))
        }
        return Content(o.optLong("created_at"), o.optString("app_version"), folders, notes, attachments, tasks)
    }

    /** «Restaurar»: the whole backup, the notes of one folder (null = «Sin categoría»), or some notes. */
    sealed interface Selection {
        data object All : Selection
        data class InFolder(val folderId: Long?) : Selection
        data class Notes(val ids: Set<Long>) : Selection
    }

    /** One note to add: [folderName] is where it goes (null = «Sin categoría»). */
    data class Restored(val note: Note, val folderName: String?, val attachments: List<Attachment>)

    data class Plan(val newFolders: List<Folder>, val notes: List<Restored>, val tasks: List<Task>, val skipped: Int) {
        /** Locked notes need the phone's lock before they are added. */
        val locked get() = notes.count { it.note.locked }
    }

    /**
     * What restoring [selection] adds: notes that are not already on the phone (same title, text and creation time),
     * the folders they need (an existing folder with the same name is used), and, for the whole backup, the tasks that
     * are missing. Reminders in the past are dropped.
     */
    fun plan(c: Content, selection: Selection, existing: List<Note>, folders: List<Folder>, now: Long, existingTasks: List<Task> = emptyList()): Plan {
        val chosen = c.notes.filter { n ->
            when (selection) {
                Selection.All -> true
                is Selection.InFolder -> n.folderId == selection.folderId || (selection.folderId == null && c.folders.none { it.id == n.folderId })
                is Selection.Notes -> n.id in selection.ids
            }
        }
        val here = existing.filter { it.deletedAt == null }.map { Triple(it.title, it.body, it.createdAt) }.toSet()
        val fresh = chosen.filter { Triple(it.title, it.body, it.createdAt) !in here }
        val names = folders.map { NotesRules.fold(it.name.trim()) }.toMutableSet()
        val newFolders = mutableListOf<Folder>()
        val restored = fresh.map { n ->
            val folder = c.folders.firstOrNull { it.id == n.folderId }
            if (folder != null && names.add(NotesRules.fold(folder.name.trim()))) newFolders.add(folder.copy(id = 0))
            Restored(n.copy(id = 0, folderId = null, remindAt = n.remindAt?.takeIf { it > now }), folder?.name,
                c.attachments.filter { it.noteId == n.id })
        }
        val have = existingTasks.map { it.text to it.createdAt }.toSet()
        val tasks = if (selection != Selection.All) emptyList()
            else c.tasks.filter { (it.text to it.createdAt) !in have }.map { it.copy(remindAt = it.remindAt?.takeIf { r -> r > now }) }
        return Plan(newFolders, restored, tasks, chosen.size - fresh.size)
    }

    /** The text with every attachment mark pointing to its new file name ([renamed]: old → new). */
    /** The backup's files that [plan] needs (attachments, backgrounds, folder covers). */
    fun filesOf(plan: Plan): List<String> = (plan.notes.flatMap { r -> r.attachments.map { it.file } + listOfNotNull(r.note.backdrop) } +
        plan.newFolders.mapNotNull { it.coverFile }).distinct()

    fun renameMarks(body: String, renamed: Map<String, String>): String = body.split('\n').joinToString("\n") { line ->
        renamed.entries.firstOrNull { line == Blocks.imageMark(it.key) || line == Blocks.audioMark(it.key) }?.let { (old, new) ->
            if (line.startsWith("[img:")) Blocks.imageMark(new) else Blocks.audioMark(new)
        } ?: line
    }
}

/** When the last backup was made and how big it was, kept in the settings table. */
object BackupInfo {
    private const val KEY = "last_backup"
    fun read(store: NoteStore): Pair<Long, Long>? =
        store.setting(KEY)?.split(' ')?.takeIf { it.size == 2 }?.let { (a, b) -> a.toLongOrNull()?.let { t -> b.toLongOrNull()?.let { t to it } } }
    fun write(store: NoteStore, at: Long, bytes: Long) = store.putSetting(KEY, "$at $bytes")
}
