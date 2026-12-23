package com.zirakusa.notas

import androidx.test.core.app.ApplicationProvider
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.BackupInfo
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.SqlNoteStore
import com.zirakusa.notas.data.Task
import com.zirakusa.notas.mcp.Access
import com.zirakusa.notas.mcp.McpHandler
import com.zirakusa.notas.mcp.StoreData
import com.zirakusa.notas.mcp.Token
import com.zirakusa.notas.ui.ReminderScheduler
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The tools of 1.0.0 (sort, audio, backup info, reminders with repeat, style, folder rename/cover/order): each one in
 * the list, a good call, bad arguments and «not found»; locked notes and the trash stay invisible.
 */
@RunWith(RobolectricTestRunner::class)
class McpNewToolsTest {
    private val store = SqlNoteStore(ApplicationProvider.getApplicationContext(), null)
    private val alarms = mutableListOf<String>()
    private val scheduler = object : ReminderScheduler {
        override fun set(kind: String, id: Long, at: Long, text: String) { alarms.add("set $kind $id $at") }
        override fun cancel(kind: String, id: Long) { alarms.add("cancel $kind $id") }
    }
    private var changes = 0
    private val asked = mutableListOf<com.zirakusa.notas.mcp.Confirm>()
    private fun noteNow(id: Long) = store.notes().first { it.id == id }
    private fun folderNow(id: Long) = store.folders().first { it.id == id }
    private val now = 1_800_000_000_000L
    private val data = object : com.zirakusa.notas.mcp.NotesData by StoreData(store, scheduler, { changes++ }) {
        override fun now() = this@McpNewToolsTest.now
        override fun ask(confirm: com.zirakusa.notas.mcp.Confirm) = asked.add(confirm)
    }
    private val reader = Token("not_" + "r".repeat(40), Access.READ)
    private val writer = Token("not_" + "w".repeat(40), Access.WRITE)
    private val handler = McpHandler({ listOf(reader, writer) }, data, "1.0.0")

    private val obra = store.addFolder("Obra")
    private val casa = store.addFolder("Casa")
    private val hh = store.save(Note(title = "Hh", body = "☐ Cajetines\n☑ Spray\n[audio:v.m4a]", createdAt = 1, updatedAt = 10, remindAt = now + 5000))
    private val old = store.save(Note(title = "Vieja", body = "texto largo", createdAt = 5, updatedAt = 5))
    private val secret = store.save(Note(title = "Clave", body = "1234", locked = true, createdAt = 3, updatedAt = 30))
    private val trashed = store.save(Note(title = "Basura", body = "x", createdAt = 4, updatedAt = 40, deletedAt = 50))
    private val task = store.saveTask(Task(text = "Cable", createdAt = 1, updatedAt = 1))
    init {
        store.addAttachment(Attachment(noteId = hh, kind = Attachment.Kind.AUDIO, file = "v.m4a", createdAt = 7, durationMs = 65_000))
        store.addAttachment(Attachment(noteId = secret, kind = Attachment.Kind.PHOTO, file = "s.jpg", createdAt = 7))
    }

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
    private fun code(token: Token, name: String, args: JSONObject = JSONObject()) = tool(token, name, args).also { assertTrue(it.toString(), it.optBoolean("isError")) }
        .getJSONObject("structuredContent").getJSONObject("error").getString("code")
    private fun id(v: Long) = JSONObject().put("id", v)

    @Test fun toolList() {
        val read = rpc(reader, "tools/list").getJSONArray("tools").toString()
        listOf("notes_audio_list", "notes_backup_info").forEach { assertTrue(it, read.contains("\"$it\"")) }
        listOf("notes_set_reminder", "tasks_set_reminder", "notes_set_style", "folders_rename", "folders_set_cover", "folders_reorder")
            .forEach { assertFalse(it, read.contains("\"$it\"")) }
        val write = rpc(writer, "tools/list").getJSONArray("tools").toString()
        listOf("notes_set_reminder", "tasks_set_reminder", "notes_set_style", "folders_rename", "folders_set_cover", "folders_reorder")
            .forEach { assertTrue(it, write.contains("\"$it\"")) }
        assertTrue(rpc(reader, "initialize").getString("instructions").contains("[audio:file]"))
    }

    @Test fun sortAndDetails() {
        assertEquals(listOf(hh, old), (0 until 2).map { ok(reader, "notes_list").getJSONArray("notes").getJSONObject(it).getLong("id") })
        assertEquals(old, ok(reader, "notes_list", JSONObject().put("sort", "created")).getJSONArray("notes").getJSONObject(0).getLong("id"))
        assertEquals(hh, ok(reader, "notes_list", JSONObject().put("sort", "reminder")).getJSONArray("notes").getJSONObject(0).getLong("id"))
        assertEquals("BAD_ARGUMENT", code(reader, "notes_list", JSONObject().put("sort", "sideways")))
        assertEquals("BAD_ARGUMENT", code(reader, "tasks_list", JSONObject().put("sort", 3)))
        assertEquals("Cable", ok(reader, "tasks_list", JSONObject().put("sort", "reminder")).getJSONArray("tasks").getJSONObject(0).getString("text"))
        val n = ok(reader, "notes_get", id(hh))
        assertEquals(3, n.getInt("words")); assertEquals(1, n.getInt("recordings"))
        assertEquals(1, n.getJSONObject("checklist").getInt("done")); assertEquals("once", n.getString("repeat"))
        val folders = ok(reader, "notes_folders").getJSONArray("folders")
        assertEquals("Obra", folders.getJSONObject(0).getString("name")); assertEquals(0, folders.getJSONObject(0).getInt("cover"))
    }

    @Test fun audioList() {
        val clips = ok(reader, "notes_audio_list", id(hh)).getJSONArray("recordings")
        assertEquals(65L, clips.getJSONObject(0).getLong("seconds"))
        assertEquals("NOT_FOUND", code(reader, "notes_audio_list", id(secret)))           // locked: as if it did not exist
        assertEquals("NOT_FOUND", code(reader, "notes_audio_list", id(trashed)))
        assertEquals("NOT_FOUND", code(reader, "notes_audio_list", id(999)))
        assertEquals("BAD_ARGUMENT", code(reader, "notes_audio_list", JSONObject().put("id", "x")))
        assertEquals("BAD_ARGUMENT", code(reader, "notes_audio_list", JSONObject()))
    }

    @Test fun backupInfo() {
        val none = ok(reader, "notes_backup_info")
        assertTrue(none.isNull("last_backup"))
        assertEquals(2, none.getInt("notes")); assertFalse(none.has("locked_notes")); assertEquals(1, none.getInt("attachments"))
        BackupInfo.write(store, now, 2048)
        val after = ok(reader, "notes_backup_info")
        assertFalse(after.isNull("last_backup")); assertFalse(after.has("last_backup_bytes"))   // the size could hint at locked notes
        assertEquals("BAD_ARGUMENT", code(reader, "notes_backup_info", JSONObject().put("path", "/sdcard")))
    }

    @Test fun noteReminders() {
        val at = java.time.Instant.ofEpochMilli(now + 3_600_000).toString()
        yes("notes_set_reminder", id(hh).put("at", at).put("repeat", "weekdays").put("style", "alarm"))
        assertEquals("weekdays", noteNow(hh).repeat.key); assertTrue(noteNow(hh).alarm)
        assertEquals("set note $hh ${now + 3_600_000}", alarms.last())
        yes("notes_set_reminder", id(hh).put("at", JSONObject.NULL))
        assertEquals("cancel note $hh", alarms.last()); assertEquals(null, store.notes().first { it.id == hh }.remindAt)
        assertEquals("BAD_ARGUMENT", code(writer, "notes_set_reminder", id(hh).put("at", "2000-01-01T00:00:00Z")))
        assertEquals("BAD_ARGUMENT", code(writer, "notes_set_reminder", id(hh).put("at", "mañana")))
        assertEquals("BAD_ARGUMENT", code(writer, "notes_set_reminder", id(hh).put("at", at).put("repeat", "hourly")))
        assertEquals("BAD_ARGUMENT", code(writer, "notes_set_reminder", id(hh).put("at", at).put("style", "loud")))
        assertEquals("BAD_ARGUMENT", code(writer, "notes_set_reminder", id(hh)))
        assertEquals("NOT_FOUND", code(writer, "notes_set_reminder", id(secret).put("at", at)))
        assertEquals("NOT_FOUND", code(writer, "notes_set_reminder", id(424242).put("at", at)))
        assertEquals("READ_ONLY", code(reader, "notes_set_reminder", id(hh).put("at", at)))
    }

    @Test fun taskReminders() {
        val at = java.time.OffsetDateTime.ofInstant(java.time.Instant.ofEpochMilli(now + 60_000), java.time.ZoneOffset.ofHours(-5)).toString()
        yes("tasks_set_reminder", JSONObject().put("id", task).put("at", at).put("repeat", "monthly")); assertEquals("monthly", store.tasks().first { it.id == task }.repeat.key)
        assertEquals("set task $task ${now + 60_000}", alarms.last())
        assertEquals("NOT_FOUND", code(writer, "tasks_set_reminder", JSONObject().put("id", 999).put("at", at)))
        assertEquals("BAD_ARGUMENT", code(writer, "tasks_set_reminder", JSONObject().put("id", task).put("at", 5)))
    }

    @Test fun noteStyle() {
        yes("notes_set_style", id(hh).put("paper", "grid").put("background", 4))
        assertEquals(4, noteNow(hh).color)
        assertEquals(com.zirakusa.notas.data.Paper.GRID, store.notes().first { it.id == hh }.paper)
        assertEquals("BAD_ARGUMENT", code(writer, "notes_set_style", id(hh)))
        assertEquals("BAD_ARGUMENT", code(writer, "notes_set_style", id(hh).put("background", 99)))
        assertEquals("BAD_ARGUMENT", code(writer, "notes_set_style", id(hh).put("paper", "papyrus")))
        assertEquals("NOT_FOUND", code(writer, "notes_set_style", id(trashed).put("paper", "dots")))
    }

    @Test fun folders() {
        yes("folders_rename", id(obra).put("name", " Taller ")); assertEquals("Taller", folderNow(obra).name)
        assertEquals("NAME_TAKEN", code(writer, "folders_rename", id(obra).put("name", "CASA")))
        assertEquals("BAD_ARGUMENT", code(writer, "folders_rename", id(obra).put("name", "  ")))
        assertEquals("FOLDER_NOT_FOUND", code(writer, "folders_rename", id(77).put("name", "x")))
        yes("folders_set_cover", id(casa).put("cover", 5)); assertEquals(5, folderNow(casa).cover)
        assertEquals("BAD_ARGUMENT", code(writer, "folders_set_cover", id(casa).put("cover", 50)))
        assertEquals("FOLDER_NOT_FOUND", code(writer, "folders_set_cover", id(77).put("cover", 1)))
        yes("folders_reorder", JSONObject().put("ids", JSONArray(listOf(casa, obra))))
        assertEquals("Casa", store.folders().first().name)
        assertEquals("BAD_ARGUMENT", code(writer, "folders_reorder", JSONObject().put("ids", JSONArray(listOf(casa)))))
        assertEquals("BAD_ARGUMENT", code(writer, "folders_reorder", JSONObject().put("ids", "1,2")))
        assertEquals("FOLDER_NOT_FOUND", code(writer, "folders_reorder", JSONObject().put("ids", JSONArray(listOf(casa, 99L)))))
        assertTrue(changes >= 3)
    }
}
