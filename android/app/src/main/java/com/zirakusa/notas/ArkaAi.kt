package com.zirakusa.notas

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.net.toUri
import com.zirakusa.notas.ui.AiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * ✦ «Generar»: the request goes to Arka's text provider (`<Arka>.text`, `transform_text`), protected by the family's
 * ACT permission and Arka's signature check. The binder call waits on its own thread: the screen never waits, and a
 * timeout or «Cancelar» stops waiting at once (Arka is told with `cancel`). Arka Prueba answers when Arka isn't there.
 */
class ArkaAi(context: Context) : AiClient {
    private val app = context.applicationContext
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override suspend fun transform(request: String): String? =
        io.async { call(TRANSFORM, request)?.getString(RESPONSE) }.await()

    override fun cancel(requestId: String) {
        io.launch { call(CANCEL, requestId) }
    }

    override fun openArka() {
        val open = AUTHORITIES.firstNotNullOfOrNull { app.packageManager.getLaunchIntentForPackage(it.removeSuffix(".text")) } ?: return
        runCatching { app.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    override fun log(line: String) {
        Log.i("NotasAi", line)
    }

    private fun call(method: String, arg: String): Bundle? {
        val authority = AUTHORITIES.firstOrNull { app.packageManager.resolveContentProvider(it, 0) != null } ?: return null
        return try {
            app.contentResolver.call("content://$authority".toUri(), method, arg, null)
        } catch (_: SecurityException) {
            // Arka with another signature, or the family permission not granted: never shown as «no model».
            Bundle().apply { putString(RESPONSE, JSONObject().put("status", "PERMISSION_DENIED").toString()) }
        } catch (_: Exception) {
            null                                                          // Arka closed or restarted meanwhile
        }
    }

    companion object {
        val AUTHORITIES = listOf("com.zirakusa.gatewayhub.text", "com.zirakusa.gatewayhub.prueba.text")
        private const val TRANSFORM = "transform_text"
        private const val CANCEL = "cancel"
        private const val RESPONSE = "response"
    }
}
