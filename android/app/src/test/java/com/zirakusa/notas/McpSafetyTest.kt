package com.zirakusa.notas

import androidx.test.core.app.ApplicationProvider
import com.zirakusa.notas.data.Folder
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.SqlNoteStore
import com.zirakusa.notas.data.Task
import com.zirakusa.notas.mcp.Access
import com.zirakusa.notas.mcp.McpHandler
import com.zirakusa.notas.mcp.StoreData
import com.zirakusa.notas.mcp.Token
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Nothing is deleted for good through MCP: notes and tasks go to their trash for 30 days; a replaced title and text stay
 * as the note's previous version (only the latest one, but the person's own text survives several AI replaces in a row); a
 * cover picture is only changed on the phone, and nothing about locked notes leaves (not even how many there are).
 */
@RunWith(RobolectricTestRunner::class)
class McpSafetyTest {
    private val store = SqlNoteStore(ApplicationProvider.getApplicationContext(), null)
    private val alarms = mutableListOf<String>()
    private var clock = 1_000L
    private val asked = mutableListOf<com.zirakusa.notas.mcp.Confirm>()
    private val data = object : com.zirakusa.notas.mcp.NotesData by StoreData(store, object : com.zirakusa.notas.ui.ReminderScheduler {
        override fun cancel(kind: String, id: Long) { alarms += "cancel $kind $id" }
    }, {}) { override fun now() = ++clock; override fun ask(confirm: com.zirakusa.notas.mcp.Confirm) = asked.add(confirm) }
    private val reader = Token("not_" + "r".repeat(40), Access.READ)
    private val writer = Token("not_" + "w".repeat(40), Access.WRITE)
    private val handler = McpHandler({ listOf(reader, writer) }, data, "1.0.0")

    private val hh = store.save(Note(title = "Hh", body = "Cajetines", createdAt = 1, updatedAt = 10))
    private val secret = store.save(Note(title = "Clave", body = "1234", locked = true, createdAt = 3, updatedAt = 30))
    private val task = store.saveTask(Task(text = "Comprar cable 8", createdAt = 1, updatedAt = 1))

    private fun rpc(token: Token, method: String, params: JSONObject = JSONObject()) = runBlocking {
        JSONObject(handler.handle("POST", "/mcp", mapOf("Authorization" to "Bearer ${token.secret}"), emptyMap(),
            JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params).toString()).body).getJSONObject("result")
    }
    private fun tool(token: Token, name: String, args: JSONObject) = rpc(token, "tools/call", JSONObject().put("name", name).put("arguments", args))
    private fun ok(token: Token, name: String, args: JSONObject = JSONObject()) =
        tool(token, name, args).also { assertFalse(it.toString(), it.optBoolean("isError")) }.getJSONObject("structuredContent")
    /** An asking tool: the answer promises nothing and nothing changed; then the person's yes, as Notas does it. */
    private fun yes(name: String, args: JSONObject) {
        val before = listOf(store.notes(), store.tasks(), store.folders())
        assertTrue(ok(writer, name, args).getBoolean("needs_confirmation"))
        assertEquals(before, listOf(store.notes(), store.tasks(), store.folders()))
        val c = asked.removeAt(asked.lastIndex)
        com.zirakusa.notas.mcp.NotesTools.change(c.tool, c.args, data).run(data)
    }
    private fun code(token: Token, name: String, args: JSONObject = JSONObject()) = tool(token, name, args).also { assertTrue(it.optBoolean("isError")) }
        .getJSONObject("structuredContent").getJSONObject("error").getString("code")
    private fun id(v: Long) = JSONObject().put("id", v)

    @Test fun toolListSaysWhatHappens() {
        val tools = rpc(writer, "tools/list").getJSONArray("tools").toString()
        assertTrue(tools.contains("Eliminadas recientemente")); assertTrue(tools.contains("previous version"))
        val instructions = rpc(writer, "initialize").getString("instructions")
        assertTrue(instructions.contains("Nothing is deleted for good")); assertTrue(instructions.contains("only the latest one"))
    }

    @Test fun taskDeleteGoesToItsTrash() {
        yes("tasks_delete", id(task))
        assertTrue(store.tasks().isEmpty())                                             // hidden …
        assertEquals("Comprar cable 8", store.trashedTasks().single().text)            // … but kept, to restore on the phone
        assertEquals(0, ok(reader, "tasks_list").getJSONArray("tasks").length())
        assertEquals("NOT_FOUND", code(writer, "tasks_delete", id(task)))              // the trash is invisible here
        assertEquals("NOT_FOUND", code(writer, "tasks_complete", id(task)))
        assertEquals("NOT_FOUND", code(writer, "tasks_delete", id(999)))
        assertEquals("BAD_ARGUMENT", code(writer, "tasks_delete", JSONObject().put("id", "x")))
        assertEquals("READ_ONLY", code(reader, "tasks_delete", id(task)))
    }

    @Test fun replacingATextKeepsThePreviousVersion() {
        yes("notes_update", id(hh).put("title", "Obra").put("body", "Nuevo"))
        val prev = store.previousVersion(hh)!!
        assertEquals("Hh" to "Cajetines", prev.title to prev.body)
        yes("notes_update", id(hh).put("append", "más"))                         // only adding: the old version stays
        assertEquals("Cajetines", store.previousVersion(hh)!!.body)
        yes("notes_update", id(hh).put("body", "Nuevo\nmás")); assertEquals("Cajetines", store.previousVersion(hh)!!.body)  // same text
        assertEquals("NOT_FOUND", code(writer, "notes_update", id(secret).put("body", "x")))
        assertNull(store.previousVersion(secret))
        assertEquals("BAD_ARGUMENT", code(writer, "notes_update", id(hh)))
        assertEquals("NOT_FOUND", code(writer, "notes_update", id(4242).put("body", "x")))
    }

    @Test fun consecutiveReplacesKeepThePersonsText() {
        yes("notes_update", id(hh).put("body", "Primera IA"))
        yes("notes_update", id(hh).put("body", "Segunda IA"))
        yes("notes_move", id(hh).put("folder_id", JSONObject.NULL))
        yes("notes_update", id(hh).put("title", "Tercera"))
        assertEquals("Hh" to "Cajetines", store.previousVersion(hh)!!.let { it.title to it.body })   // the original survives
        // The person edits on the phone: the next AI replace keeps that text instead.
        store.save(store.notes().first { it.id == hh }.copy(body = "Mío", updatedAt = ++clock))
        yes("notes_update", id(hh).put("body", "Cuarta IA"))
        assertEquals("Mío", store.previousVersion(hh)!!.body)
        assertEquals("NOT_FOUND", code(writer, "notes_move", id(999)))
    }

    @Test fun noteDeleteCancelsItsAlarm() {
        store.save(store.notes().first { it.id == hh }.copy(remindAt = 99_999_999))
        yes("notes_delete", id(hh))
        assertEquals(listOf("cancel note $hh"), alarms)
        assertNull(store.notes().first { it.id == hh }.remindAt)
        assertEquals("NOT_FOUND", code(writer, "notes_delete", id(hh)))
        assertEquals("NOT_FOUND", code(writer, "notes_delete", id(secret)))
        assertEquals("BAD_ARGUMENT", code(writer, "notes_delete", JSONObject()))
    }

    @Test fun aCoverPictureIsOnlyChangedOnThePhone() {
        val picture = File(store.attachmentDir, "cover.jpg").apply { writeText("jpg") }
        val f = store.addFolder("Obra")
        store.saveFolder(Folder(f, "Obra", cover = 2, coverFile = picture.name))
        assertEquals("ON_PHONE", code(writer, "folders_set_cover", id(f).put("cover", 5)))
        assertEquals(picture.name, store.folders().single().coverFile)
        assertTrue(picture.exists())
        val plain = store.addFolder("Casa")
        yes("folders_set_cover", id(plain).put("cover", 5)); assertEquals(5, store.folders().first { it.id == plain }.cover)
        assertEquals("FOLDER_NOT_FOUND", code(writer, "folders_set_cover", id(77).put("cover", 1)))
        assertEquals("BAD_ARGUMENT", code(writer, "folders_set_cover", id(plain)))
    }

    @Test fun backupInfoSaysNothingAboutLockedNotes() {
        val info = ok(reader, "notes_backup_info")
        assertFalse(info.has("locked_notes")); assertFalse(info.toString().contains("locked")); assertFalse(info.has("last_backup_bytes"))
        com.zirakusa.notas.data.BackupInfo.write(store, 5_000, 4096)
        assertFalse(ok(reader, "notes_backup_info").has("last_backup_bytes"))
        assertEquals(1, info.getInt("notes"))
    }
}
