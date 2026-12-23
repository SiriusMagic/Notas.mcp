package com.zirakusa.notas

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import com.zirakusa.notas.ui.theme.NotesColors
import com.zirakusa.notas.ui.theme.Skins
import androidx.core.net.toUri
import com.zirakusa.familia.hub.HubAsk
import com.zirakusa.familia.hub.HubIpc
import com.zirakusa.notas.mcp.AskNotes
import com.zirakusa.notas.mcp.McpMode
import com.zirakusa.notas.ui.AppActions
import com.zirakusa.notas.ui.Page
import com.zirakusa.notas.ui.screens.WidgetKind
import com.zirakusa.notas.widget.NoteSmallWidget
import com.zirakusa.notas.widget.NoteWidget
import com.zirakusa.notas.widget.NotesListWidget
import com.zirakusa.notas.widget.TasksWidget
import com.zirakusa.notas.widget.Widgets
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.zirakusa.notas.data.SqlNoteStore
import com.zirakusa.notas.ui.NotesApp
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.Tab
import com.zirakusa.notas.ui.TasksState
import com.zirakusa.notas.ui.theme.NotesTheme
import android.content.Context
import com.zirakusa.familia.Languages

/** A FragmentActivity so the phone's lock prompt (BiometricPrompt) can be shown for «Bloqueado». */
class MainActivity : FragmentActivity() {
    /** Ajustes › Idioma (family module, as in Stone). */
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Languages.wrap(newBase))

    private lateinit var state: NotesState
    private lateinit var tasks: TasksState
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private lateinit var backups: BackupController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppIcon.load(this)
        enableEdgeToEdge()
        val store = SqlNoteStore(this)
        val alarms = AlarmReminders(this)
        val widgets = { Widgets.refresh(this) }
        state = NotesState(store, reminders = alarms, onChange = widgets)
        tasks = TasksState(store, reminders = alarms, onChange = widgets)
        backups = BackupController(this, state)
        state.asks.pending = AskNotes.pending(this)
        state.asks.onDecided = { id -> AskNotes.cancel(this, id) }
        HubIpc.load(this)
        if (store.setting(WELCOMED) == null) {
            store.putSetting(WELCOMED, "1")
            if (savedInstanceState == null) state.intro = true
            if (state.notes.isEmpty()) state.welcome(getString(R.string.welcome_title), getString(R.string.welcome_body))
        }
        McpMode.load(this)
        McpMode.onChanged = { state.refresh(); tasks.refresh(); widgets() }
        if (savedInstanceState == null) handle(intent)
        setContent {
            NotesTheme(state.themeMode, state.accent) {
                // Status and navigation bar icons dark on light screens (the app's theme, or a note's light «Fondo»).
                val lightBars = state.editing?.let { Skins.of(it.note.color).light } ?: NotesColors.isLight
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).run {
                        isAppearanceLightStatusBars = lightBars; isAppearanceLightNavigationBars = lightBars
                    }
                }
                // Arka's questions come as notifications: asked for once, when the person turns the connection on.
                LaunchedEffect(HubIpc.enabled) {
                    if (HubIpc.enabled && Build.VERSION.SDK_INT >= 33 && !AskNotes.allowed(this@MainActivity) && store.setting(ASKED_NOTIFICATIONS) == null) {
                        store.putSetting(ASKED_NOTIFICATIONS, "1"); notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                BackHandler(state.editing != null || state.selecting || state.page != Page.MAIN) {
                    when {
                        state.editing != null -> state.closeEditor()
                        state.selecting -> state.clearSelection()
                        else -> state.page = Page.MAIN
                    }
                }
                NotesApp(state, tasks, askUnlock = { onOpen -> LockGate.ask(this, onOpen) }, platform = { rememberPlatform(state, it) },
                    allowNotifications = { if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    actions = AppActions(pinWidget = ::pinWidget, feedback = ::feedback, openArka = ::openArka, backup = backups.actions,
                        coverPicture = backups::pickCover))
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    /**
     * A home-screen shortcut or a reminder opens its note (a locked one asks for the phone's lock first), or «Tareas»;
     * «Guardar como nota» (text chosen in another app) is offered as a new note; the voice widget opens the voice panel;
     * links notas://lista, notas://nueva and notas://nota/{id} open the list, a new note or a note. Any app can send all
     * of this, so it only opens pages: nothing is recorded, answered, turned on or kept without a tap here, and nothing
     * interrupts a recording.
     */
    private fun handle(intent: Intent) {
        intent.getStringExtra(EXTRA_ASK)?.let { state.asks.review(it); return }
        if (state.recording) return
        if (HubAsk.opens(intent)) { intent.removeExtra(HubAsk.OPEN); state.closeForIntent(); state.openHub = true; state.page = Page.SETTINGS; return }
        if (intent.action == Intent.ACTION_PROCESS_TEXT) {
            val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.take(100_000).orEmpty()
            if (text.isNotBlank()) state.offered = text
            return
        }
        if (intent.getBooleanExtra(EXTRA_RECORD, false)) { state.closeForIntent(); state.newNoteStarting(NotesState.Start.RECORD); return }
        intent.data?.takeIf { it.scheme == "notas" }?.let { uri ->
            state.closeForIntent(); state.page = Page.MAIN; state.tab = Tab.NOTES
            when (uri.host) {
                "nueva" -> state.newNote()
                "nota" -> uri.lastPathSegment?.toLongOrNull()?.let { id ->
                    if (!state.openById(id) && state.notes.any { it.id == id && it.locked && it.deletedAt == null }) LockGate.ask(this) { state.unlock(); state.openById(id) }
                }
            }
            return
        }
        if (intent.getBooleanExtra(EXTRA_ALL, false)) {
            // «Ver todo» of the list widget: «Todas» (every note not locked, not deleted).
            state.closeForIntent(); state.page = Page.MAIN; state.tab = Tab.NOTES; state.pick(com.zirakusa.notas.data.Section.All); return
        }
        if (intent.hasExtra(EXTRA_TASKS)) {
            state.closeForIntent(); state.page = Page.MAIN; state.tab = Tab.TASKS
            tasks.refresh()
            if (intent.getBooleanExtra(EXTRA_NEW_TASK, false) && tasks.editing == null) tasks.startNew()
            return
        }
        val id = intent.getLongExtra(EXTRA_NOTE, 0)
        if (id == 0L) return
        state.closeForIntent(); state.page = Page.MAIN; state.tab = Tab.NOTES
        if (!state.openById(id) && state.notes.any { it.id == id && it.locked && it.deletedAt == null }) {
            LockGate.ask(this) { state.unlock(); state.openById(id) }
        }
    }

    /** Leaving the app keeps what was written and locks «Bloqueado» again. */
    override fun onStop() { super.onStop(); state.lockAgain() }

    /** Back from the home screen: a task may have been ticked in the widget. */
    override fun onResume() { super.onResume(); HubIpc.refresh(); tasks.refresh() }

    private fun pinWidget(kind: WidgetKind) {
        val cls = when (kind) {
            WidgetKind.NOTE -> NoteWidget::class.java; WidgetKind.NOTE_SMALL -> NoteSmallWidget::class.java
            WidgetKind.LIST -> NotesListWidget::class.java; WidgetKind.TASKS -> TasksWidget::class.java
            WidgetKind.VOICE -> com.zirakusa.notas.widget.VoiceWidget::class.java
        }
        if (!Widgets.pin(this, cls)) Toast.makeText(this, R.string.widget_add_failed, Toast.LENGTH_LONG).show()
    }

    /** «Comentarios»: the project's issues page in the browser (the app itself sends nothing). */
    private fun feedback() {
        try { startActivity(Intent(Intent.ACTION_VIEW, FEEDBACK_URL.toUri())) } catch (_: ActivityNotFoundException) { }
    }

    /** «Modo MCP» in Ajustes: it is turned on, allowed on the phone and given tokens in Arka, so this opens Arka. */
    private fun openArka() {
        val open = packageManager.getLaunchIntentForPackage("com.zirakusa.gatewayhub")
        if (open != null) startActivity(open) else Toast.makeText(this, R.string.mcp_no_arka, Toast.LENGTH_LONG).show()
    }

    companion object {
        const val EXTRA_NOTE = "note_id"
        const val EXTRA_TASKS = "tasks"
        const val EXTRA_NEW_TASK = "new_task"
        const val EXTRA_RECORD = "record"
        const val EXTRA_ALL = "all_notes"
        /** What an AI asked, to read and decide ([com.zirakusa.notas.mcp.PendingAsks]). */
        const val EXTRA_ASK = "ask"
        private const val WELCOMED = "welcomed"
        private const val ASKED_NOTIFICATIONS = "asked_notifications"
        const val FEEDBACK_URL = "https://github.com/SiriusMagic/Notas.mcp/issues"
    }
}
