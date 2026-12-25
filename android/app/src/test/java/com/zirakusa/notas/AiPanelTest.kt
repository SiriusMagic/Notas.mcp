package com.zirakusa.notas

import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.SqlNoteStore
import com.zirakusa.notas.ui.AiClient
import com.zirakusa.notas.ui.EditorPlatform
import com.zirakusa.notas.ui.NotesApp
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.TasksState
import com.zirakusa.notas.ui.theme.NotesTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The ✦ panel on screen: choose «Hacer técnico», see the preview, accept it; and the «no model» message. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiPanelTest {
    @get:Rule val compose = createComposeRule()
    private val list = "3 Papas\n1 pavo\n7 guineos\n1 papa más\n1 libra de pavo más"
    private val technical = "Lista de compras\n• 4 unidades de papa.\n• 1 pavo.\n• 1 libra adicional de pavo.\n• 7 unidades de guineo."

    private var opened = 0

    private fun show(answer: (JSONObject) -> String): NotesState {
        val store = SqlNoteStore(ApplicationProvider.getApplicationContext())
        store.save(Note(title = "Mercado", body = list, createdAt = 1, updatedAt = 1_763_500_000_000))
        val state = NotesState(store)
        val arka = object : AiClient {
            override suspend fun transform(request: String) = answer(JSONObject(request))
            override fun openArka() { opened++ }
        }
        compose.setContent {
            NotesTheme { NotesApp(state, TasksState(store), platform = { remember { object : EditorPlatform { override val ai = arka } } }) }
        }
        return state
    }

    private fun open(answer: (JSONObject) -> String): NotesState {
        val state = show(answer)
        compose.onNodeWithText("Mercado").performClick()
        compose.onNodeWithContentDescription("Generar / Regenerar").performClick()
        return state
    }

    @Test fun technicalPreviewThenAccept() {
        val state = open { r ->
            JSONObject().put("status", "SUCCESS").put("text", if (r.getString("style") == "technical") technical else "?")
                .put("engine", "rules").put("engine_name", "Reglas de Arka").toString()
        }
        compose.onNodeWithText("Sobre toda la nota").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-ai-choose.png")
        compose.onNodeWithText("Hacer técnico").performClick()
        compose.onNodeWithText("Hacer técnico · con Reglas de Arka").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-ai-preview.png")
        compose.onNodeWithText("Aceptar y reemplazar").performClick()
        compose.waitForIdle()
        assertEquals(technical, state.editing!!.body.text)
    }

    /** ✦ on the list: a new note written from an idea, previewed, then kept; or a note opened with «Generar» ready. */
    @Test fun theListButtonWritesANewNoteOrOpensOne() {
        val sent = mutableListOf<JSONObject>()
        val state = show { r ->
            sent += r
            JSONObject().put("status", "SUCCESS").put("text", "Receta de pan\nHarina, agua, sal y levadura.").put("engine_name", "Qwen").toString()
        }
        compose.onNodeWithContentDescription("Notas de IA").performClick()
        compose.onNodeWithText("O usa ✦ en una de tus notas:").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-ai-start.png")
        compose.onNodeWithText("Escribir una nota nueva").performClick()
        compose.onNode(hasSetTextAction() and isFocused()).performTextInput("receta de pan")
        compose.onNodeWithText("Hecho").performClick()
        compose.waitForIdle()
        assertEquals("expand", sent.single().getString("operation"))
        assertEquals("receta de pan", sent.single().getJSONObject("input").getString("text"))
        compose.onNodeWithText("Ampliar · con Qwen").assertExists()
        compose.onNodeWithText("Aceptar y reemplazar").performClick()
        compose.waitForIdle()
        assertEquals("Receta de pan\nHarina, agua, sal y levadura.", state.editing!!.body.text)
        compose.runOnIdle { state.closeEditor() }
        compose.onNodeWithContentDescription("Notas de IA").performClick()
        compose.onAllNodesWithText("Mercado").onLast().performClick()
        compose.onNodeWithText("Sobre toda la nota").assertExists()
        assertEquals(list, state.editing!!.body.text)
    }

    @Test fun noModelSaysWhereToTurnOneOn() {
        val state = open { JSONObject().put("status", "NO_MODEL_AVAILABLE").toString() }
        compose.onNodeWithText("Resumir").performClick()
        compose.onNodeWithText("Arka no tiene un modelo listo para este texto. Activa uno en Arka (Asistente › Modelos) o selecciona una parte más corta.").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-ai-no-model.png")
        compose.onNodeWithText("Cancelar").performClick()
        assertEquals(list, state.editing!!.body.text)
    }

    /** What Arka 2 says about each failure, and the buttons that help with it. */
    @Test fun eachReasonSaysWhatToDo() {
        var status = "NO_MODEL_AVAILABLE"; var message = "open_arka"
        open { JSONObject().put("status", status).put("message", message).toString() }
        compose.onNodeWithText("Resumir").performClick()
        compose.onNodeWithText("Abre Arka, carga un modelo en el chat y vuelve.").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-ai-open-arka.png")
        compose.onNodeWithText("Abrir Arka").performClick()
        assertEquals(1, opened)
        fun next(s: String, m: String, text: String) { status = s; message = m; compose.onNodeWithText("Reintentar").performClick(); compose.onNodeWithText(text, substring = true).assertExists() }
        next("NO_MODEL_AVAILABLE", "busy", "Arka está usando el modelo ahora.")
        compose.onNodeWithText("Abrir Arka").assertDoesNotExist()
        next("TIMEOUT", "too_many", "Arka ya está con otros textos.")
        next("TIMEOUT", "timeout", "Arka tardó demasiado.")
        next("MODEL_ERROR", "model", "Arka no pudo terminar el texto.")
        next("MODEL_ERROR", "integrity_lost_number:local_model", "El texto no respetaba el original")
        next("INVALID_REQUEST", "input.text", "Arka no entendió la petición.")
        next("INVALID_REQUEST", "too_long_for_model", "hasta 6.000 letras")
        compose.onNodeWithText("Reintentar").assertDoesNotExist()                              // the same text would fail again
        compose.onNodeWithText("Cancelar").assertExists()
    }
}
