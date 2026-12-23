package com.zirakusa.notas

import androidx.test.core.app.ApplicationProvider
import com.zirakusa.notas.data.Folder
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.SqlNoteStore
import com.zirakusa.notas.data.Task
import com.zirakusa.notas.data.Veil
import com.zirakusa.notas.mcp.Access
import com.zirakusa.notas.mcp.NotesTools
import com.zirakusa.notas.mcp.StoreData
import com.zirakusa.notas.mcp.ToolFailure
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Codes, passwords and accounts written in notes, tasks or folders never reach Arka or Inicio, nor can they be guessed. */
@RunWith(RobolectricTestRunner::class)
class VeilTest {
    private val store = SqlNoteStore(ApplicationProvider.getApplicationContext(), null)
    private val data = StoreData(store, null, {})
    private fun add(title: String, body: String, folder: Long? = null) = store.save(Note(title = title, body = body, folderId = folder, createdAt = 1, updatedAt = 1))
    private fun call(name: String, vararg args: Pair<String, Any>) = NotesTools.call(name, JSONObject().apply { args.forEach { (k, v) -> put(k, v) } }, Access.WRITE, data)
    private fun seen(title: String, body: String, folder: String = "") = Veil.of(Note(title = title, body = body, folderId = 1), listOf(Folder(1, folder))).note.let { it.title + "\n" + it.body }

    @Test fun codesNeverLeave() {
        val wifi = store.addFolder("Contraseñas")
        listOf("PIN banco" to "4821", "" to "PIN de la tarjeta\n48 21", "Tarjeta" to "4539 1488 0343 6467", "Código 48" to "29 13", "Banco" to "clave: perrito",
            "Banco" to "clave [b]\n**48**[color=#FF0000]29[/color]13", "Banco" to "Clave 48[size=20]29[/size]", "Mis claves" to "gmail: perrito\nnetflix = gatito88\nfacebook\tlorito").forEach { (t, b) -> add(t, b) }
        add("Gmail", "perrito", wifi); add("Banco", "| usuario | perrito |", wifi); store.saveTask(Task(text = "PIN del banco 4821", createdAt = 1))
        store.addFolder("PIN 4821")
        val out = listOf(call("notes_list", "limit" to 100), call("tasks_list"), call("notes_folders")).joinToString() +
            store.notes().joinToString { call("notes_get", "id" to it.id).toString() } + SummaryLines.lines(store.tasks(), store.notes(), store.folders()) +
            SummaryLines.lines(emptyList(), store.notes().filter { it.title.isEmpty() || it.title.startsWith("Código") }, store.folders())
        listOf("4821", "48 21", "4539", "6467", "2913", "29 13", "**48", ">29<", "]29[", "]13", "perrito", "gatito", "lorito").forEach { assertFalse("$it en $out", out.contains(it)) }
        store.notes().forEach { assertTrue(it.toString(), call("notes_get", "id" to it.id).getBoolean("hidden")) }
        assertTrue(call("tasks_list").getBoolean("hidden"))
    }

    @Test fun everydayNotesStayWhole() {
        val photo = "[img:3f2a1b4c-0000-4111-8222-123456789012.jpg]"
        listOf("Lista" to "☐ pan\n☑ leche 2 l\n$photo\n[color=#482913]rojo[/color]", "Obra Pérez" to "Cable 12 AWG, 3 rollos\nReunión 24/12/2026 a las 15:30\nTotal \$45.20",
            "Ana" to "Llámala al 099 123 4567", "Clavel" to "flor\nroja").forEach { (t, b) -> assertEquals(t + "\n" + b, seen(t, b)) }
        // The marks stay in place around what is hidden.
        assertEquals("PIN\n[color=#FF0000]••••[/color]\n$photo", seen("PIN", "[color=#FF0000]4821[/color]\n$photo"))
        val id = add("Lista", "pan"); assertFalse(call("notes_get", "id" to id).has("hidden"))
    }

    /** Digit by digit, with the search, the folder names or the «no change» answer: nothing tells whether a guess is right. */
    @Test fun hiddenTextCantBeGuessed() {
        val id = add("PIN banco", "4821"); val folder = store.addFolder("PIN 4821"); val other = store.addFolder("Casa")
        (listOf("4", "48", "482", "4821", "821") + ('0'..'9').map { it.toString() }).forEach { assertEquals(it, 0, call("notes_search", "query" to it).getInt("total")) }
        assertEquals(1, call("notes_search", "query" to "pin banco").getInt("total"))
        assertEquals("CANNOT_ASK", assertThrows(ToolFailure::class.java) { call("folders_rename", "id" to other, "name" to "PIN 4821") }.code)   // not NAME_TAKEN
        val asks = StoreData(store, null, {}) { true }
        fun ask(body: String) = NotesTools.call("notes_update", JSONObject().put("id", id).put("body", body), Access.WRITE, asks).toString()
        assertEquals(ask("4821"), ask("0000")); assertTrue(folder > 0)
    }

    /** The AI writes back what it read: the dots would bury the real text. */
    @Test fun theDotsNeverReplaceTheRealText() {
        val id = add("PIN banco", "• uno\n4821")
        val read = call("notes_get", "id" to id).getString("body")
        assertEquals("HIDDEN_TEXT", assertThrows(ToolFailure::class.java) { call("notes_update", "id" to id, "body" to "$read\nmás") }.code)
        assertEquals("• uno\n4821", store.notes().single().body)
    }

    @Test fun whatShowsNothingIsShown() = assertEquals("a\uFFFDb\n\tc\uFFFD", Veil.plain("a\u202Eb\n\tc\u200B"))
}
