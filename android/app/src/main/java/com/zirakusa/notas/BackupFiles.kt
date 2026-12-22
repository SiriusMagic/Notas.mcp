package com.zirakusa.notas

import com.zirakusa.notas.data.Backup
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The backup file: a ZIP with `notas.json` and the attachments under `files/`. Written to and read from wherever the
 * person chose with the system file picker (no storage permission). Reading never writes outside its own folder:
 * only plain file names are taken (see [Backup.safeName]) and the size is limited.
 */
object BackupFiles {
    /** At most 2 GB unpacked, so a broken or hostile file cannot fill the phone. */
    private const val MAX_BYTES = 2L shl 30
    const val JSON_TOO_BIG = "notas.json too big"
    const val FILES_TOO_BIG = "files too big"

    /** What to tell the person when reading a backup failed. */
    enum class Problem { JSON_TOO_BIG, FILES_TOO_BIG, UNREADABLE }
    fun problem(error: Throwable?): Problem = when ((error as? Backup.Invalid)?.message) {
        JSON_TOO_BIG -> Problem.JSON_TOO_BIG; FILES_TOO_BIG -> Problem.FILES_TOO_BIG; else -> Problem.UNREADABLE
    }

    /** «notas.json» is read into memory: at most 50 MB (far more than 100 000 notes of text). */
    const val MAX_JSON_BYTES = 50 * 1024 * 1024

    /** Writes [content] with the files it names from [dir]. Returns the bytes written. */
    fun write(out: OutputStream, content: Backup.Content, dir: File): Long {
        val counting = Counting(out)
        ZipOutputStream(counting).use { zip ->
            zip.putNextEntry(ZipEntry(Backup.JSON_NAME)); zip.write(Backup.encode(content).toByteArray()); zip.closeEntry()
            content.files.distinct().filter(Backup::safeName).map { File(dir, it) }.filter { it.isFile }.forEach { f ->
                zip.putNextEntry(ZipEntry(Backup.FILES_DIR + f.name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
            }
        }
        return counting.count
    }

    /** Reads one entry, stopping with [Backup.Invalid] («notas.json too big») past [MAX_JSON_BYTES]. */
    internal fun readCapped(input: InputStream, max: Int = MAX_JSON_BYTES): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (out.size() + n > max) throw Backup.Invalid(JSON_TOO_BIG)
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** Reads a backup into [tmp] (emptied first): the content, with its files in [tmp]. Throws [Backup.Invalid]. */
    fun read(input: InputStream, tmp: File, maxBytes: Long = MAX_BYTES): Backup.Content {
        tmp.deleteRecursively(); tmp.mkdirs()
        var json: String? = null
        var total = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                when {
                    name == Backup.JSON_NAME -> json = readCapped(zip).also { total += it.size }.toString(Charsets.UTF_8)
                    name.startsWith(Backup.FILES_DIR) && Backup.safeName(name.removePrefix(Backup.FILES_DIR)) -> {
                        File(tmp, name.removePrefix(Backup.FILES_DIR)).outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = zip.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > maxBytes) throw Backup.Invalid(FILES_TOO_BIG)
                                out.write(buf, 0, n)
                            }
                        }
                    }
                }
            }
        }
        return Backup.decode(json ?: throw Backup.Invalid("no notas.json"))
    }

    /** Copies the backup's files that exist in [tmp] into [dir] with new names. Returns old name → new name. */
    fun adopt(tmp: File, dir: File, names: Collection<String>): Map<String, String> = names.distinct().filter(Backup::safeName).mapNotNull { name ->
        val from = File(tmp, name).takeIf { it.isFile } ?: return@mapNotNull null
        val to = File(dir, "${UUID.randomUUID()}.${from.extension.take(5).ifEmpty { "bin" }}")
        from.copyTo(to)
        name to to.name
    }.toMap()

    private class Counting(private val out: OutputStream) : OutputStream() {
        var count = 0L
        override fun write(b: Int) { out.write(b); count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); count += len }
        override fun flush() = out.flush()
        override fun close() = out.close()
    }
}
