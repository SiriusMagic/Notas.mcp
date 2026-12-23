package com.zirakusa.notas

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog as isDialogNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.net.toUri
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.zirakusa.familia.hub.HubAsk
import com.zirakusa.familia.hub.HubIpc
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.SqlNoteStore
import com.zirakusa.notas.data.Task
import com.zirakusa.notas.mcp.Access
import com.zirakusa.notas.mcp.AskNotes
import com.zirakusa.notas.mcp.Confirm
import com.zirakusa.notas.mcp.NotesTools
import com.zirakusa.notas.mcp.PendingAsks
import com.zirakusa.notas.mcp.StoreData
import com.zirakusa.notas.mcp.ToolFailure
import com.zirakusa.notas.ui.NotesApp
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.Page
import com.zirakusa.notas.ui.TasksState
import com.zirakusa.notas.ui.theme.NotesTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** What an AI asks: only the person's tap inside Notas does it, exactly as shown; and what other apps can't do by opening Notas. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AsksTest {
    @get:Rule val tmp = TemporaryFolder()
    @get:Rule val compose = createComposeRule()
    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private var time = 1_800_000_000_000
    private val store = SqlNoteStore(app, null)
    private val note = store.save(Note(title = "Obra Pérez", body = "Cajetines\nCable 12", createdAt = 1, updatedAt = 1))
    private val task = store.saveTask(Task(text = "Pagar la luz", createdAt = 1, updatedAt = 1))
    private val asks by lazy { PendingAsks(File(tmp.root, "asks.json")) { time } }
    private val state by lazy { NotesState(store, clock = { time }).also { it.asks.pending = asks } }
    private val tasks by lazy { TasksState(store) }

    private fun args(vararg a: Pair<String, Any>) = JSONObject().apply { a.forEach { (k, v) -> put(k, v) } }
    private fun confirm(tool: String, args: JSONObject) = Confirm(Confirm.id(), tool, args, time)
    private fun ask(tool: String, vararg a: Pair<String, Any>) = confirm(tool, args(*a)).also { assertTrue(asks.add(it)) }
    private fun show() = compose.setContent { NotesTheme { NotesApp(state, tasks) } }
    private fun open(c: Confirm) { state.asks.review(c.id); compose.waitForIdle() }
    private fun sees(vararg texts: String) = texts.forEach { compose.onNode(hasText(it) and hasAnyAncestor(isDialogNode())).assertExists() }
    private fun shot(name: String) { compose.waitForIdle(); onView(isRoot()).inRoot(isDialog()).captureRoboImage("build/screenshots/ask-$name.png") }
    private fun now(id: Long = note) = store.notes().first { it.id == id }

    // ── In the app ──

    @Test fun thePersonSeesItWholeAndOnlyTheTapActs() {
        val c = ask("notes_update", "id" to note, "body" to "Solo esto")
        show(); open(c)
        sees("Arka quiere cambiar una nota", "Cable 12", "Quedará así", "Solo esto"); shot("cambiar")
        assertEquals("Cajetines\nCable 12", now().body)
        compose.onNodeWithText("Confirmar").performClick(); compose.waitForIdle()
        assertEquals("Solo esto", now().body); assertEquals("Cajetines\nCable 12", store.previousVersion(note)!!.body)
        state.asks.review(c.id); assertNull(state.asks.shown)                                                          // once
    }

    @Test fun noMeansNothingAndBackKeepsIt() {
        val c = ask("notes_delete", "id" to note); show(); open(c)
        sees("Arka quiere eliminar una nota", "Cajetines", "Irá a «Eliminadas recientemente»: puedes restaurarla durante 30 días."); shot("eliminar")
        state.asks.close(); assertNotNull(asks.get(c.id))
        open(c); compose.onNodeWithText("No").performClick(); compose.waitForIdle()
        assertNull(asks.get(c.id)); assertNull(now().deletedAt)
        open(ask("tasks_delete", "id" to task)); sees("Pagar la luz"); compose.onNodeWithText("Confirmar").performClick(); compose.waitForIdle()
        assertTrue(store.tasks().isEmpty() && tasks.tasks.isEmpty()); assertEquals(1, store.trashedTasks().size)
    }

    /** Whatever changes after it was read (the note, its lock, the question, the time): nothing is done. */
    @Test fun nothingRunsIfItIsNotWhatWasShown() {
        fun attempt(change: (String) -> Unit) {
            val before = now()
            val c = ask("notes_update", "id" to note, "body" to "Otro"); state.asks.review(c.id); assertNotNull(state.asks.shown)
            change(c.id); val changed = now(); assertFalse(state.asks.decide(true))
            assertTrue(state.asks.notice in listOf(R.string.ask_changed, R.string.ask_gone)); assertEquals(changed, now())
            store.save(before); time += PendingAsks.WINDOW_MS; state.asks.notice = null
        }
        attempt { store.save(now().copy(body = "La persona siguió escribiendo")) }
        attempt { store.save(now().copy(locked = true)) }
        attempt { store.save(now().copy(deletedAt = 5)) }
        attempt { File(tmp.root, "asks.json").let { f -> f.writeText(f.readText().replace("\"Otro\"", "\"Malo\"")) } }
        attempt { time += PendingAsks.TTL_MS + 1 }
        // A reminder whose time went by, and another question, which doesn't touch the one being read.
        val late = ask("notes_set_reminder", "id" to note, "at" to java.time.Instant.ofEpochMilli(time + 60_000).toString()); state.asks.review(late.id)
        state.asks.review(ask("notes_delete", "id" to note).id); state.asks.review("nadie"); assertEquals(late.id, state.asks.shown!!.confirm.id)
        time += 120_000; assertFalse(state.asks.decide(true)); assertNull(now().remindAt)
    }

    /** The note is open and being written: the question is about what is on the screen, and nothing written later undoes it. */
    @Test fun theOpenNoteIsKeptAndReadAgain() {
        state.openById(note); state.editing!!.changeTitle("Obra nueva")
        state.asks.review(ask("notes_update", "id" to note, "append" to "Spray").id)
        assertEquals("Obra nueva", state.asks.shown!!.change.note!!.title)
        assertTrue(state.asks.decide(true)); assertEquals("Cajetines\nCable 12\nSpray", state.editing!!.draft.body)
        state.closeEditor(); assertEquals("Obra nueva" to "Cajetines\nCable 12\nSpray", now().let { it.title to it.body })
        state.openById(note); state.asks.review(ask("notes_delete", "id" to note).id); assertTrue(state.asks.decide(true))
        assertNull(state.editing); state.closeEditor(); assertNotNull(now().deletedAt)
    }

    @Test fun theOtherQuestionsSayWhatTheyDo() {
        val casa = store.addFolder("Casa"); val obra = store.addFolder("Obra")
        show()
        fun check(name: String, tool: String, vararg a: Pair<String, Any>, sees: List<String>) {
            open(ask(tool, *a)); sees(*sees.toTypedArray()); shot(name); compose.onNodeWithText("Confirmar").performClick(); compose.waitForIdle(); time += PendingAsks.WINDOW_MS
        }
        check("anadir", "notes_update", "id" to note, "append" to "Spray\u202E", sees = listOf("Obra Pérez", "Se añade al final", "Spray\uFFFD"))
        check("mover", "notes_move", "id" to note, "folder_id" to casa, sees = listOf("Obra Pérez", "Sin categoría", "Casa")); assertEquals(casa, now().folderId)
        val at = time + 90_000_000
        check("recordatorio", "notes_set_reminder", "id" to note, "at" to java.time.Instant.ofEpochMilli(at).toString(), "repeat" to "daily", "style" to "alarm",
            sees = listOf("Sin recordatorio", com.zirakusa.notas.ui.screens.stamp(at, "dd/MM/yyyy, HH:mm") + " · Cada día · Alarma")); assertEquals(at, now().remindAt)
        check("estilo", "notes_set_style", "id" to note, "paper" to "grid", "background" to 4, sees = listOf("Papel: Liso", "Papel: Cuadros", "Fondo")); assertEquals(4, now().color)
        check("tarea", "tasks_complete", "id" to task, sees = listOf("Arka quiere marcar una tarea como hecha", "Pagar la luz")); assertTrue(store.tasks().single().done)
        check("carpeta", "folders_rename", "id" to obra, "name" to "Taller", sees = listOf("Obra", "Taller"))
        check("portada", "folders_set_cover", "id" to obra, "cover" to 5, sees = listOf("Taller", "Portada")); assertEquals(5, store.folders().first { it.id == obra }.cover)
        check("orden", "folders_reorder", "ids" to org.json.JSONArray(listOf(obra, casa)), sees = emptyList()); assertEquals(listOf("Taller", "Casa"), store.folders().map { it.name })
    }

    // ── The tools ──

    /** Every tool that changes what exists asks; the new things appear at once, say who made them and can't fill the phone. */
    @Test fun onlyNewThingsSkipTheQuestion() {
        val asked = mutableListOf<Confirm>()
        val data = StoreData(store, null, {}) { asked.add(it) }
        assertEquals(setOf("notes_create", "folders_create", "tasks_create"), NotesTools.tools.filter { it.write }.map { it.name }.toSet() - NotesTools.ASKING)
        val at = java.time.Instant.now().plusSeconds(3600).toString()
        fun make(tool: String, vararg a: Pair<String, Any>) = NotesTools.call(tool, args(*a), Access.WRITE, data)
        assertTrue(make("notes_create", "title" to "Nueva", "at" to at).getBoolean("by_arka"))
        assertTrue(make("tasks_create", "text" to "Pan", "at" to at, "repeat" to "daily").getBoolean("by_arka")); make("folders_create", "name" to "Viaje")
        assertTrue(store.folders().single().byArka); assertFalse(now().byArka); assertNotNull(store.tasks().first { it.byArka }.remindAt)
        assertThrows(ToolFailure::class.java) { make("tasks_create", "text" to "x", "at" to "2000-01-01T00:00:00Z") }
        assertEquals("TOO_MANY", assertThrows(ToolFailure::class.java) { repeat(StoreData.CREATE_MAX) { make("tasks_create", "text" to "x$it") } }.code)
        assertTrue(asked.isEmpty())
        state.refresh(); tasks.refresh(); show(); compose.onNode(hasText("Nueva") and hasText("Arka")).assertExists(); compose.onNode(hasText("Viaje") and hasText("Arka")).assertExists()
        compose.onNode(hasText("Obra Pérez") and hasText("Arka")).assertDoesNotExist()
    }

    @Test fun fewAtATimeOneAnswerAndAnEnd() {
        val old = ask("notes_delete", "id" to note); time += PendingAsks.TTL_MS + 1
        assertNull(asks.get(old.id)); assertNull(asks.take(old.id))
        val made = java.util.Collections.synchronizedList(mutableListOf<Confirm>())
        (1..8).map { Thread { repeat(15) { confirm("notes_delete", args("id" to note)).let { c -> if (PendingAsks(File(tmp.root, "asks.json")) { time }.add(c)) made += c } } } }
            .onEach { it.start() }.forEach { it.join() }
        assertEquals(PendingAsks.PENDING, made.size)
        made.forEach { assertEquals(it.id, asks.take(it.id)?.id); assertNull(asks.take(it.id)) }
        repeat(PendingAsks.RECENT - PendingAsks.PENDING) { asks.take(ask("notes_delete", "id" to note).id) }
        assertFalse(asks.add(confirm("notes_delete", args("id" to note))))                                              // answering doesn't let it insist
        time += PendingAsks.WINDOW_MS; ask("notes_delete", "id" to note)
    }

    @Test fun theNotificationOnlyOpensNotas() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS); time = System.currentTimeMillis()
        listOf(confirm("notes_update", args("id" to note, "body" to "secreto")), confirm("folders_rename", args("id" to 1, "name" to "secreto")), confirm("tasks_delete", args("id" to task)))
            .forEach { assertTrue(AskNotes.post(app, it)) }
        val all = shadowOf(manager).allNotifications; assertEquals(3, all.size)
        all.forEach { n ->
            assertTrue(n.actions.isNullOrEmpty()); assertNull(n.fullScreenIntent)
            val pending = shadowOf(n.contentIntent)
            assertTrue(pending.isActivityIntent && pending.isImmutable); assertEquals(MainActivity::class.java.name, pending.savedIntent.component!!.className)
            assertEquals(setOf(MainActivity.EXTRA_ASK), pending.savedIntent.extras!!.keySet()); assertNull(pending.savedIntent.data)
            val words = n.extras.keySet().joinToString { @Suppress("DEPRECATION") n.extras.get(it).toString() }
            assertFalse(words, listOf("secreto", "luz", "Obra").any { it in words })
        }
        assertEquals("TOO_MANY", assertThrows(ToolFailure::class.java) { AskNotes.post(app, confirm("notes_delete", args("id" to note))) }.code)
    }

    @Test fun withoutNotificationsItCannotAsk() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS); time = System.currentTimeMillis()
        val c = confirm("notes_delete", args("id" to note)); assertFalse(AskNotes.post(app, c))
        assertEquals(0, shadowOf(manager).size()); assertNull(AskNotes.pending(app).take(c.id))                         // nothing saved to run later
    }

    /** A locked note's reminder says nothing of it: not in the notification, nor over the lock screen. */
    @Test fun aLockedNotesReminderHidesIt() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val phone = SqlNoteStore(app); val id = phone.save(Note(title = "Diagnóstico", body = "x", locked = true, alarm = true, remindAt = 1, createdAt = 1))
        ReminderReceiver().onReceive(app, Intent().putExtra(AlarmReminders.EXTRA_KIND, "note").putExtra(AlarmReminders.EXTRA_ID, id).putExtra(AlarmReminders.EXTRA_TEXT, "Diagnóstico"))
        val n = shadowOf(manager).allNotifications.single()
        assertEquals("Nota bloqueada", n.extras.getCharSequence("android.text").toString())
        assertEquals("Nota bloqueada", shadowOf(n.fullScreenIntent).savedIntent.getStringExtra(AlarmReminders.EXTRA_TEXT))
    }

    // ── Other apps ──

    private fun notas(intent: Intent, look: (NotesState, MainActivity) -> Unit) = Robolectric.buildActivity(MainActivity::class.java, intent).use { c ->
        c.setup(); shadowOf(Looper.getMainLooper()).idle()
        look(MainActivity::class.java.getDeclaredField("state").apply { isAccessible = true }.get(c.get()) as NotesState, c.get())
    }
    private fun main(action: String? = null) = Intent(app, MainActivity::class.java).setAction(action)

    /** Every way in with everything a hostile app can put: nothing kept, changed, deleted, recorded, sent, answered or connected. */
    @Test fun noIntentFromOutsideActs() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.RECORD_AUDIO)
        val phone = SqlNoteStore(app); phone.putSetting("welcomed", "1")
        val id = phone.save(Note(title = "Mía", body = "texto", createdAt = 1, updatedAt = 1)); val locked = phone.save(Note(title = "Secreta", body = "x", locked = true, createdAt = 1, updatedAt = 1))
        phone.saveTask(Task(text = "Pan", createdAt = 1)); phone.addFolder("Casa")
        val c = Confirm(Confirm.id(), "notes_delete", args("id" to id), System.currentTimeMillis()); AskNotes.pending(app).add(c)
        fun all() = listOf(phone.notes(), phone.tasks(), phone.trashedTasks(), phone.folders(), phone.allAttachments())
        val before = all()
        listOf(main().putExtra(MainActivity.EXTRA_RECORD, true), main(Intent.ACTION_PROCESS_TEXT).setType("text/plain").putExtra(Intent.EXTRA_PROCESS_TEXT, "Llama a tu banco: 099"),
            main(Intent.ACTION_VIEW).setData("notas://nueva".toUri()), main(Intent.ACTION_VIEW).setData("notas://nota/$id".toUri()), main(Intent.ACTION_VIEW).setData("notas://nota/$locked?borrar=1".toUri()),
            main(Intent.ACTION_VIEW).setData("notas://borrar/$id".toUri()), main().putExtra(MainActivity.EXTRA_NOTE, id), main().putExtra(MainActivity.EXTRA_NOTE, locked),
            main().putExtra(MainActivity.EXTRA_TASKS, 0L).putExtra(MainActivity.EXTRA_NEW_TASK, true), main().putExtra(MainActivity.EXTRA_ALL, true), main().putExtra(MainActivity.EXTRA_ASK, c.id),
            main().putExtra(MainActivity.EXTRA_ASK, "nadie"), main().putExtra(HubAsk.OPEN, true), main("com.zirakusa.gatewayhub.action.APP").putExtra("enable", true)).forEach { hostile ->
            notas(hostile) { state, _ -> assertTrue(state.editing?.note?.locked != true && !state.unlocked) }                 // setup … onStop and back
            assertEquals(hostile.toString() + hostile.extras, before, all())
            assertTrue(generateSequence { shadowOf(app).nextStartedActivity }.none { it.action in listOf(Intent.ACTION_SEND, Intent.ACTION_CHOOSER, Intent.ACTION_CALL) })
        }
        assertNotNull(AskNotes.pending(app).get(c.id)); assertFalse(HubIpc.enabled)
        assertTrue(File(app.filesDir, "attachments").listFiles().orEmpty().none { it.extension == "m4a" })                  // no microphone
    }

    /** EXTRA_RECORD opens the voice panel and nothing else; while a voice note is recorded, nothing from outside closes it. */
    @Test fun recordingNeitherStartsNorStopsFromOutside() {
        SqlNoteStore(app).putSetting("welcomed", "1")
        notas(main().putExtra(MainActivity.EXTRA_RECORD, true)) { state, a ->
            assertFalse(state.recording); val open = state.editing; assertNotNull(open)
            state.recording = true
            listOf(main().putExtra(MainActivity.EXTRA_RECORD, true), main(Intent.ACTION_VIEW).setData("notas://nueva".toUri()), main().putExtra(HubAsk.OPEN, true)).forEach { i ->
                MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(a, i)
                assertTrue(state.editing === open); assertEquals(Page.MAIN, state.page)
            }
        }
    }

    /** «Guardar como nota»: the text is shown and only kept with a tap. */
    @Test fun textFromAnotherAppWaitsForATap() {
        show(); state.offered = "Oferta\nllama ya"; compose.waitForIdle(); sees("¿Guardar este texto como una nota nueva?", "llama ya"); shot("texto")
        compose.onNodeWithText("No").performClick(); compose.waitForIdle(); assertNull(state.editing); assertEquals(1, store.notes().size)
        state.offered = "Receta"; compose.waitForIdle(); compose.onNodeWithText("Guardar").performClick(); compose.waitForIdle()
        state.closeEditor(); assertTrue(store.notes().any { it.body == "Receta" })
    }

    @Test fun onlyTheseDoorsAreOpen() {
        val flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS or PackageManager.GET_SERVICES
        val info = app.packageManager.getPackageInfo(app.packageName, flags)
        fun mine(name: String) = name.startsWith("com.zirakusa")
        assertEquals(setOf(MainActivity::class.java.name), info.activities!!.filter { it.exported && mine(it.name) }.map { it.targetActivity ?: it.name }.toSet())
        assertTrue(info.receivers.orEmpty().none { it.exported && mine(it.name) }); assertTrue(info.services.orEmpty().none { it.exported && mine(it.name) })
        info.providers!!.filter { it.exported }.forEach { assertNotNull(it.name, it.readPermission); assertNotNull(it.name, it.writePermission) }
    }

    @Test fun arkasConnectOpensThePageAndSwitchesNothing() {
        HubIpc.load(app); state.openHub = true; state.page = Page.SETTINGS; show(); compose.waitForIdle()
        compose.onNodeWithText("Solo tú puedes encenderlo", substring = true).assertExists(); assertFalse(state.openHub); assertFalse(HubIpc.enabled)
    }

    /** Coming from 1.0.0 with the switch on: off, and said once. */
    @Test fun theUpdateTurnsItOffAndSaysItOnce() {
        app.getSharedPreferences("hub_ipc", 0).edit().clear().putBoolean("enabled", true).commit()
        HubIpc.javaClass.getDeclaredField("prefs").apply { isAccessible = true }.set(HubIpc, null)
        HubIpc.load(app); assertFalse(HubIpc.enabled)
        show(); compose.waitForIdle()
        compose.onNodeWithText("ya no está conectada con Arka", substring = true).assertExists()
        compose.onNodeWithText("Entendido").performClick(); compose.waitForIdle(); assertNull(HubIpc.notice)
    }
}
