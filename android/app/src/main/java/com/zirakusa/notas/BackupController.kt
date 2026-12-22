package com.zirakusa.notas

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.zirakusa.notas.data.Backup
import com.zirakusa.notas.ui.NotesState
import com.zirakusa.notas.ui.screens.BackupActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/**
 * «Copias locales» on the phone: the system file picker to write or open a backup (no storage permission), the share
 * sheet to send one, «Importar archivos» and the folder cover picture. Registered in [MainActivity.onCreate].
 */
class BackupController(private val activity: FragmentActivity, private val state: NotesState) {
    private var withLocked = false
    private val tmp get() = File(activity.cacheDir, "restore")

    private val create = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let(::write) }
    private val open = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::read) }
    private val import = activity.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) importText(uris) }
    private var coverFor = 0L
    private val cover = activity.registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) activity.lifecycleScope.launch {
            NoteFiles.import(activity, uri, state.attachmentDir)?.let { state.coverFolder(coverFor, 0, it) } ?: toast(R.string.photo_failed)
        }
    }

    val actions = BackupActions(
        create = { locked -> withLocked = locked; create.launch("notas-${LocalDate.now()}.zip") },
        share = ::share,
        open = { open.launch(arrayOf("application/zip", "application/octet-stream")) },
        import = { import.launch(arrayOf("text/plain", "text/markdown", "text/x-markdown", "application/octet-stream")) },
        restore = ::restore,
    )

    fun pickCover(folderId: Long) { coverFor = folderId; cover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    private fun content(locked: Boolean) = state.backupContent(locked, BuildConfig.VERSION_NAME)

    private fun write(uri: Uri) = activity.lifecycleScope.launch {
        val c = content(withLocked)
        val bytes = withContext(Dispatchers.IO) {
            runCatching { activity.contentResolver.openOutputStream(uri)?.use { BackupFiles.write(it, c, state.attachmentDir) } }.getOrNull()
        }
        if (bytes == null) toast(R.string.backup_failed) else { state.backupMade(bytes); toast(R.string.backup_done) }
    }

    /** «Enviar copia»: the file goes to the app's cache (cleared by Android) and the share sheet gets a one-time grant. */
    private fun share(locked: Boolean) = activity.lifecycleScope.launch {
        val c = content(locked)
        val file = withContext(Dispatchers.IO) {
            val dir = File(activity.cacheDir, "backup-share").apply { deleteRecursively(); mkdirs() }
            File(dir, "notas-${LocalDate.now()}.zip").also { f -> runCatching { f.outputStream().use { BackupFiles.write(it, c, state.attachmentDir) } }.onFailure { return@withContext null } }
        } ?: return@launch toast(R.string.backup_failed)
        state.backupMade(file.length())
        val intent = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, NoteFiles.uri(activity, file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        activity.startActivity(Intent.createChooser(intent, null))
    }

    private fun read(uri: Uri) = activity.lifecycleScope.launch {
        val r = withContext(Dispatchers.IO) {
            runCatching { activity.contentResolver.openInputStream(uri)?.use { BackupFiles.read(it, tmp) } }
        }
        val c = r.getOrNull()
        if (c == null) toast(when (BackupFiles.problem(r.exceptionOrNull())) {
            BackupFiles.Problem.JSON_TOO_BIG -> R.string.backup_too_big
            BackupFiles.Problem.FILES_TOO_BIG -> R.string.backup_files_too_big
            BackupFiles.Problem.UNREADABLE -> R.string.backup_failed
        })
        else state.restoring = c
    }

    private fun restore(plan: Backup.Plan) = activity.lifecycleScope.launch {
        val files = withContext(Dispatchers.IO) { BackupFiles.adopt(tmp, state.attachmentDir, Backup.filesOf(plan)) }
        val n = state.restore(plan, files)
        state.restoring = null
        withContext(Dispatchers.IO) { tmp.deleteRecursively() }
        Toast.makeText(activity, activity.resources.getQuantityString(R.plurals.restored, n, n), Toast.LENGTH_SHORT).show()
    }

    /** Each .txt or .md file becomes a note (at most 100 000 characters each). */
    private fun importText(uris: List<Uri>) = activity.lifecycleScope.launch {
        val read = withContext(Dispatchers.IO) {
            uris.take(50).mapNotNull { uri ->
                runCatching {
                    val name = activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null } ?: "Nota"
                    val text = activity.contentResolver.openInputStream(uri)?.use { it.reader().readText().take(100_000) } ?: return@runCatching null
                    name to text
                }.getOrNull()
            }
        }
        val n = read.count { (name, text) -> state.importText(name, text) != null }
        Toast.makeText(activity, activity.resources.getQuantityString(R.plurals.imported, n, n), Toast.LENGTH_SHORT).show()
    }

    private fun toast(res: Int) = Toast.makeText(activity, res, Toast.LENGTH_SHORT).show()
}
