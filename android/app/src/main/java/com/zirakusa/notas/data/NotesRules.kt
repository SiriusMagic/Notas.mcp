package com.zirakusa.notas.data

import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Pure rules of the notes (no Android): which notes a section shows, search, titles, dates and the trash. */
object NotesRules {
    /** Notes stay this long in «Recientemente eliminados» before they are removed for good. */
    const val TRASH_DAYS = 30L
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun inSection(note: Note, section: Section): Boolean = when (section) {
        Section.Trash -> note.deletedAt != null
        Section.Locked -> note.deletedAt == null && note.locked
        Section.All -> note.deletedAt == null && !note.locked
        Section.Uncategorized -> note.deletedAt == null && !note.locked && note.folderId == null
        is Section.InFolder -> note.deletedAt == null && !note.locked && note.folderId == section.id
    }

    /**
     * The notes of [section] that match [query]: pinned first, then by [sort] — newest edit (default), newest created,
     * or the nearest reminder first (notes without one after them, newest edit first). The trash: last deleted first.
     */
    fun visible(notes: List<Note>, section: Section, query: String = "", sort: NoteSort = NoteSort.EDITED): List<Note> =
        notes.filter { inSection(it, section) && matches(it.title + " " + TextEdits.stripStyles(it.body), query) }.sortedWith(
            if (section == Section.Trash) compareByDescending { it.deletedAt ?: 0 }
            else when (sort) {
                NoteSort.EDITED -> compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt }
                NoteSort.CREATED -> compareByDescending<Note> { it.pinned }.thenByDescending { it.createdAt }
                NoteSort.REMINDER -> compareByDescending<Note> { it.pinned }.thenBy { it.remindAt == null }.thenBy { it.remindAt ?: 0 }
                    .thenByDescending { it.updatedAt }
            }
        )

    /**
     * Tasks that match [query]: pending first, then the done ones (last done first). Pending ones newest first, or with
     * [TaskSort.REMINDER] the nearest reminder first (those without one after them).
     */
    fun visibleTasks(tasks: List<Task>, query: String = "", sort: TaskSort = TaskSort.RECENT): List<Task> =
        tasks.filter { matches(it.text, query) }.sortedWith(when (sort) {
            TaskSort.RECENT -> compareBy<Task> { it.done }.thenByDescending { if (it.done) it.updatedAt else it.createdAt }
            TaskSort.REMINDER -> compareBy<Task> { it.done }.thenBy { it.done || it.remindAt == null }.thenBy { if (it.done) 0 else it.remindAt ?: 0 }
                .thenByDescending { if (it.done) it.updatedAt else it.createdAt }
        })

    /** «Tareas» sections: Vencidas, Hoy, Más tarde, Sin fecha, Completadas (a task's reminder decides where it goes). */
    enum class TaskSection { OVERDUE, TODAY, LATER, NO_DATE, DONE }

    fun taskSection(t: Task, now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): TaskSection {
        if (t.done) return TaskSection.DONE
        val at = t.remindAt ?: return TaskSection.NO_DATE
        if (at < now) return TaskSection.OVERDUE
        val day = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        return if (day == java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()) TaskSection.TODAY else TaskSection.LATER
    }

    /** [tasks] (already sorted) split into their sections, in order, leaving out the empty ones. */
    fun taskSections(tasks: List<Task>, now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): List<Pair<TaskSection, List<Task>>> =
        tasks.groupBy { taskSection(it, now, zone) }.toList().sortedBy { it.first.ordinal }

    /** A task in the trash for 30 days is removed. */
    fun taskExpired(t: Task, now: Long) = t.deletedAt?.let { now - it >= TRASH_DAYS * DAY_MS } ?: false

    /** Headers of the list: fixed ones, then «Reciente» (today), «Últimos 7 días», «Últimos 30 días» and one per month. */
    sealed interface Group {
        data object Pinned : Group
        data object Recent : Group
        data object Week : Group
        data object Month : Group
        data class InMonth(val year: Int, val month: Int) : Group
    }

    /** The group of [note] by its date (edit or creation, as the list is sorted). */
    fun groupOf(note: Note, now: Long, sort: NoteSort, zone: ZoneId = ZoneId.systemDefault()): Group {
        if (note.pinned) return Group.Pinned
        val at = if (sort == NoteSort.CREATED) note.createdAt else note.updatedAt
        val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val days = java.time.temporal.ChronoUnit.DAYS.between(day, today)
        return when {
            days <= 0 -> Group.Recent
            days < 7 -> Group.Week
            days < 30 -> Group.Month
            else -> Group.InMonth(day.year, day.monthValue)
        }
    }

    /** The sorted notes cut into groups (in order); with the reminder sort or in the trash there are no groups. */
    fun grouped(notes: List<Note>, now: Long, sort: NoteSort, zone: ZoneId = ZoneId.systemDefault()): List<Pair<Group?, List<Note>>> {
        if (sort == NoteSort.REMINDER || notes.isEmpty()) return listOf(null to notes)
        val out = mutableListOf<Pair<Group?, MutableList<Note>>>()
        notes.forEach { n ->
            val g = groupOf(n, now, sort, zone)
            if (out.lastOrNull()?.first == g) out.last().second.add(n) else out.add(g to mutableListOf(n))
        }
        return out
    }

    /** «N palabras»: words of the title and the text without marks (a word has at least one letter or digit). */
    fun words(title: String, body: String): Int =
        TextEdits.plain("$title\n$body").split(Regex("\\s+")).count { w -> w.any { it.isLetterOrDigit() } }

    /** Ticked and total boxes of the note's checklist, for «2/5» on its card; null without boxes. */
    fun progress(body: String): Pair<Int, Int>? {
        val marks = body.lines().map { TextEdits.markOf(it) }
        val total = marks.count { it == TextEdits.UNCHECKED || it == TextEdits.CHECKED }
        return if (total == 0) null else marks.count { it == TextEdits.CHECKED } to total
    }

    /** Every word of [query] is in [text], ignoring case and accents. */
    fun matches(text: String, query: String): Boolean {
        val folded = fold(text)
        return fold(query).split(' ').filter { it.isNotBlank() }.all { it in folded }
    }

    fun count(notes: List<Note>, section: Section) = notes.count { inSection(it, section) }

    /** Title shown on the card: the title, or else the first line of the text (like the phone's notes). */
    fun displayTitle(note: Note): String =
        note.title.trim().ifEmpty { note.body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty() }

    /** The text under the title on the card, without blank lines. */
    fun preview(note: Note): String = note.body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

    /** A note with neither title nor text is not kept. */
    fun isEmpty(title: String, body: String) = title.isBlank() && body.isBlank()

    fun expired(note: Note, now: Long) = note.deletedAt != null && now - note.deletedAt >= TRASH_DAYS * DAY_MS

    /** Days left before a note in the trash is removed (at least 0). */
    fun daysLeft(note: Note, now: Long): Long =
        note.deletedAt?.let { maxOf(0, TRASH_DAYS - (now - it) / DAY_MS) } ?: TRASH_DAYS

    /** «14:05» today, «11/18» this year, «2025/11/18» before. */
    fun shortDate(millis: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val date = Instant.ofEpochMilli(millis).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone)
        val pattern = when {
            date.toLocalDate() == today.toLocalDate() -> "HH:mm"
            date.year == today.year -> "MM/dd"
            else -> "yyyy/MM/dd"
        }
        return date.format(DateTimeFormatter.ofPattern(pattern))
    }

    /** Why a new folder can't be called [typed], said under the box: empty, or the same as one of [existing] (case and accents ignored). */
    enum class FolderName { EMPTY, REPEATED }

    fun folderName(typed: String, existing: List<String>): FolderName? {
        val name = typed.trim()
        if (name.isEmpty()) return FolderName.EMPTY
        return FolderName.REPEATED.takeIf { existing.any { fold(it.trim()) == fold(name) } }
    }

    /** Lower case and without accents, so «cafe» finds «Café» and «guayaquil» finds «Guayaquil». */
    fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}
