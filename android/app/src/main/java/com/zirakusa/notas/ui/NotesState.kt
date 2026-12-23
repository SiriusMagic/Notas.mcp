package com.zirakusa.notas.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.Backup
import com.zirakusa.notas.data.Blocks
import com.zirakusa.notas.data.Folder
import com.zirakusa.notas.data.Layout
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.NoteSort
import com.zirakusa.notas.data.NoteStore
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.data.Paper
import com.zirakusa.notas.data.Repeat
import com.zirakusa.notas.data.SearchHistory
import com.zirakusa.notas.data.Section
import com.zirakusa.notas.data.TextEdits
import java.io.File
import com.zirakusa.notas.ui.theme.Accent
import com.zirakusa.notas.ui.theme.ThemeMode

enum class Tab { NOTES, TASKS }

/** Main list, Ajustes, «Añadir widget», «Administrar» carpetas and «Copias locales». */
enum class Page { MAIN, SETTINGS, WIDGETS, FOLDERS, BACKUP }

/** Single owner of what the app shows. Screens only paint it and call these functions. */
/** What the phone does with reminders (AlarmManager in the app, nothing in tests). */
interface ReminderScheduler {
    fun set(kind: String, id: Long, at: Long, text: String) = Unit
    fun cancel(kind: String, id: Long) = Unit
}

class NotesState(
    private val store: NoteStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val reminders: ReminderScheduler = object : ReminderScheduler {},
    /** After any saved change (the home-screen widgets redraw). */
    private val onChange: () -> Unit = {},
) {
    /** Main list, Ajustes, Modo MCP or «Añadir widget». */
    var page by mutableStateOf(Page.MAIN)
    var notes by mutableStateOf(emptyList<Note>()); private set
    var folders by mutableStateOf(emptyList<Folder>()); private set
    var section by mutableStateOf<Section>(Section.All); private set
    /** «Bloqueado» was opened with the phone's lock; closes again when the app goes to the background. */
    var unlocked by mutableStateOf(false); private set
    /** Notes chosen with a long press; not empty = selection mode. */
    var selected by mutableStateOf(emptySet<Long>()); private set
    var query by mutableStateOf("")
    var tab by mutableStateOf(Tab.NOTES)
    var layout by mutableStateOf(store.setting(LAYOUT)?.let { runCatching { Layout.valueOf(it) }.getOrNull() } ?: Layout.GRID)
        private set
    var editing by mutableStateOf<Editing?>(null); private set
    /** Ajustes › Tema and Color de acento: the whole app, apart from each note's «Fondo». */
    var themeMode by mutableStateOf(store.setting(THEME)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK)
        private set
    var accent by mutableStateOf(store.setting(ACCENT)?.let { runCatching { Accent.valueOf(it) }.getOrNull() } ?: Accent.AMARILLO)
        private set

    /** «Ordenar»: last edit, creation or reminder time. */
    var sort by mutableStateOf(NoteSort.of(store.setting(SORT)) ?: NoteSort.EDITED); private set
    /** «Historial de búsqueda»: only on this phone. */
    var history by mutableStateOf(SearchHistory.decode(store.setting(HISTORY))); private set
    /** Ajustes › «Tarjetas de colores» (off: the cards follow the theme or the note's background). */
    var cardColors by mutableStateOf(store.setting(CARD_COLORS) == "1"); private set
    /** Ajustes › «Marca de agua al compartir» (PDF and picture). */
    var watermark by mutableStateOf(store.setting(WATERMARK) == "1"); private set
    /** Ajustes › «Resumen semanal» (off by default). */
    var weekly by mutableStateOf(store.setting(WEEKLY) == "1"); private set

    fun changeSort(next: NoteSort) { sort = next; store.putSetting(SORT, next.key) }
    fun remember(query: String) { history = SearchHistory.add(history, query); store.putSetting(HISTORY, SearchHistory.encode(history)) }
    fun clearHistory() { history = emptyList(); store.putSetting(HISTORY, "") }
    fun changeCardColors(on: Boolean) { cardColors = on; store.putSetting(CARD_COLORS, if (on) "1" else "0") }
    fun changeWatermark(on: Boolean) { watermark = on; store.putSetting(WATERMARK, if (on) "1" else "0") }
    fun changeWeekly(on: Boolean) {
        weekly = on; store.putSetting(WEEKLY, if (on) "1" else "0")
        if (on) reminders.set(SUMMARY, 1, com.zirakusa.notas.data.Weekly.next(clock()), "") else reminders.cancel(SUMMARY, 1)
    }

    fun changeTheme(mode: ThemeMode) { themeMode = mode; store.putSetting(THEME, mode.name) }
    fun changeAccent(next: Accent) { accent = next; store.putSetting(ACCENT, next.name) }

    /** Which notes have photos, drawings or recordings (small icons on the cards). */
    var kinds by mutableStateOf(emptyMap<Long, Set<Attachment.Kind>>()); private set

    init {
        // Notes that stayed 30 days in the trash are removed when the app opens.
        val now = clock()
        store.notes().filter { NotesRules.expired(it, now) }.map { it.id }.takeIf { it.isNotEmpty() }?.let(store::deleteForever)
        reload()
    }

    val visible get() = NotesRules.visible(notes, section, query, sort)
    val selecting get() = selected.isNotEmpty()

    /** Shows [next]. «Bloqueado» only after [unlock] (the phone's lock said yes). Returns false when it is still locked. */
    fun pick(next: Section): Boolean {
        if (next == Section.Locked && !unlocked) return false
        section = next; selected = emptySet(); query = ""
        return true
    }

    fun unlock() { unlocked = true; pick(Section.Locked) }

    /** The app went to the background: keeps what is written and locks «Bloqueado» again. */
    fun lockAgain() {
        saveOpen()
        if (!unlocked) return
        unlocked = false
        if (editing?.note?.locked == true) closeEditor()
        if (section == Section.Locked) pick(Section.All)
    }

    fun toggleSelect(note: Note) { selected = if (note.id in selected) selected - note.id else selected + note.id }
    fun selectAll() { selected = if (selected.size == visible.size) emptySet() else visible.map { it.id }.toSet() }
    fun clearSelection() { selected = emptySet() }

    /** Pins the chosen notes, or unpins them when all of them are pinned already. */
    fun pinSelected() { val pin = !chosen().all { it.pinned }; changeSelected { it.copy(pinned = pin) } }
    /** Sends the chosen notes to «Bloqueado», or takes them out when looking at «Bloqueado». */
    fun lockSelected() { val lock = section != Section.Locked; changeSelected { it.copy(locked = lock) } }
    fun moveSelected(folderId: Long?) = changeSelected { it.copy(folderId = folderId, locked = false) }
    fun trashSelected() { val now = clock(); chosen().forEach { reminders.cancel(NOTE, it.id) }; changeSelected { it.copy(deletedAt = now, remindAt = null) } }
    fun restoreSelected() = changeSelected { it.copy(deletedAt = null) }
    fun deleteSelectedForever() { store.deleteForever(selected); selected = emptySet(); reload() }

    private fun chosen() = notes.filter { it.id in selected }
    private fun changeSelected(change: (Note) -> Note) { chosen().forEach { store.save(change(it)) }; selected = emptySet(); reload() }
    fun count(s: Section) = NotesRules.count(notes, s)

    fun sectionTitle(fixed: (Section) -> String): String =
        (section as? Section.InFolder)?.let { s -> folders.firstOrNull { it.id == s.id }?.name } ?: fixed(section)

    fun changeLayout(next: Layout) { layout = next; store.putSetting(LAYOUT, next.name) }

    fun newNote() {
        val folder = (section as? Section.InFolder)?.id
        open(Note(folderId = folder, locked = section == Section.Locked))
    }

    /** A new note that starts with [text] (text chosen in another app, a template, an imported file). */
    /** First start: a short note that shows what Notas can do (only when there are no notes). */
    /** «Bienvenida»: the introduction pages, shown on the first start until «Empezar» or «Saltar». */
    var intro by mutableStateOf(false)

    fun welcome(title: String, body: String) {
        val now = clock()
        store.save(Note(title = title, body = body, createdAt = now, updatedAt = now)); reload()
    }

    fun newNoteWith(title: String, text: String) {
        page = Page.MAIN; tab = Tab.NOTES
        if (section == Section.Trash) pick(Section.All)
        newNote()
        editing?.change(Draft(title.replace("\n", " ").take(200), text.take(100_000)))
    }

    /**
     * ✦ on the list: the editor opens with «Generar» already open; [AiText.Action.EXPAND] runs at once on a new note
     * that holds only the person's idea. The editor takes it once ([takeAiOnOpen]).
     */
    var aiOnOpen by mutableStateOf<AiOpen?>(null); private set
    data class AiOpen(val action: com.zirakusa.notas.data.AiText.Action?)

    fun openWithAi(note: Note) { open(note); aiOnOpen = AiOpen(null) }

    /** A new note with [idea] as its text, which Arka writes out at once (the idea stays until «Aceptar»). */
    fun writeWithAi(idea: String) {
        val text = idea.trim().takeIf { it.isNotEmpty() } ?: return
        newNote()
        editing?.change(Draft("", text))
        aiOnOpen = AiOpen(com.zirakusa.notas.data.AiText.Action.EXPAND)
    }

    fun takeAiOnOpen(): AiOpen? = aiOnOpen.also { aiOnOpen = null }

    /** «Nota de imagen» / «Nota de voz» (the + menu, the voice widget): what the new note starts with. */
    enum class Start { PICK_PHOTO, TAKE_PHOTO, RECORD }
    var startOnOpen by mutableStateOf<Start?>(null); private set
    fun newNoteStarting(start: Start) {
        page = Page.MAIN; tab = Tab.NOTES
        if (section == Section.Trash || (section == Section.Locked && !unlocked)) pick(Section.All)
        newNote(); startOnOpen = start
    }
    fun takeStart(): Start? = startOnOpen.also { startOnOpen = null }

    fun open(note: Note) {
        if (query.isNotBlank()) remember(query)
        editing = Editing(note, UndoHistory(Draft(note.title, note.body)), if (note.id == 0L) emptyList() else store.attachments(note.id))
        previous = if (note.id == 0L) null else store.previousVersion(note.id)
    }

    /** ⋮ › «Versión anterior»: the title and text an AI replaced through MCP, kept on the phone. */
    var previous by mutableStateOf<com.zirakusa.notas.data.PreviousVersion?>(null); private set

    /** Brings the previous version back (one undo step) and keeps what was there as the new previous one: nothing is lost. */
    fun restorePrevious() {
        val e = editing ?: return
        val p = previous ?: return
        if (e.readOnly || e.note.id == 0L) return
        val swap = com.zirakusa.notas.data.PreviousVersion(e.note.id, e.draft.title, e.draft.body, clock())
        e.change(Draft(p.title, p.body))
        store.keepPrevious(swap); previous = swap
        e.note = persist(e)
    }

    /** Opens the note with [id] (a home-screen shortcut or a reminder). False when it does not exist or is locked. */
    fun openById(id: Long): Boolean {
        val note = notes.firstOrNull { it.id == id && it.deletedAt == null } ?: return false
        if (note.locked && !unlocked) return false
        open(note); return true
    }

    /** Leaves the editor: keeps the note if it changed, and drops a new one left empty. */
    fun closeEditor() {
        val e = editing ?: return
        editing = null
        if (e.readOnly) return
        if (isEmpty(e)) {
            if (e.note.id != 0L) { reminders.cancel(NOTE, e.note.id); store.deleteForever(listOf(e.note.id)) }
            reload()
        } else persist(e)
    }

    /**
     * Another app or a widget asks for something (text to keep, the voice panel, a link): the open note is kept as it is
     * written. A note the person emptied is never deleted here (it keeps its last saved text); a new empty one is dropped.
     */
    fun closeForIntent() {
        val e = editing ?: return
        editing = null
        if (e.readOnly || isEmpty(e)) { reload(); return }
        persist(e)
    }

    /** Keeps what is written without leaving the editor (✓, or the app goes to the background). */
    fun saveOpen() {
        val e = editing ?: return
        if (e.readOnly || isEmpty(e)) return
        e.note = persist(e)
    }

    private fun isEmpty(e: Editing) = NotesRules.isEmpty(e.draft.title, e.draft.body) && e.attachments.isEmpty()

    private fun persist(e: Editing): Note {
        val (title, body) = e.draft
        if (title == e.note.title && body == e.note.body && e.note.id != 0L) return e.note
        val now = clock()
        val note = e.note.copy(title = title, body = body, updatedAt = now, createdAt = e.note.createdAt.takeIf { it > 0 } ?: now)
        val saved = note.copy(id = store.save(note))
        reload()
        return saved
    }

    /** Changes the open note's settings (pin, lock, background, reminder, folder) and keeps them at once. */
    fun changeOpen(change: (Note) -> Note) {
        val e = editing ?: return
        if (e.readOnly) return
        val next = change(e.note)
        e.note = if (next.id != 0L) { store.save(next); reload(); next } else next
        if (next.remindAt != null && next.id != 0L) reminders.set(NOTE, next.id, next.remindAt, NotesRules.displayTitle(next.copy(title = e.draft.title, body = e.draft.body)))
        else if (next.id != 0L) reminders.cancel(NOTE, next.id)
    }

    /**
     * «Recordatorio»: [at] null removes it; [repeat] and [alarm] (style alarm instead of banner) go with it. A new note
     * is saved first so the reminder can open it.
     */
    fun remindOpen(at: Long?, repeat: Repeat = Repeat.ONCE, alarm: Boolean = false) {
        val e = editing ?: return
        if (e.note.id == 0L) e.note = persist(e)
        changeOpen { it.copy(remindAt = at, repeat = if (at == null) Repeat.ONCE else repeat, alarm = at != null && alarm) }
    }

    /** «Papel»: lines, grid or dots behind the text. */
    fun paperOpen(paper: Paper) = changeOpen { it.copy(paper = paper) }

    /** «Fondo propio»: [file] (already in the attachments folder, or null to take it away), its blur and see-through. */
    fun backdropOpen(file: String?, blur: Int, fade: Int) {
        val e = editing ?: return
        if (e.note.id == 0L) e.note = persist(e)
        val old = e.note.backdrop
        changeOpen { it.copy(backdrop = file, backdropBlur = blur.coerceIn(0, 100), backdropFade = fade.coerceIn(0, 100)) }
        if (old != null && old != file) File(store.attachmentDir, old).delete()
    }

    /**
     * Keeps a photo, drawing or recording (already in [NoteStore.attachmentDir]) with the open note, saving a new note
     * first, and puts its mark at the cursor so it shows there in the text.
     */
    fun attach(kind: Attachment.Kind, file: String, durationMs: Long = 0) {
        val e = editing ?: return
        if (e.readOnly) return
        if (e.note.id == 0L) e.note = persist(e)
        store.addAttachment(Attachment(noteId = e.note.id, kind = kind, file = file, createdAt = clock(), durationMs = durationMs))
        e.attachments = store.attachments(e.note.id)
        e.tool { TextEdits.insertLine(it, if (kind == Attachment.Kind.AUDIO) Blocks.audioMark(file) else Blocks.imageMark(file)) }
        saveOpen()
    }

    /** Deletes an attachment (after the person confirmed) and its mark in the text. */
    fun detach(a: Attachment) {
        val e = editing ?: return
        store.deleteAttachment(a.id)
        e.attachments = store.attachments(e.note.id)
        val without = Blocks.removeMark(e.draft.body, a.file)
        if (without != e.draft.body) e.change(e.draft.copy(body = without))
        saveOpen()
    }

    /** «Recortar» or a doodle on a photo: the attachment now shows [file] (the old file is removed). */
    fun replaceAttachmentFile(a: Attachment, file: String) {
        val e = editing ?: return
        store.addAttachment(a.copy(id = 0, file = file))
        store.deleteAttachment(a.id)
        e.attachments = store.attachments(e.note.id)
        e.change(e.draft.copy(body = Backup.renameMarks(e.draft.body, mapOf(a.file to file))))
        saveOpen()
    }

    val attachmentDir get() = store.attachmentDir

    /** Sends the open note to «Recientemente eliminados» (kept 30 days). */
    fun trashOpen() {
        val e = editing ?: return
        editing = null
        val (title, body) = e.draft
        if (e.note.id != 0L) {
            reminders.cancel(NOTE, e.note.id)
            store.save(e.note.copy(title = title, body = body, updatedAt = clock(), deletedAt = clock(), remindAt = null))
        }
        reload()
    }

    fun restore(note: Note) { store.save(note.copy(deletedAt = null)); editing = null; reload() }

    fun deleteForever(note: Note) { store.deleteForever(listOf(note.id)); editing = null; reload() }

    fun emptyTrash() { store.deleteForever(notes.filter { it.deletedAt != null }.map { it.id }); reload() }

    /** Moves the open note to [folderId] (null = «Sin categoría»). */
    fun moveOpen(folderId: Long?) = changeOpen { it.copy(folderId = folderId, locked = false) }

    /** Reminders still to come, to set again after the phone restarts. */
    fun upcomingReminders(): List<Note> = store.notes().filter { it.deletedAt == null && (it.remindAt ?: 0) > clock() }

    fun addFolder(name: String) {
        val clean = name.trim().take(60)
        if (clean.isEmpty()) return
        val id = store.addFolder(clean)
        reload()
        pick(Section.InFolder(id))
    }

    fun deleteFolder(id: Long) {
        store.deleteFolder(id)
        if (section == Section.InFolder(id)) pick(Section.All)
        reload()
    }

    fun renameFolder(id: Long, name: String) {
        val clean = name.trim().take(60)
        val f = folders.firstOrNull { it.id == id } ?: return
        if (clean.isEmpty() || NotesRules.folderName(clean, folders.filter { it.id != id }.map { it.name }) != null) return
        store.saveFolder(f.copy(name = clean)); reload()
    }

    /** «Portada»: a colour ([cover]) or a picture ([file], already in the attachments folder). */
    fun coverFolder(id: Long, cover: Int, file: String? = null) {
        val f = folders.firstOrNull { it.id == id } ?: return
        store.saveFolder(f.copy(cover = cover, coverFile = file)); reload()
    }

    /** Moves a folder one place up (−1) or down (+1) in the drawer. */
    fun moveFolder(id: Long, by: Int) {
        val ids = folders.map { it.id }.toMutableList()
        val i = ids.indexOf(id)
        val j = i + by
        if (i < 0 || j !in ids.indices) return
        ids.add(j, ids.removeAt(i))
        store.reorderFolders(ids); reload()
    }

    /** What a backup would hold now ([withLocked]: the phone's lock said yes). */
    fun backupContent(withLocked: Boolean, version: String) =
        Backup.collect(store.notes(), store.folders(), store.tasks(), store.allAttachments(), withLocked, clock(), version)

    fun backupMade(bytes: Long) { com.zirakusa.notas.data.BackupInfo.write(store, clock(), bytes); lastBackup = com.zirakusa.notas.data.BackupInfo.read(store) }
    var lastBackup by mutableStateOf(com.zirakusa.notas.data.BackupInfo.read(store)); private set

    /** A backup file that was opened and is waiting for «Restaurar» (whole, a folder or some notes). */
    var restoring by mutableStateOf<Backup.Content?>(null)

    /** «Importar archivos»: a text or Markdown file becomes a new note ([name] without its extension is the title). */
    fun importText(name: String, text: String): Long? {
        val body = text.replace("\r\n", "\n").take(100_000)
        val title = name.substringBeforeLast('.').trim().take(200)
        if (NotesRules.isEmpty(title, body)) return null
        val now = clock()
        val id = store.save(Note(title = title, body = body, folderId = (section as? Section.InFolder)?.id, createdAt = now, updatedAt = now))
        reload(); return id
    }

    /** What restoring [selection] of [content] would add. */
    fun restorePlan(content: Backup.Content, selection: Backup.Selection) =
        Backup.plan(content, selection, store.notes(), store.folders(), clock(), store.tasks())

    /**
     * Adds what [plan] holds. [files] are the backup's files already copied into the attachments folder (old name → new
     * name); a file that is missing is left out. Returns how many notes were added.
     */
    fun restore(plan: Backup.Plan, files: Map<String, String>): Int {
        plan.newFolders.forEach { f -> val id = store.addFolder(f.name); store.saveFolder(f.copy(id = id, position = store.folders().first { it.id == id }.position,
            coverFile = f.coverFile?.let(files::get))) }
        val byName = store.folders().associateBy { NotesRules.fold(it.name.trim()) }
        plan.notes.forEach { r ->
            val folderId = r.folderName?.let { byName[NotesRules.fold(it.trim())]?.id }
            val note = r.note.copy(folderId = folderId, body = Backup.renameMarks(r.note.body, files), backdrop = r.note.backdrop?.let(files::get))
            val id = store.save(note)
            r.attachments.forEach { a -> files[a.file]?.let { store.addAttachment(a.copy(id = 0, noteId = id, file = it)) } }
            note.remindAt?.let { reminders.set(NOTE, id, it, NotesRules.displayTitle(note)) }
        }
        plan.tasks.forEach { t -> val id = store.saveTask(t.copy(id = 0)); t.remindAt?.takeIf { !t.done }?.let { reminders.set(TasksState.TASK, id, it, t.text) } }
        reload()
        return plan.notes.size
    }

    private fun reload() { notes = store.notes(); folders = store.folders(); kinds = readKinds(); onChange() }

    /** What an AI asked, to read and decide. */
    val asks = AskDesk(this, object : com.zirakusa.notas.mcp.NotesData by com.zirakusa.notas.mcp.StoreData(store, reminders) { override fun now() = clock() })
    /** Ajustes opens on «Conexión IPC con Gateway Hub» (from the notification Arka's request leaves). */
    var openHub by mutableStateOf(false)
    /** A voice note is being recorded: nothing from outside may close it (it would be lost). */
    var recording by mutableStateOf(false)
    /** Text another app sent to keep as a note: only a tap here does it. */
    var offered by mutableStateOf<String?>(null)

    /** The person accepted a question: everything is read again, also the note they have open ([id]). */
    internal fun changedByAsk(id: Long?) {
        reload()
        val e = editing ?: return
        if (id == null || e.note.id != id) return
        editing = null
        notes.firstOrNull { it.id == id && it.deletedAt == null }?.let(::open)
    }

    /** Reads everything again (an AI changed the notes through MCP). */
    fun refresh() { notes = store.notes(); folders = store.folders(); kinds = readKinds() }

    private fun readKinds() = store.allAttachments().groupBy { it.noteId }.mapValues { (_, list) -> list.map { it.kind }.toSet() }

    companion object {
        private const val LAYOUT = "layout"
        private const val THEME = "theme"
        private const val ACCENT = "accent"
        private const val SORT = "sort"
        private const val HISTORY = "search_history"
        private const val CARD_COLORS = "card_colors"
        private const val WATERMARK = "watermark"
        private const val WEEKLY = "weekly"
        const val NOTE = "note"
        const val SUMMARY = "summary"
    }
}
