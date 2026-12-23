package com.zirakusa.notas.mcp

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import com.zirakusa.notas.BuildConfig
import com.zirakusa.notas.data.Folder
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.NoteStore
import com.zirakusa.notas.data.SqlNoteStore
import com.zirakusa.notas.data.Task

/**
 * This app's tools for Arka (Gateway Hub), answered on the phone over Android IPC only (FAMILIA.md §3): no server, port,
 * relay or stored token. [HubLinkProvider] (module `familia` › hub) checks it is Arka, the switch and the signature.
 */
object McpMode {
    /** Called on the main thread after an AI changed notes or tasks (the screens reload, the widgets redraw). */
    var onChanged: () -> Unit = {}

    private var prefs: android.content.SharedPreferences? = null
    /** The handler's key, made fresh in memory each start: it never leaves the app (Arka is checked by `familia` › hub). */
    private val token = Token(Token.secret())

    fun load(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        val p = app.getSharedPreferences("mcp", Context.MODE_PRIVATE)
        prefs = p
        // The old Modo MCP kept a hub token, the relay key and the device id here: gone with it.
        p.edit { listOf("arka", "relay", "device", "redirect", "tokens", "enabled").forEach(::remove) }
        data = StoreData(SqlNoteStore(app), com.zirakusa.notas.AlarmReminders(app), { Handler(Looper.getMainLooper()).post { onChanged() } }) { AskNotes.post(app, it) }
    }

    private var data: NotesData? = null
    /** One handler for every IPC call, so its 120-a-minute window holds across calls (a new one each time would reset it). */
    internal val handler by lazy { McpHandler({ listOf(token) }, data!!, BuildConfig.VERSION_NAME) }

    /** One JSON-RPC request from Arka (through [HubLinkProvider]). Null before [load]. */
    fun local(body: String): String? {
        if (data == null) return null
        return kotlinx.coroutines.runBlocking {
            handler.handle("POST", "/mcp", mapOf("Authorization" to "Bearer ${token.secret}"), emptyMap(), body).body
        }
    }

}

/** The real notes for the tools: the phone's database and alarms; every change is announced through [changed]. */
class StoreData(private val store: NoteStore, private val alarms: com.zirakusa.notas.ui.ReminderScheduler? = null,
    private val changed: () -> Unit = {}, private val asker: (Confirm) -> Boolean = { false }) : NotesData {
    constructor(store: NoteStore, changed: () -> Unit) : this(store, null, changed)
    override fun notes(): List<Note> = store.notes()
    override fun folders(): List<Folder> = store.folders()
    override fun tasks(): List<Task> = store.tasks()
    override fun saveNote(note: Note) = store.save(note).also { changed() }
    override fun addFolder(name: String, byArka: Boolean) = store.addFolder(name, byArka).also { changed() }
    override fun saveTask(task: Task) = store.saveTask(task).also { changed() }
    override fun keepPrevious(version: com.zirakusa.notas.data.PreviousVersion) = store.keepPrevious(version)
    override fun previousVersion(noteId: Long) = store.previousVersion(noteId)
    override fun attachments(noteId: Long) = store.attachments(noteId)
    override fun saveFolder(folder: Folder) { store.saveFolder(folder); changed() }
    override fun reorderFolders(ids: List<Long>) { store.reorderFolders(ids); changed() }
    override fun schedule(kind: String, id: Long, at: Long?, text: String) {
        val a = alarms ?: return
        if (at == null) a.cancel(kind, id) else a.set(kind, id, at, text)
    }
    override fun lastBackup(): Pair<Long, Long>? = com.zirakusa.notas.data.BackupInfo.read(store)
    override fun ask(confirm: Confirm) = asker(confirm)

    private val made = ArrayDeque<Long>()
    /** At most [CREATE_MAX] new things every ten minutes. */
    override fun mayCreate(): Boolean = synchronized(made) {
        val at = android.os.SystemClock.elapsedRealtime()
        while (made.isNotEmpty() && at - made.first() >= PendingAsks.WINDOW_MS) made.removeFirst()
        if (made.size >= CREATE_MAX) false else made.add(at)
    }

    companion object { const val CREATE_MAX = 40 }
}
