package com.zirakusa.notas

import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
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

    private fun open(answer: (JSONObject) -> String): NotesState {
        val store = SqlNoteStore(ApplicationProvider.getApplicationContext())
        store.save(Note(title = "Mercado", body = list, createdAt = 1, updatedAt = 1_763_500_000_000))
        val state = NotesState(store)
        val arka = object : AiClient {
            override suspend fun transform(request: String) = answer(JSONObject(request))
        }
        compose.setContent {
            NotesTheme { NotesApp(state, TasksState(store), platform = { remember { object : EditorPlatform { override val ai = arka } } }) }
        }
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

    @Test fun noModelSaysWhereToTurnOneOn() {
        val state = open { JSONObject().put("status", "NO_MODEL_AVAILABLE").toString() }
        compose.onNodeWithText("Resumir").performClick()
        compose.onNodeWithText("No hay ningún modelo activo. Activa un modelo en Arka (Asistente › Modelos) para usar esta función.").assertExists()
        onView(isRoot()).captureRoboImage("build/screenshots/notas-ai-no-model.png")
        compose.onNodeWithText("Cancelar").performClick()
        assertEquals(list, state.editing!!.body.text)
    }
}
