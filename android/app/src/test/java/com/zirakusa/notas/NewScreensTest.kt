package com.zirakusa.notas

import android.graphics.Bitmap
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.longClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.Backup
import com.zirakusa.notas.data.Folder
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.Repeat
import com.zirakusa.notas.data.SqlNoteStore
import com.zirakusa.notas.ui.AppActions
import com.zirakusa.notas.ui.AudioEngine
import com.zirakusa.notas.ui.EditorPlatform
import com.zirakusa.notas.ui.NotesApp
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.Page
import com.zirakusa.notas.ui.ShareKind
import com.zirakusa.notas.ui.Tab
import com.zirakusa.notas.ui.TasksState
import com.zirakusa.notas.ui.screens.AlarmScreen
import com.zirakusa.notas.ui.screens.BackupActions
import com.zirakusa.notas.ui.theme.NotesTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The screens new in 1.0.0, with a fake phone (no microphone, files or share sheet). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewScreensTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private class FakeMic : AudioEngine {
        var starts = 0
        override fun start(file: File): Boolean { starts++; file.writeText("aac"); return true }
        override fun amplitude() = 20_000
        override fun stop() = true
        override fun durationOf(file: File) = 3_000L
    }

    /** What the editor asked of the phone. */
    private class FakePhone(var micAllowed: Boolean = true) : EditorPlatform {
        val sent = mutableListOf<Pair<ShareKind, Boolean>>()
        var asked = 0
        override val audio: AudioEngine = FakeMic()
        override fun canRecord() = micAllowed
        override fun askMicrophone(done: (Boolean) -> Unit) { asked++; micAllowed = true; done(true) }
        override fun previewPdf(watermark: Boolean, width: Int): List<Bitmap> = listOf(Bitmap.createBitmap(width, width * 842 / 595, Bitmap.Config.ARGB_8888))
        override fun previewImage(watermark: Boolean): Bitmap = Bitmap.createBitmap(300, 600, Bitmap.Config.ARGB_8888)
        override fun send(kind: ShareKind, watermark: Boolean) { sent.add(kind to watermark) }
    }

    private fun store() = SqlNoteStore(context)

    @Test fun pagerSwipesBetweenNotesAndTasks() {
        val store = store()
        store.save(Note(title = "Guayaquil", body = "Yuanshi", createdAt = 1, updatedAt = 1_763_000_000_000))
        val state = NotesState(store)
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store)) } }
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(Tab.TASKS, state.tab)
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-tasks-swiped.png")
    }

    @Test fun plusLongPressAndTemplates() {
        val store = store()
        val state = NotesState(store)
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store)) } }
        compose.onNodeWithContentDescription("Nueva nota").performTouchInput { longClick() }
        compose.onNodeWithText("Nota de voz").assertExists()
        compose.onNodeWithText("Nota de imagen").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-new-menu.png")
        compose.onNodeWithText("Desde plantilla").performClick()
        compose.onNodeWithText("Reunión").performClick()
        assertEquals("Reunión", state.editing!!.draft.title)
        assertTrue(state.editing!!.draft.body.startsWith("# Temas"))
    }

    @Test fun folderManager() {
        val store = store()
        store.addFolder("Obra"); store.addFolder("Casa")
        val state = NotesState(store)
        state.page = Page.FOLDERS
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store)) } }
        compose.onNodeWithText("Administrar carpetas").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-folders.png")
        compose.onAllNodesWithContentDescription("Bajar").onFirst().performClick()
        assertEquals(listOf("Casa", "Obra"), state.folders.map(Folder::name))
        compose.onAllNodesWithContentDescription("Cambiar nombre").onFirst().performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Hogar")
        compose.onNodeWithText("Hecho").performClick()
        assertEquals(listOf("Hogar", "Obra"), state.folders.map(Folder::name))
        compose.onAllNodesWithContentDescription("Eliminar").onLast().performClick()
        compose.onNodeWithText("Cancelar").performClick()                              // asks first: nothing deleted
        assertEquals(2, state.folders.size)
        state.coverFolder(state.folders.first().id, 3)
        assertEquals(3, store.folders().first().cover)
    }

    @Test fun backupAndRestore() {
        val other = store()
        val folder = other.addFolder("Obra")
        other.save(Note(title = "Taladro", body = "151 metros", folderId = folder, createdAt = 5, updatedAt = 6))
        other.save(Note(title = "Clave", body = "1234", locked = true, createdAt = 7, updatedAt = 8))
        val content = NotesState(other).backupContent(withLocked = true, version = "1.0.0")
        other.deleteForever(other.notes().map { it.id }); other.deleteFolder(folder)

        val state = NotesState(other)
        var created: Boolean? = null
        var restored: Backup.Plan? = null
        var unlocks = 0
        state.page = Page.BACKUP
        compose.setContent {
            NotesTheme {
                NotesApp(state, TasksState(other), askUnlock = { unlocks++; it() },
                    actions = AppActions(backup = BackupActions(create = { created = it }, restore = { restored = it; state.restore(it, emptyMap()) })))
            }
        }
        compose.onNodeWithText("Aún no has hecho ninguna copia.").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-backup.png")
        compose.onNodeWithText("Crear copia").performClick()
        assertEquals(false, created)
        compose.onNodeWithText("Incluir notas bloqueadas").performClick()
        compose.onNodeWithText("Crear copia").performClick()
        assertEquals(true, created); assertEquals(1, unlocks)                          // locked notes ask the phone's lock
        state.backupMade(2048)
        compose.onNodeWithText("Última copia", substring = true).assertExists()

        state.restoring = content
        compose.onNodeWithText("Restaurar copia").assertExists()
        compose.onNodeWithText("Taladro").performScrollTo().performClick()           // pick one note
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-restore.png")
        compose.onNodeWithText("Restaurar").performClick()
        assertEquals(1, restored!!.notes.size); assertEquals(1, unlocks)             // not locked: no lock asked
        assertEquals(listOf("Taladro"), state.notes.map { it.title })
        assertEquals("Obra", state.folders.single().name)
    }

    @Test fun sharePreviewAsPdfAndPicture() {
        val store = store()
        store.save(Note(title = "Hh", body = "Cajetines", createdAt = 1, updatedAt = 1_763_000_000_000))
        val state = NotesState(store)
        val phone = FakePhone()
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store), platform = { phone }) } }
        compose.onNodeWithText("Hh").performClick()
        compose.onNodeWithContentDescription("Compartir").performClick()
        compose.onNodeWithText("Como PDF").performClick()
        compose.onNodeWithText("1 página").assertExists()
        compose.onNodeWithText("Marca de agua").performClick()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-share-pdf.png")
        compose.onAllNodesWithText("Compartir").onLast().performClick()
        assertEquals(listOf(ShareKind.PDF to true), phone.sent)
    }

    @Test fun recordsAVoiceNoteAfterExplaining() {
        val store = store()
        store.save(Note(title = "Hh", body = "Cajetines", createdAt = 1, updatedAt = 1))
        val state = NotesState(store)
        val phone = FakePhone(micAllowed = false)
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store), platform = { phone }) } }
        compose.onNodeWithText("Hh").performClick()
        compose.onNodeWithContentDescription("Voz").performClick()
        compose.onNodeWithText("Grabar").performClick()
        compose.onNodeWithText("Usar el micrófono").assertExists()                   // the reason first, then Android asks
        compose.onNodeWithText("Continuar").performClick()
        assertEquals(1, phone.asked)
        compose.onNodeWithContentDescription("Parar y guardar").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-recording.png")
        compose.onNodeWithContentDescription("Parar y guardar").performClick()
        val audio = state.editing!!.attachments.single()
        assertEquals(Attachment.Kind.AUDIO, audio.kind); assertEquals(3_000, audio.durationMs)
        assertTrue(state.editing!!.draft.body.contains("[audio:${audio.file}]"))
        compose.onNodeWithContentDescription("Reproducir").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-voice-note.png")
    }

    @Test fun formatSizeColourAlignAndDivider() {
        val store = store()
        store.save(Note(title = "Hh", body = "Spray", createdAt = 1, updatedAt = 1))
        val state = NotesState(store)
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store)) } }
        compose.onNodeWithText("Hh").performClick()
        val e = state.editing!!
        e.changeBody(androidx.compose.ui.text.input.TextFieldValue("Spray", androidx.compose.ui.text.TextRange(0, 5)))
        compose.onNodeWithContentDescription("Formato").performClick()
        compose.onNodeWithContentDescription("Tamaño").performClick()
        compose.onNodeWithText("24").performClick()
        assertEquals("[size=24]Spray[/size]", e.draft.body)
        compose.onNodeWithContentDescription("Color de texto").performClick()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-format-colors.png")
        compose.onNodeWithContentDescription("Centrar").performClick()
        assertTrue(e.draft.body.startsWith("[center]"))
        compose.onAllNodesWithContentDescription("Línea divisoria").onLast().performClick()
        assertTrue(e.draft.body.contains("\n---\n"))
    }

    @Test fun reminderWithRepeatAndAlarm() {
        val store = store()
        store.save(Note(title = "Hh", body = "Cajetines", createdAt = 1, updatedAt = 1))
        val state = NotesState(store)
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store)) } }
        compose.onNodeWithText("Hh").performClick()
        state.remindOpen(4_102_444_800_000, Repeat.WEEKLY, alarm = true)
        compose.onNodeWithText("Cada semana · Alarma", substring = true).assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-reminder.png")
        compose.onNodeWithContentDescription("¿Quitar el recordatorio?").performClick()
        compose.onNodeWithText("Quitar").performClick()
        assertEquals(null, state.editing!!.note.remindAt)
        assertEquals(Repeat.ONCE, store.notes().single().repeat)
    }

    @Test fun styleMindMapAndSettings() {
        val store = store()
        store.save(Note(title = "Viaje", body = "# Ropa\nCamisas\n# Papeles\nPasaporte", createdAt = 1, updatedAt = 1))
        val state = NotesState(store)
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store)) } }
        compose.onNodeWithText("Viaje").performClick()
        compose.onNodeWithContentDescription("Estilo").performClick()
        compose.onNodeWithText("Cuadros").performClick()
        assertEquals(com.zirakusa.notas.data.Paper.GRID, state.editing!!.note.paper)
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-style.png")
        compose.onNodeWithContentDescription("Cerrar").performClick()
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Mapa mental").performClick()
        compose.onNodeWithText("Pasaporte").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-mindmap.png")
        compose.onNodeWithContentDescription("Cerrar").performClick()
        state.closeEditor(); state.page = Page.SETTINGS
        compose.onNodeWithText("Tarjetas de colores").performScrollTo().performClick()
        assertTrue(state.cardColors)
        compose.onNodeWithText("Resumen semanal").performScrollTo().performClick()
        assertTrue(state.weekly)
    }

    @Test @Config(qualifiers = "es-w1280dp-h800dp-xhdpi") fun twoPanesOnBigScreens() {
        val store = store()
        store.save(Note(title = "Guayaquil", body = "Yuanshi", createdAt = 1, updatedAt = 1_763_000_000_000))
        store.save(Note(title = "Fidelio", body = "151 metros", createdAt = 2, updatedAt = 1_763_000_000_001))
        val state = NotesState(store)
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store)) } }
        compose.onNodeWithText("Fidelio").performClick()
        compose.onAllNodesWithText("151 metros", substring = true).assertCountEquals(2)   // the card on the left, the editor on the right
        compose.onNodeWithText("Guayaquil").assertExists()                                 // the list stays
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-two-panes.png")
    }

    @Test fun alarmScreen() {
        var snoozed = false
        compose.setContent { NotesTheme { AlarmScreen("Llamar al doctor", onSnooze = { snoozed = true }, onDone = {}, onClose = {}, clock = { 0L }) } }
        compose.onNodeWithText("Llamar al doctor").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-alarm.png")
        compose.onNodeWithText("Posponer 10 min").performClick()
        assertTrue(snoozed)
    }

    @Test fun startsImportsAndWelcome() {
        val store = store()
        val state = NotesState(store)
        state.welcome("Bienvenido a Notas", "hola")
        assertEquals("Bienvenido a Notas", state.notes.single().title)
        assertEquals(null, state.importText(".txt", "   "))
        val id = state.importText("Lista.md", "☐ pan\r\n☐ leche")!!
        assertEquals("Lista" to "☐ pan\n☐ leche", store.notes().first { it.id == id }.let { it.title to it.body })
        state.newNoteStarting(NotesState.Start.RECORD)
        assertEquals(NotesState.Start.RECORD, state.takeStart()); assertEquals(null, state.takeStart())
    }

    /** The voice widget (EXTRA_RECORD) and «Nota de voz» only open the panel: the microphone starts on a tap. */
    @Test fun voiceStartNeverRecordsWithoutATap() {
        val store = store()
        val state = NotesState(store)
        val phone = FakePhone()
        val mic = phone.audio as FakeMic
        state.newNoteStarting(NotesState.Start.RECORD)
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store), platform = { phone }) } }
        compose.waitForIdle()
        compose.onNodeWithText("Grabar").assertExists()
        compose.onNodeWithContentDescription("Parar y guardar").assertDoesNotExist()
        assertEquals(0, mic.starts)
        compose.onNodeWithText("Grabar").performClick()
        compose.waitForIdle()
        assertEquals(1, mic.starts)
        compose.onNodeWithContentDescription("Parar y guardar").assertExists()
    }

    @Test fun welcomePagesOnFirstStart() {
        val store = store()
        val state = NotesState(store).apply { intro = true }
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store)) } }
        compose.onNodeWithText("Escribe a tu manera").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-welcome.png")
        compose.onNodeWithText("Siguiente").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Siguiente").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Todo queda en tu teléfono").assertExists()
        compose.onNodeWithText("Empezar").performClick()
        assertEquals(false, state.intro)
        state.intro = true; compose.waitForIdle()
        compose.onNodeWithText("Saltar").performClick()
        assertEquals(false, state.intro)
    }

    @Test fun tasksSectionsSelectionAndTrash() {
        val store = store()
        val now = System.currentTimeMillis()
        store.saveTask(com.zirakusa.notas.data.Task(text = "Pagar luz", createdAt = 1, updatedAt = 1, remindAt = now - 3_600_000))
        store.saveTask(com.zirakusa.notas.data.Task(text = "Cable 8", createdAt = 2, updatedAt = 2))
        store.saveTask(com.zirakusa.notas.data.Task(text = "Spray", done = true, createdAt = 3, updatedAt = 3))
        val state = NotesState(store).apply { tab = Tab.TASKS }
        val tasks = TasksState(store)
        compose.setContent { NotesTheme { NotesApp(state, tasks) } }
        compose.onNodeWithText("Vencidas").assertExists()
        compose.onNodeWithText("Sin fecha").assertExists()
        compose.onNodeWithText("Completadas").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-1-task-sections.png")
        compose.onNodeWithText("Buscar en tareas").performTextInput("cable")
        compose.onNodeWithText("Pagar luz").assertDoesNotExist()
        compose.onNodeWithContentDescription("Borrar búsqueda").performClick()
        compose.onNodeWithText("Cable 8").performTouchInput { longClick() }
        compose.onNodeWithText("1 elemento seleccionado").assertExists()
        compose.onNodeWithContentDescription("Eliminar").performClick()
        assertEquals(listOf("Cable 8"), store.trashedTasks().map { it.text })
        compose.onNode(hasText("Eliminadas recientemente") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
        compose.onNodeWithText("Cable 8").assertExists()
        compose.onNodeWithContentDescription("Eliminar definitivamente").performClick()
        compose.onNodeWithText("¿Eliminar la tarea definitivamente?").assertExists()          // asks on the phone first
        compose.onNodeWithText("Cancelar").performClick()
        assertEquals(1, store.trashedTasks().size)
        compose.onNodeWithContentDescription("Restaurar").performClick()
        assertTrue(store.trashedTasks().isEmpty()); assertEquals(3, store.tasks().size)
    }

    @Test fun previousVersionInTheMenu() {
        val store = store()
        val id = store.save(Note(title = "Obra", body = "Nuevo", createdAt = 1, updatedAt = 1))
        store.keepPrevious(com.zirakusa.notas.data.PreviousVersion(id, "Hh", "Cajetines", 5))
        val state = NotesState(store)
        compose.setContent { NotesTheme { NotesApp(state, TasksState(store)) } }
        compose.onNodeWithText("Obra").performClick()
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Versión anterior").performClick()
        assertEquals("Cajetines", state.editing!!.draft.body)
    }
}
