package com.zirakusa.notas.data

/** One note. [deletedAt] set = it is in «Eliminadas recientemente»; [locked] = only shown in «Bloqueadas». */
data class Note(
    val id: Long = 0,
    val title: String = "",
    val body: String = "",
    val folderId: Long? = null,
    val locked: Boolean = false,
    val pinned: Boolean = false,
    /** «Fondo»: index in Skins (0 = follows the app's theme). */
    val color: Int = 0,
    /** «Recordatorio»: when the phone notifies about this note, or null. */
    val remindAt: Long? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
    /** «Repetir» of the reminder. */
    val repeat: Repeat = Repeat.ONCE,
    /** «Estilo»: false = banner (notification), true = alarm (full screen, sound and vibration). */
    val alarm: Boolean = false,
    /** «Papel»: lines, grid or dots drawn behind the text, over any background. */
    val paper: Paper = Paper.NONE,
    /** «Fondo propio»: a picture in the attachments folder, with its blur and see-through (0–100). */
    val backdrop: String? = null,
    val backdropBlur: Int = 0,
    val backdropFade: Int = 0,
    /** Arka created it (it says so on the phone), whoever wrote in it later. */
    val byArka: Boolean = false,
)

/** A folder made by the person: [position] in the drawer, a [cover] colour (index in Covers) or a picture [coverFile]. */
data class Folder(val id: Long = 0, val name: String, val position: Int = 0, val cover: Int = 0, val coverFile: String? = null, val byArka: Boolean = false)

/** One line of «Tareas». [deletedAt] set = in the tasks' «Eliminadas recientemente» (30 days, can be restored). */
data class Task(
    val id: Long = 0, val text: String, val done: Boolean = false, val createdAt: Long = 0, val updatedAt: Long = 0,
    val remindAt: Long? = null, val repeat: Repeat = Repeat.ONCE, val deletedAt: Long? = null, val byArka: Boolean = false,
)

/**
 * «Versión anterior»: a note's title and text just before an AI replaced them through MCP ([savedAt]), to restore on the
 * phone. [aiAt] is the note's `updatedAt` after the AI's last change: while it still matches, the person has not edited
 * since, so a second AI replace keeps this version (the person's text) instead of overwriting it.
 */
data class PreviousVersion(val noteId: Long, val title: String, val body: String, val savedAt: Long, val aiAt: Long = 0)

/**
 * A photo (camera or gallery), a drawing or a voice recording kept with a note, as a file in the app's private folder.
 * New ones also leave a mark in the text (see [Blocks]) so they show where they were added.
 */
data class Attachment(val id: Long = 0, val noteId: Long, val kind: Kind, val file: String, val createdAt: Long = 0, val durationMs: Long = 0) {
    enum class Kind { PHOTO, DRAWING, AUDIO }
}

/** What the list shows: the fixed folders of the drawer or one folder made by the user. */
sealed interface Section {
    data object All : Section
    data object Uncategorized : Section
    data object Locked : Section
    data object Trash : Section
    data class InFolder(val id: Long) : Section
}

/** «Vista de lista», «Vista de tarjeta» and «Vista en cuadrícula». */
enum class Layout { LIST, CARD, GRID }

/** «Repetir»: once, every day, Monday to Friday, every week, every two weeks, every month, every year. */
enum class Repeat(val key: String) {
    ONCE("once"), DAILY("daily"), WEEKDAYS("weekdays"), WEEKLY("weekly"), BIWEEKLY("biweekly"), MONTHLY("monthly"), YEARLY("yearly");
    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key || it.name == key } }
}

/** «Papel» behind the text. */
enum class Paper(val key: String) {
    NONE("none"), LINES("lines"), GRID("grid"), DOTS("dots");
    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key || it.name == key } }
}

/** «Ordenar» the notes: last edit (default), creation or reminder time. */
enum class NoteSort(val key: String) {
    EDITED("edited"), CREATED("created"), REMINDER("reminder");
    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key || it.name == key } }
}

/** «Ordenar» the tasks: newest first (default) or by reminder time. */
enum class TaskSort(val key: String) {
    RECENT("recent"), REMINDER("reminder");
    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key || it.name == key } }
}
