package com.zirakusa.notas

import com.zirakusa.notas.data.AiText
import com.zirakusa.notas.data.AiText.Action
import com.zirakusa.notas.data.AiText.Status
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** ✦ «Generar»: the request Notas sends Arka, how it reads the answer and how a result goes into the note. */
@RunWith(RobolectricTestRunner::class)
class AiTextTest {
    private val list = "3 Papas\n1 pavo\n7 guineos\n1 papa más\n1 libra de pavo más"

    @Test fun theRequestNamesTheOperationStyleAndWhatMustNotChange() {
        val o = JSONObject(AiText.request("notas-1", Action.TECHNICAL, list, "es"))
        assertEquals("transform_text", o.getString("action"))
        assertEquals("notas-1", o.getString("request_id"))
        assertEquals("notes", o.getString("source"))
        assertEquals("rewrite", o.getString("operation"))
        assertEquals("technical", o.getString("style"))
        assertEquals("es", o.getString("language"))
        assertEquals(list, o.getJSONObject("input").getString("text"))
        val options = o.getJSONObject("options")
        assertTrue(options.getBoolean("preserve_meaning") && options.getBoolean("preserve_quantities") && options.getBoolean("preserve_units"))
        assertEquals(0, options.getInt("attempt"))
        assertFalse(o.has("instructions"))
        // Every action is a fixed operation and style: Notas never names a model or a provider.
        assertEquals(setOf("improve", "rewrite", "organize", "summarize", "expand", "correct", "custom"), Action.entries.map { it.operation }.toSet())
        val custom = JSONObject(AiText.request("notas-2", Action.CUSTOM, "hola", "es", "  En tabla  ".padEnd(400, 'x'), attempt = 2))
        assertEquals(AiText.MAX_INSTRUCTIONS, custom.getString("instructions").length)
        assertEquals(2, custom.getJSONObject("options").getInt("attempt"))
    }

    @Test fun readsEveryAnswerWithoutCrashing() {
        val ok = AiText.reply("""{"status":"SUCCESS","code":0,"text":"Lista","engine":"rules","engine_name":"Reglas de Arka","tracking_id":"arka-1","elapsed_ms":12}""")
        assertEquals(Status.SUCCESS, ok.status)
        assertEquals("Lista", ok.text)
        assertEquals("rules", ok.engine)
        assertEquals("arka-1", ok.trackingId)
        assertEquals(12, ok.elapsedMs)
        assertEquals(Status.NO_MODEL_AVAILABLE, AiText.reply("""{"status":"NO_MODEL_AVAILABLE","code":10,"text":null}""").status)
        assertEquals(Status.QUOTA_EXCEEDED, AiText.reply("""{"status":"QUOTA_EXCEEDED"}""").status)
        assertEquals(Status.INVALID_JSON, AiText.reply("""{"status":"SUCCESS","text":"  "}""").status)   // success with nothing
        assertEquals(Status.INVALID_JSON, AiText.reply("""{"status":"UNAVAILABLE"}""").status)          // only Notas says that
        assertEquals(Status.INVALID_JSON, AiText.reply("""{"status":"MAYBE"}""").status)
        assertEquals(Status.INVALID_JSON, AiText.reply("no json").status)
        assertEquals(Status.INVALID_JSON, AiText.reply(null).status)
    }

    @Test fun theSelectionOrTheWholeNote() {
        val body = "Compras\n3 papas\n1 pavo"
        assertEquals(AiText.Target(0, body.length, body), AiText.target(body, 5, 5))           // no selection: all
        assertEquals(AiText.Target(8, 15, "3 papas"), AiText.target(body, 15, 8))              // either direction
        assertEquals(AiText.Target(0, body.length, body), AiText.target(body, 7, 8))           // only a line break: all
        assertNull(AiText.target("  \n ", 0, 0))
        assertNull(AiText.target("a".repeat(AiText.MAX_TEXT + 1), 0, 0))
    }

    @Test fun replaceAndInsertBelowKeepTheRest() {
        val body = "Compras\n3 papas\n1 pavo"
        val t = AiText.target(body, 8, 15)!!
        assertEquals("Compras\n• 3 papas\n1 pavo", AiText.replace(body, t, "• 3 papas")!!.text)
        assertNull(AiText.replace("Compras\n2 papas\n1 pavo", t, "x"))                         // the note changed meanwhile
        assertEquals("Compras\n3 papas\n• 3 papas\n1 pavo", AiText.insertBelow(body, t, "• 3 papas").text)
        assertEquals("Compras\n3 papas\n1 pavo\nNuevo", AiText.insertBelow(body, AiText.target(body, 0, 0)!!, "Nuevo").text)
        assertEquals("Com\nX\npras", AiText.insertBelow("Com\npras", AiText.Target(0, 4, "Com\n"), "X").text)
        val mid = AiText.insertBelow(body, AiText.Target(8, 9, "3"), "R")                          // mid-line: after that line
        assertEquals("Compras\n3 papas\nR\n1 pavo", mid.text)
        assertEquals("Compras\n3 papas\nR".length, mid.start)
    }

    @Test fun languageAndALogWithoutTheText() {
        assertEquals("es", AiText.language("comprar las papas para la cena", "en"))
        assertEquals("en", AiText.language("buy the potatoes for dinner", "es"))
        assertEquals("pt", AiText.language("3 x", "pt"))
        val line = AiText.logLine("notas-1", Action.ORGANIZE, 1, list.length, AiText.Reply(Status.SUCCESS, "Lista secreta", "rules", trackingId = "arka-9"), 40)
        assertTrue("request=notas-1" in line && "op=organize" in line && "status=SUCCESS" in line && "engine=rules" in line && "tracking=arka-9" in line)
        assertFalse("papa" in line.lowercase() || "secreta" in line)
    }

    @Test fun theCauseOnlyWhenArkaSaysOne() {
        fun cause(status: String, message: String?) = AiText.cause(AiText.reply(org.json.JSONObject().put("status", status).put("message", message ?: org.json.JSONObject.NULL).toString()))
        assertEquals(AiText.Cause.OPEN_ARKA, cause("NO_MODEL_AVAILABLE", "open_arka"))
        assertEquals(AiText.Cause.UNFINISHED, cause("MODEL_ERROR", "native"))
        // Arka 1.1.2, or a word from a newer one: the status alone.
        for (m in listOf("no_engine", "OPEN_ARKA", null)) assertEquals(null, cause("NO_MODEL_AVAILABLE", m))
        assertEquals(null, cause("MODEL_ERROR", null))
        assertEquals(null, cause("QUOTA_EXCEEDED", "busy"))
    }
}
