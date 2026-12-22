package com.zirakusa.notas

import com.zirakusa.notas.data.Backup
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A backup whose «notas.json» is too big stops with a clear error instead of filling the memory. */
class BackupLimitsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun cappedReadStopsPastTheLimit() {
        assertArrayEquals(ByteArray(10) { 1 }, BackupFiles.readCapped(ByteArrayInputStream(ByteArray(10) { 1 }), max = 10))
        val e = assertThrows(Backup.Invalid::class.java) { BackupFiles.readCapped(ByteArrayInputStream(ByteArray(11)), max = 10) }
        assertEquals("notas.json too big", e.message)
        assertEquals(50 * 1024 * 1024, BackupFiles.MAX_JSON_BYTES)
    }

    @Test fun aHugeNotasJsonIsRefused() {
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry(Backup.JSON_NAME))
                val chunk = ByteArray(1024 * 1024) { ' '.code.toByte() }
                repeat(51) { z.write(chunk) }
                z.closeEntry()
            }
        }.toByteArray()
        val e = assertThrows(Backup.Invalid::class.java) { BackupFiles.read(ByteArrayInputStream(zip), tmp.newFolder("in")) }
        assertEquals("notas.json too big", e.message)
        assertEquals(BackupFiles.Problem.JSON_TOO_BIG, BackupFiles.problem(e))
    }

    @Test fun tooManyAttachmentBytesHaveTheirOwnMessage() {
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry(Backup.JSON_NAME)); z.write("{}".toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry(Backup.FILES_DIR + "a.jpg")); z.write(ByteArray(2000)); z.closeEntry()
            }
        }.toByteArray()
        val e = assertThrows(Backup.Invalid::class.java) { BackupFiles.read(ByteArrayInputStream(zip), tmp.newFolder("cap"), maxBytes = 1000) }
        assertEquals(BackupFiles.Problem.FILES_TOO_BIG, BackupFiles.problem(e))
        assertEquals(BackupFiles.Problem.UNREADABLE, BackupFiles.problem(Backup.Invalid("no notas.json")))
        assertEquals(BackupFiles.Problem.UNREADABLE, BackupFiles.problem(java.io.IOException()))
    }
}
