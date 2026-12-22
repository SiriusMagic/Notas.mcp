package com.zirakusa.notas.mcp

import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.Folder
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.NoteSort
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.Paper
import com.zirakusa.notas.data.PreviousVersion
import com.zirakusa.notas.data.Repeat
import com.zirakusa.notas.data.Section
import com.zirakusa.notas.data.Task
import com.zirakusa.notas.data.TaskSort
import com.zirakusa.notas.data.TextEdits
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** What the tools read and change; the app gives the real notes (and refreshes screen and widgets), tests a fresh store. */
interface NotesData {
    fun notes(): List<Note>
    fun folders(): List<Folder>
    fun tasks(): List<Task>
    fun saveNote(note: Note): Long
    fun addFolder(name: String): Long
    fun saveTask(task: Task): Long
    /** Sends a task to the tasks' «Eliminadas recientemente» (the person can restore it for 30 days). Never deletes for good. */
    fun trashTask(task: Task) { saveTask(task.copy(deletedAt = now(), remindAt = null)) }
    /** Keeps the note's title and text before an AI replaces them («Versión anterior», restorable from ⋮ on the phone). */
    fun keepPrevious(version: PreviousVersion) = Unit
    fun previousVersion(noteId: Long): PreviousVersion? = null
    fun attachments(noteId: Long): List<Attachment> = emptyList()
    fun saveFolder(folder: Folder) = Unit
    fun reorderFolders(ids: List<Long>) = Unit
    /** Sets ([at] not null) or removes the phone's alarm of a note («note») or task («task»). */
    fun schedule(kind: String, id: Long, at: Long?, text: String) = Unit
    /** «Copias locales»: when the last backup was made and its size in bytes (null: never). */
    fun lastBackup(): Pair<Long, Long>? = null
    fun now(): Long = System.currentTimeMillis()
}

/** An expected failure the AI can read (structuredContent.error.code), never a crash. */
class ToolFailure(val code: String, message: String) : Exception(message)

/**
 * The notes' MCP tools. Locked notes and the trash are invisible here: asking for one answers NOT_FOUND, exactly as for
 * a note that does not exist. READ tokens list, search and read; WRITE tokens also create, edit, move, pin and delete
 * (to the trash, as on the phone). Arguments are checked one by one; nothing is ever run as code.
 */
object NotesTools {
    class Tool(val name: String, val description: String, val write: Boolean, val schema: JSONObject)

    const val TITLE_MAX = 200
    const val BODY_MAX = 100_000
    const val QUERY_MAX = 200
    const val TASK_MAX = 500

    private fun schema(vararg props: Pair<String, JSONObject>, required: List<String> = emptyList()) = JSONObject()
        .put("type", "object").put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
        .put("required", JSONArray(required)).put("additionalProperties", false)
    private fun str(d: String) = JSONObject().put("type", "string").put("description", d)
    private fun int(d: String) = JSONObject().put("type", "integer").put("description", d)
    private fun bool(d: String) = JSONObject().put("type", "boolean").put("description", d)
    private fun intOrNull(d: String) = JSONObject().put("type", JSONArray(listOf("integer", "null"))).put("description", d)

    private val ID = "id" to int("Note id (from notes_list or notes_search).")
    private val LIMIT = "limit" to int("How many, 1–100 (default 20).")
    private val OFFSET = "offset" to int("Skip this many (default 0), to page.")

    private val REPEAT = "repeat" to str("once (default), daily, weekdays, weekly, biweekly, monthly or yearly.")
    private val AT = "at" to JSONObject().put("type", JSONArray(listOf("string", "null")))
        .put("description", "When, ISO-8601 with offset (2026-12-24T09:00:00-05:00), in the future; null removes the reminder.")

    val tools = listOf(
        Tool("notes_list", "List notes, pinned first then by sort. Optional folder_id (null = «Sin categoría»; omit for all).", false,
            schema("folder_id" to intOrNull("Folder id, or null for notes without folder."),
                "sort" to str("edited (newest edit, default), created (newest created) or reminder (nearest reminder first)."), LIMIT, OFFSET)),
        Tool("notes_search", "Find notes whose title or text has every word of the query (ignores case and accents).", false,
            schema("query" to str("Words to look for."), LIMIT, OFFSET, required = listOf("query"))),
        Tool("notes_get", "Read one note whole: title, text, folder, pinned, dates, reminder (time, repeat, style), word count, " +
            "checklist progress, paper and its photos, drawings and voice recordings (how many).", false, schema(ID, required = listOf("id"))),
        Tool("notes_folders", "List the folders in the drawer's order with how many notes each has and their cover.", false, schema()),
        Tool("tasks_list", "List the tasks: pending first, then the done ones.", false,
            schema("include_done" to bool("Also list done tasks (default true)."),
                "sort" to str("recent (newest first, default) or reminder (nearest reminder first)."))),
        Tool("notes_audio_list", "List a note's voice recordings: id, length in seconds and when it was recorded. The audio itself " +
            "stays on the phone.", false, schema(ID, required = listOf("id"))),
        Tool("notes_backup_info", "When the last local backup was made, and what a new backup would hold (notes, folders, " +
            "tasks, attachments; locked notes only if the person unlocks them). Backups are made and restored on the phone.", false, schema()),
        Tool("notes_create", "Create a note. Give a title, a text or both. Marks: '# ' heading, **bold**, '☐ ' checkbox, '• ' bullet.", true,
            schema("title" to str("Title (up to $TITLE_MAX characters)."), "body" to str("Text (up to $BODY_MAX characters)."),
                "folder_id" to intOrNull("Folder id; omit or null for «Sin categoría»."))),
        Tool("notes_update", "Change a note's title or text, or add text at its end (append). When the title or text is replaced, the " +
            "previous version is kept on the phone and the person can restore it (⋮ › Versión anterior).", true,
            schema(ID, "title" to str("New title."), "body" to str("New whole text."), "append" to str("Text to add on a new line at the end."),
                required = listOf("id"))),
        Tool("notes_move", "Move a note to a folder (null = «Sin categoría»).", true,
            schema(ID, "folder_id" to intOrNull("Folder id or null."), required = listOf("id", "folder_id"))),
        Tool("notes_pin", "Pin a note (it shows first) or unpin it.", true, schema(ID, "pinned" to bool("true to pin."), required = listOf("id", "pinned"))),
        Tool("notes_delete", "Send a note to «Recientemente eliminados» (the user can restore it for 30 days).", true, schema(ID, required = listOf("id"))),
        Tool("folders_create", "Create a folder.", true, schema("name" to str("Folder name (up to 60 characters)."), required = listOf("name"))),
        Tool("tasks_create", "Add a task.", true, schema("text" to str("What to do (up to $TASK_MAX characters)."), required = listOf("text"))),
        Tool("tasks_complete", "Mark a task done, or pending again with done=false.", true,
            schema("id" to int("Task id."), "done" to bool("Default true."), required = listOf("id"))),
        Tool("tasks_delete", "Send a task to the tasks' «Eliminadas recientemente» (the user can restore it for 30 days).", true, schema("id" to int("Task id."), required = listOf("id"))),
        Tool("notes_set_reminder", "Set or remove a note's reminder, with repeat and style (banner or alarm).", true,
            schema(ID, AT, REPEAT, "style" to str("banner (notification, default) or alarm (full screen with sound)."), required = listOf("id", "at"))),
        Tool("tasks_set_reminder", "Set or remove a task's reminder, with repeat.", true,
            schema("id" to int("Task id."), AT, REPEAT, required = listOf("id", "at"))),
        Tool("notes_set_style", "Change a note's paper (none, lines, grid, dots) or background (0 follows the theme, 1–$SKINS_MAX).", true,
            schema(ID, "paper" to str("none, lines, grid or dots."), "background" to int("0–$SKINS_MAX."), required = listOf("id"))),
        Tool("folders_rename", "Rename a folder.", true,
            schema("id" to int("Folder id."), "name" to str("New name (up to 60 characters)."), required = listOf("id", "name"))),
        Tool("folders_set_cover", "Give a folder a cover colour (0–$COVERS_MAX).", true,
            schema("id" to int("Folder id."), "cover" to int("0–$COVERS_MAX."), required = listOf("id", "cover"))),
        Tool("folders_reorder", "Put the folders in this order in the drawer (every folder id, once).", true,
            schema("ids" to JSONObject().put("type", "array").put("items", JSONObject().put("type", "integer")).put("description", "All folder ids in the new order."),
                required = listOf("ids"))),
    )

    /** Backgrounds (Skins) and folder covers (Covers) the tools may pick, past the default 0. */
    const val SKINS_MAX = 10
    const val COVERS_MAX = 11

    fun available(access: Access) = tools.filter { access == Access.WRITE || !it.write }

    fun call(name: String, args: JSONObject, access: Access, data: NotesData): JSONObject {
        val tool = tools.firstOrNull { it.name == name } ?: throw ToolFailure("UNKNOWN_TOOL", "No tool called «$name».")
        if (tool.write && access != Access.WRITE) throw ToolFailure("READ_ONLY", "This token is read-only.")
        val allowed = tool.schema.getJSONObject("properties").keys().asSequence().toSet()
        args.keys().forEach { if (it !in allowed) throw ToolFailure("BAD_ARGUMENT", "Unknown argument «$it».") }
        return when (name) {
            "notes_list" -> {
                val sort = choice(args, "sort", NoteSort::of) ?: NoteSort.EDITED
                page(NotesRules.visible(data.notes(), Section.All, sort = sort).filter { n -> !args.has("folder_id") || n.folderId == optId(args, "folder_id") }, args)
            }
            "notes_search" -> page(NotesRules.visible(data.notes(), Section.All, text(args, "query", QUERY_MAX, required = true)!!), args)
            "notes_get" -> note(data, args).let { n -> details(full(n, data.folders()), n, data.attachments(n.id)) }
            "notes_folders" -> JSONObject().put("folders", JSONArray(data.folders().map { f ->
                JSONObject().put("id", f.id).put("name", f.name).put("notes", NotesRules.count(data.notes(), Section.InFolder(f.id)))
                    .put("position", f.position).put("cover", f.cover).put("cover_picture", f.coverFile != null)
            })).put("uncategorized", NotesRules.count(data.notes(), Section.Uncategorized))
            "tasks_list" -> {
                val done = if (args.has("include_done")) flag(args, "include_done") else true
                val sort = choice(args, "sort", TaskSort::of) ?: TaskSort.RECENT
                JSONObject().put("tasks", JSONArray(NotesRules.visibleTasks(data.tasks(), sort = sort).filter { done || !it.done }.map(::task)))
            }
            "notes_audio_list" -> {
                val n = note(data, args)
                JSONObject().put("id", n.id).put("recordings", JSONArray(data.attachments(n.id).filter { it.kind == Attachment.Kind.AUDIO }.map { a ->
                    JSONObject().put("id", a.id).put("seconds", a.durationMs / 1000).put("recorded_at", iso(a.createdAt))
                }))
            }
            "notes_backup_info" -> {
                val notes = data.notes().filter { it.deletedAt == null }
                val open = notes.filter { !it.locked }
                val last = data.lastBackup()
                // No size: a backup may hold locked notes, and its size would hint at them.
                JSONObject().put("last_backup", last?.let { iso(it.first) } ?: JSONObject.NULL)
                    .put("notes", open.size).put("folders", data.folders().size)
                    .put("tasks", data.tasks().size).put("attachments", open.sumOf { data.attachments(it.id).size })
            }
            "notes_create" -> {
                val title = text(args, "title", TITLE_MAX).orEmpty().replace("\n", " ")
                val body = text(args, "body", BODY_MAX).orEmpty()
                if (NotesRules.isEmpty(title, body)) throw ToolFailure("BAD_ARGUMENT", "Give a title or a text.")
                val now = data.now()
                val id = data.saveNote(Note(title = title, body = body, folderId = folder(data, args), createdAt = now, updatedAt = now))
                full(data.notes().first { it.id == id }, data.folders())
            }
            "notes_update" -> {
                val n = note(data, args)
                val title = text(args, "title", TITLE_MAX)?.replace("\n", " ")
                val body = text(args, "body", BODY_MAX)
                val append = text(args, "append", BODY_MAX)
                if (title == null && body == null && append == null) throw ToolFailure("BAD_ARGUMENT", "Give title, body or append.")
                var newBody = body ?: n.body
                if (append != null) newBody = if (newBody.isEmpty()) append else newBody.trimEnd('\n') + "\n" + append
                if (newBody.length > BODY_MAX) throw ToolFailure("TOO_LONG", "The text would pass $BODY_MAX characters.")
                val next = n.copy(title = title ?: n.title, body = newBody, updatedAt = data.now())
                if (NotesRules.isEmpty(next.title, next.body)) throw ToolFailure("BAD_ARGUMENT", "A note cannot be left empty; use notes_delete.")
                // Replacing (not only appending) keeps what was there, so the person can bring it back on the phone. If the AI
                // already replaced it and the person has not edited since, the version from before the first replace stays.
                val replaces = title != null && title != n.title || body != null && body != n.body
                val prev = data.previousVersion(n.id)
                val aiWasLast = prev != null && prev.aiAt == n.updatedAt
                if (replaces && !aiWasLast) data.keepPrevious(PreviousVersion(n.id, n.title, n.body, data.now(), next.updatedAt))
                else if (aiWasLast) data.keepPrevious(prev.copy(aiAt = next.updatedAt))
                data.saveNote(next); full(next, data.folders()).put("previous_version_kept", replaces)
            }
            "notes_move" -> {
                val before = note(data, args)
                val n = before.copy(folderId = folder(data, args), updatedAt = data.now())
                // Still the AI's change: a kept version stays the person's.
                data.previousVersion(n.id)?.takeIf { it.aiAt == before.updatedAt }?.let { data.keepPrevious(it.copy(aiAt = n.updatedAt)) }
                data.saveNote(n); full(n, data.folders())
            }
            "notes_pin" -> { val n = note(data, args).copy(pinned = flag(args, "pinned")); data.saveNote(n); full(n, data.folders()) }
            "notes_delete" -> {
                val n = note(data, args)
                data.saveNote(n.copy(deletedAt = data.now(), remindAt = null))
                data.schedule(NOTE, n.id, null, NotesRules.displayTitle(n))
                JSONObject().put("deleted", n.id).put("restorable_days", NotesRules.TRASH_DAYS)
            }
            "folders_create" -> {
                val name = text(args, "name", 60, required = true)!!.trim()
                if (name.isEmpty()) throw ToolFailure("BAD_ARGUMENT", "The name is empty.")
                JSONObject().put("id", data.addFolder(name)).put("name", name)
            }
            "tasks_create" -> {
                val text = text(args, "text", TASK_MAX, required = true)!!.replace('\n', ' ').trim()
                if (text.isEmpty()) throw ToolFailure("BAD_ARGUMENT", "The text is empty.")
                val now = data.now()
                val id = data.saveTask(Task(text = text, createdAt = now, updatedAt = now))
                task(data.tasks().first { it.id == id })
            }
            "tasks_complete" -> {
                val t = taskOf(data, args)
                val done = if (args.has("done")) flag(args, "done") else true
                val next = t.copy(done = done, updatedAt = data.now()); data.saveTask(next); task(next)
            }
            "tasks_delete" -> {
                val t = taskOf(data, args)
                data.trashTask(t); data.schedule(TASK, t.id, null, t.text)
                JSONObject().put("deleted", t.id).put("restorable_days", NotesRules.TRASH_DAYS)
            }
            "notes_set_reminder" -> {
                val n = note(data, args)
                val at = moment(args, data.now())
                val repeat = choice(args, "repeat", Repeat::of) ?: Repeat.ONCE
                val alarm = when (args.optString("style", "banner")) {
                    "banner" -> false; "alarm" -> true; else -> throw ToolFailure("BAD_ARGUMENT", "«style» must be banner or alarm.")
                }
                val next = n.copy(remindAt = at, repeat = if (at == null) Repeat.ONCE else repeat, alarm = at != null && alarm)
                data.saveNote(next)
                data.schedule(NOTE, n.id, at, NotesRules.displayTitle(n))
                details(full(next, data.folders()), next, data.attachments(n.id))
            }
            "tasks_set_reminder" -> {
                val t = taskOf(data, args)
                val at = moment(args, data.now())
                val next = t.copy(remindAt = at, repeat = if (at == null) Repeat.ONCE else choice(args, "repeat", Repeat::of) ?: Repeat.ONCE)
                data.saveTask(next)
                data.schedule(TASK, t.id, at.takeIf { !t.done }, t.text)
                task(next)
            }
            "notes_set_style" -> {
                val n = note(data, args)
                val paper = choice(args, "paper", Paper::of)
                val background = if (args.has("background")) optNumber(args, "background", 0, SKINS_MAX) else null
                if (paper == null && background == null) throw ToolFailure("BAD_ARGUMENT", "Give paper or background.")
                val next = n.copy(paper = paper ?: n.paper, color = background ?: n.color)
                data.saveNote(next); details(full(next, data.folders()), next, data.attachments(n.id))
            }
            "folders_rename" -> {
                val f = folderOf(data, args)
                val name = text(args, "name", 60, required = true)!!.trim()
                if (name.isEmpty()) throw ToolFailure("BAD_ARGUMENT", "The name is empty.")
                if (data.folders().any { it.id != f.id && NotesRules.fold(it.name) == NotesRules.fold(name) }) throw ToolFailure("NAME_TAKEN", "Another folder is called «$name».")
                data.saveFolder(f.copy(name = name)); JSONObject().put("id", f.id).put("name", name)
            }
            "folders_set_cover" -> {
                val f = folderOf(data, args)
                val cover = optNumber(args, "cover", 0, COVERS_MAX) ?: throw ToolFailure("BAD_ARGUMENT", "Give «cover» (0–$COVERS_MAX).")
                // A picture the person chose is never removed from here: it is changed on the phone.
                if (f.coverFile != null) throw ToolFailure("ON_PHONE", "This folder has a picture as cover; the person changes it on the phone.")
                data.saveFolder(f.copy(cover = cover)); JSONObject().put("id", f.id).put("cover", cover)
            }
            "folders_reorder" -> {
                val raw = args.opt("ids") as? JSONArray ?: throw ToolFailure("BAD_ARGUMENT", "«ids» must be a list of folder ids.")
                val ids = (0 until raw.length()).map { (raw.opt(it) as? Int)?.toLong() ?: (raw.opt(it) as? Long) ?: throw ToolFailure("BAD_ARGUMENT", "«ids» must hold whole numbers.") }
                val all = data.folders().map { it.id }
                ids.firstOrNull { it !in all }?.let { throw ToolFailure("FOLDER_NOT_FOUND", "No folder with id $it.") }
                if (ids.size != all.size || ids.toSet().size != ids.size) throw ToolFailure("BAD_ARGUMENT", "Give every folder id once.")
                data.reorderFolders(ids)
                JSONObject().put("folders", JSONArray(data.folders().map { JSONObject().put("id", it.id).put("name", it.name) }))
            }
            else -> throw ToolFailure("UNKNOWN_TOOL", "No tool called «$name».")
        }
    }

    /** The notes an AI may see: not locked, not in the trash. */
    private fun visible(data: NotesData) = NotesRules.visible(data.notes(), Section.All)

    private fun note(data: NotesData, args: JSONObject): Note {
        val id = id(args, "id")
        return visible(data).firstOrNull { it.id == id } ?: throw ToolFailure("NOT_FOUND", "No note with id $id.")
    }

    private fun taskOf(data: NotesData, args: JSONObject): Task {
        val id = id(args, "id")
        return data.tasks().firstOrNull { it.id == id } ?: throw ToolFailure("NOT_FOUND", "No task with id $id.")
    }

    private fun folderOf(data: NotesData, args: JSONObject): Folder {
        val id = id(args, "id")
        return data.folders().firstOrNull { it.id == id } ?: throw ToolFailure("FOLDER_NOT_FOUND", "No folder with id $id.")
    }

    private fun <T> choice(args: JSONObject, key: String, of: (String) -> T?): T? {
        if (!args.has(key) || args.isNull(key)) return null
        val v = args.opt(key) as? String ?: throw ToolFailure("BAD_ARGUMENT", "«$key» must be text.")
        return of(v.lowercase()) ?: throw ToolFailure("BAD_ARGUMENT", "«$key» does not accept «$v».")
    }

    private fun optNumber(args: JSONObject, key: String, min: Int, max: Int): Int? {
        if (!args.has(key)) return null
        val v = args.opt(key) as? Int ?: throw ToolFailure("BAD_ARGUMENT", "«$key» must be a whole number.")
        if (v !in min..max) throw ToolFailure("BAD_ARGUMENT", "«$key» must be $min–$max.")
        return v
    }

    /** «at»: an ISO-8601 moment in the future, or null to remove. */
    private fun moment(args: JSONObject, now: Long): Long? {
        if (!args.has("at")) throw ToolFailure("BAD_ARGUMENT", "«at» is required (null removes).")
        if (args.isNull("at")) return null
        val v = args.opt("at") as? String ?: throw ToolFailure("BAD_ARGUMENT", "«at» must be ISO-8601 text or null.")
        val at = runCatching { java.time.OffsetDateTime.parse(v).toInstant().toEpochMilli() }
            .recoverCatching { Instant.parse(v).toEpochMilli() }.getOrNull() ?: throw ToolFailure("BAD_ARGUMENT", "«at» is not an ISO-8601 time with offset.")
        if (at <= now) throw ToolFailure("BAD_ARGUMENT", "«at» is in the past.")
        return at
    }

    private fun folder(data: NotesData, args: JSONObject): Long? {
        val id = optId(args, "folder_id") ?: return null
        if (data.folders().none { it.id == id }) throw ToolFailure("FOLDER_NOT_FOUND", "No folder with id $id.")
        return id
    }

    private fun id(args: JSONObject, key: String): Long {
        if (!args.has(key) || args.isNull(key)) throw ToolFailure("BAD_ARGUMENT", "«$key» is required.")
        return optId(args, key)!!
    }

    private fun optId(args: JSONObject, key: String): Long? {
        if (!args.has(key) || args.isNull(key)) return null
        val v = args.get(key)
        val id = when (v) { is Int -> v.toLong(); is Long -> v; is String -> v.toLongOrNull(); else -> null }
        if (id == null || id <= 0) throw ToolFailure("BAD_ARGUMENT", "«$key» must be a whole number above 0.")
        return id
    }

    private fun flag(args: JSONObject, key: String): Boolean =
        args.opt(key) as? Boolean ?: throw ToolFailure("BAD_ARGUMENT", "«$key» must be true or false.")

    private fun text(args: JSONObject, key: String, max: Int, required: Boolean = false): String? {
        if (!args.has(key) || args.isNull(key)) { if (required) throw ToolFailure("BAD_ARGUMENT", "«$key» is required."); return null }
        val v = args.get(key) as? String ?: throw ToolFailure("BAD_ARGUMENT", "«$key» must be text.")
        if (v.length > max) throw ToolFailure("TOO_LONG", "«$key» passes $max characters.")
        return v
    }

    private fun page(list: List<Note>, args: JSONObject): JSONObject {
        val limit = if (args.has("limit")) optId(args, "limit")!!.toInt().coerceAtMost(100) else 20
        val offset = if (args.has("offset")) (args.opt("offset") as? Int)?.takeIf { it >= 0 } ?: throw ToolFailure("BAD_ARGUMENT", "«offset» must be 0 or more.") else 0
        return JSONObject().put("total", list.size).put("notes", JSONArray(list.drop(offset).take(limit).map { n ->
            JSONObject().put("id", n.id).put("title", NotesRules.displayTitle(n)).put("preview", TextEdits.plain(NotesRules.preview(n)).take(200))
                .put("folder_id", n.folderId ?: JSONObject.NULL).put("pinned", n.pinned).put("updated_at", iso(n.updatedAt))
        }))
    }

    private fun full(n: Note, folders: List<Folder>) = JSONObject().put("id", n.id).put("title", n.title).put("body", n.body)
        .put("folder_id", n.folderId ?: JSONObject.NULL).put("folder", folders.firstOrNull { it.id == n.folderId }?.name ?: "Sin categoría")
        .put("pinned", n.pinned).put("created_at", iso(n.createdAt)).put("updated_at", iso(n.updatedAt))
        .put("reminder", n.remindAt?.let(::iso) ?: JSONObject.NULL)

    private fun task(t: Task) = JSONObject().put("id", t.id).put("text", t.text).put("done", t.done)
        .put("reminder", t.remindAt?.let(::iso) ?: JSONObject.NULL).put("repeat", t.repeat.key)

    /** What notes_get adds to a note: reminder repeat and style, words, checklist progress, paper and attachments. */
    private fun details(o: JSONObject, n: Note, attachments: List<Attachment>): JSONObject {
        val progress = NotesRules.progress(n.body)
        return o.put("repeat", n.repeat.key).put("style", if (n.alarm) "alarm" else "banner")
            .put("words", NotesRules.words(n.title, n.body)).put("paper", n.paper.key).put("background", n.color)
            .put("checklist", progress?.let { JSONObject().put("done", it.first).put("total", it.second) } ?: JSONObject.NULL)
            .put("photos", attachments.count { it.kind == Attachment.Kind.PHOTO }).put("drawings", attachments.count { it.kind == Attachment.Kind.DRAWING })
            .put("recordings", attachments.count { it.kind == Attachment.Kind.AUDIO })
    }

    const val NOTE = "note"
    const val TASK = "task"

    private fun iso(millis: Long) = Instant.ofEpochMilli(millis).toString()
}
