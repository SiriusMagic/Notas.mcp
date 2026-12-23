package com.zirakusa.notas.mcp

import com.zirakusa.notas.data.Folder
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.PreviousVersion
import com.zirakusa.notas.data.Task

/**
 * What a question of an AI would do to the notes as they are now, read whole when the person opens it: the note, the task
 * or the folders before and after. [append]: the text it adds at the end, if any;
 * [replaces]: the title or the text is replaced, not only added to. Two of them are equal only if nothing
 * changed in between, so what runs is what was on the screen. Dates of the change are put when it runs.
 */
data class Change(
    val tool: String, val note: Note? = null, val noteAfter: Note? = null, val append: String? = null, val replaces: Boolean = false,
    val attachments: Int = 0,
    val task: Task? = null, val taskAfter: Task? = null, val folders: List<Folder> = emptyList(), val foldersAfter: List<Folder> = emptyList(),
) {
    /** After the person accepted it in Notas. */
    fun run(data: NotesData) {
        val now = data.now()
        when (tool) {
            "notes_update" -> {
                val n = note!!; val next = noteAfter!!.copy(updatedAt = now)
                // Replacing (not only appending) keeps what was there, so the person can bring it back on the phone. If the AI
                // already replaced it and the person has not edited since, the version from before the first replace stays.
                val prev = data.previousVersion(n.id)
                val aiWasLast = prev != null && prev.aiAt == n.updatedAt
                if (replaces && !aiWasLast) data.keepPrevious(PreviousVersion(n.id, n.title, n.body, now, now))
                else if (aiWasLast) data.keepPrevious(prev.copy(aiAt = now))
                data.saveNote(next)
            }
            "notes_move" -> {
                // Still the AI's change: a kept version stays the person's.
                data.previousVersion(note!!.id)?.takeIf { it.aiAt == note.updatedAt }?.let { data.keepPrevious(it.copy(aiAt = now)) }
                data.saveNote(noteAfter!!.copy(updatedAt = now))
            }
            "notes_delete" -> {
                data.saveNote(note!!.copy(deletedAt = now, remindAt = null))
                data.schedule(NotesTools.NOTE, note.id, null, NotesRules.displayTitle(note))
            }
            "notes_set_reminder" -> { data.saveNote(noteAfter!!); data.schedule(NotesTools.NOTE, noteAfter.id, noteAfter.remindAt, NotesRules.displayTitle(noteAfter)) }
            "notes_pin", "notes_set_style" -> data.saveNote(noteAfter!!)
            "tasks_complete" -> {
                val t = taskAfter!!
                data.saveTask(t.copy(updatedAt = now)); data.schedule(NotesTools.TASK, t.id, t.remindAt?.takeIf { !t.done && it > now }, t.text)
            }
            "tasks_delete" -> { data.trashTask(task!!); data.schedule(NotesTools.TASK, task.id, null, task.text) }
            "tasks_set_reminder" -> taskAfter!!.let { t -> data.saveTask(t); data.schedule(NotesTools.TASK, t.id, t.remindAt.takeIf { !t.done }, t.text) }
            "folders_rename", "folders_set_cover" -> data.saveFolder(foldersAfter.single())
            "folders_reorder" -> data.reorderFolders(foldersAfter.map { it.id })
            else -> throw ToolFailure("UNKNOWN_TOOL", "No tool called «$tool».")
        }
    }
}
