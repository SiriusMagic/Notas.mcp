package com.zirakusa.notas

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.core.net.toUri
import com.zirakusa.notas.data.Attachment
import com.zirakusa.notas.data.Links
import com.zirakusa.notas.data.NotesRules
import com.zirakusa.notas.ui.Editing
import com.zirakusa.notas.ui.LinkAction
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.ShareKind
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** «Compartir como PDF / imagen» and «Guardar»: renders the open note, shares it or saves it where the person chooses. */
class Saver(private val context: Context, private val state: NotesState, private val e: Editing,
    private val pdfDoc: (String) -> Unit, private val pngDoc: (String) -> Unit, private val fileDoc: (Pair<String, String>) -> Unit) {
    var pending: (() -> ByteArray?)? = null

    fun render(watermark: Boolean): NoteRender {
        val date = Instant.ofEpochMilli(e.note.updatedAt.takeIf { it > 0 } ?: System.currentTimeMillis()).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
        return NoteRender(context, e.draft.title, date, e.draft.body, e.attachments, state.attachmentDir,
            if (watermark) context.getString(R.string.app_name) else null)
    }

    private fun name(ext: String) = NotesRules.displayTitle(e.note.copy(title = e.draft.title, body = e.draft.body))
        .replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(40).ifEmpty { context.getString(R.string.app_name) } + ".$ext"

    private fun bytes(kind: ShareKind, watermark: Boolean): ByteArray? = java.io.ByteArrayOutputStream().use { out ->
        val ok = if (kind == ShareKind.PDF) render(watermark).writePdf(out)
        else render(watermark).image()?.compress(Bitmap.CompressFormat.PNG, 100, out) ?: false
        if (ok) out.toByteArray() else null
    }

    /** Writes into the app's cache (cleared by Android) and opens the share sheet with a one-time read grant. */
    fun send(kind: ShareKind, watermark: Boolean) {
        val data = bytes(kind, watermark) ?: return toast(R.string.too_long)
        val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val file = File(dir, name(if (kind == ShareKind.PDF) "pdf" else "png")).apply { writeBytes(data) }
        val intent = Intent(Intent.ACTION_SEND).setType(if (kind == ShareKind.PDF) "application/pdf" else "image/png")
            .putExtra(Intent.EXTRA_STREAM, NoteFiles.uri(context, file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, null))
    }

    fun save(kind: ShareKind, watermark: Boolean) {
        pending = { bytes(kind, watermark) }
        if (kind == ShareKind.PDF) pdfDoc(name("pdf")) else pngDoc(name("png"))
    }

    fun export(a: Attachment) {
        val f = File(state.attachmentDir, a.file)
        pending = { f.takeIf { it.isFile }?.readBytes() }
        fileDoc((if (f.extension == "png") "image/png" else if (a.kind == Attachment.Kind.AUDIO) "audio/mp4" else "image/jpeg") to f.name)
    }

    fun written(uri: Uri?) {
        val make = pending ?: return
        pending = null
        if (uri == null) return
        val data = make() ?: return toast(R.string.too_long)
        runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(data) } }
            .onSuccess { toast(R.string.saved) }.onFailure { toast(R.string.save_failed) }
    }

    private fun toast(res: Int) = Toast.makeText(context, res, Toast.LENGTH_SHORT).show()
}

@Composable fun rememberSaver(context: Context, state: NotesState, e: Editing): Saver {
    val holder = remember { arrayOfNulls<Saver>(1) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { holder[0]?.written(it) }
    val png = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { holder[0]?.written(it) }
    val any = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { holder[0]?.written(it) }
    return remember(e) { Saver(context, state, e, pdf::launch, png::launch) { any.launch(it.second) }.also { holder[0] = it } }
}

/** What a tap on a detected link does: other apps open, call or write; Notas itself never goes online. */
fun openLink(context: Context, link: Links.Link, action: LinkAction) {
    val intent = when (action) {
        LinkAction.COPY -> {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(link.value, link.value))
            return
        }
        LinkAction.OPEN -> Intent(Intent.ACTION_VIEW, if (link.kind == Links.Kind.EMAIL) "mailto:${link.value}".toUri() else link.value.toUri())
        LinkAction.CALL -> Intent(Intent.ACTION_DIAL, "tel:${link.value}".toUri())
        LinkAction.MESSAGE -> Intent(Intent.ACTION_SENDTO, if (link.kind == Links.Kind.EMAIL) "mailto:${link.value}".toUri() else "smsto:${link.value}".toUri())
        LinkAction.CONTACT -> Intent(Intent.ACTION_INSERT).setType(ContactsContract.Contacts.CONTENT_TYPE).apply {
            if (link.kind == Links.Kind.EMAIL) putExtra(ContactsContract.Intents.Insert.EMAIL, link.value)
            else putExtra(ContactsContract.Intents.Insert.PHONE, link.value)
        }
    }
    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { Toast.makeText(context, R.string.no_app, Toast.LENGTH_SHORT).show() }
}
