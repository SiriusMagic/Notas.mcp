package com.zirakusa.notas

import com.zirakusa.notas.data.AudioMath
import com.zirakusa.notas.data.Note
import com.zirakusa.notas.data.Task
import com.zirakusa.notas.data.Weekly
import com.zirakusa.notas.ui.AudioEngine
import com.zirakusa.notas.ui.Recorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Voice notes (clock, level bars, the recorder with a fake microphone) and the weekly summary. */
class AudioAndWeeklyTest {
    @get:Rule val tmp = TemporaryFolder()

    /** A microphone that writes a few bytes, or fails to start. */
    private class FakeMic(val works: Boolean = true) : AudioEngine {
        var file: File? = null
        var cancelled = false
        override fun start(file: File): Boolean { if (!works) return false; this.file = file; file.writeText("aac"); return true }
        override fun amplitude() = 16_000
        override fun stop() = true
        override fun cancel() { cancelled = true }
        override fun durationOf(file: File) = 0L
    }

    @Test fun clockAndLevels() {
        assertEquals("00:00", AudioMath.clock(0))
        assertEquals("01:05", AudioMath.clock(65_000))
        assertEquals("1:00:00", AudioMath.clock(3_600_000))
        assertEquals(0f, AudioMath.level(-5))
        assertEquals(1f, AudioMath.level(40_000))
        assertEquals(listOf(0f, 0f, 0.5f), AudioMath.bars(listOf(0.5f), 3))
        assertEquals(listOf(0.2f, 0.3f), AudioMath.bars(listOf(0.1f, 0.2f, 0.3f), 2))
    }

    @Test fun recordsKeepsAndStopsAtTheLimit() {
        var now = 1_000L
        val mic = FakeMic()
        val r = Recorder(mic, { File(tmp.root, "a.m4a") }) { now }
        assertTrue(r.start()); assertTrue(r.recording)
        now += 4_000; assertNull(r.tick())
        assertEquals(4_000, r.elapsed); assertEquals(1, r.levels.size)
        val (file, length) = r.stop()!!
        assertEquals("a.m4a", file.name); assertEquals(4_000, length); assertFalse(r.recording)

        val auto = Recorder(mic, { File(tmp.root, "b.m4a") }) { now }
        auto.start(); now += AudioMath.MAX_MS
        assertEquals("b.m4a", auto.tick()!!.first.name)                     // 30 minutes: stops by itself and keeps it
    }

    @Test fun cancelAndBrokenMicrophoneKeepNothing() {
        val mic = FakeMic()
        val r = Recorder(mic, { File(tmp.root, "c.m4a") })
        r.start(); r.cancel()
        assertTrue(mic.cancelled); assertFalse(File(tmp.root, "c.m4a").exists())
        val broken = Recorder(FakeMic(works = false), { File(tmp.root, "d.m4a") })
        assertFalse(broken.start()); assertTrue(broken.failed); assertNull(broken.stop())
    }

    @Test fun weeklySummary() {
        val utc = ZoneOffset.UTC
        val wednesday = LocalDateTime.of(2026, 12, 16, 15, 0).toInstant(utc).toEpochMilli()
        assertEquals(LocalDateTime.of(2026, 12, 21, 9, 0).toInstant(utc).toEpochMilli(), Weekly.next(wednesday, utc))
        val mondayAtNine = LocalDateTime.of(2026, 12, 21, 9, 0).toInstant(utc).toEpochMilli()
        assertEquals(LocalDateTime.of(2026, 12, 28, 9, 0).toInstant(utc).toEpochMilli(), Weekly.next(mondayAtNine, utc))
        val day = 86_400_000L
        val notes = listOf(
            Note(id = 1, updatedAt = wednesday - day), Note(id = 2, updatedAt = wednesday - 10 * day),
            Note(id = 3, updatedAt = wednesday, locked = true), Note(id = 4, updatedAt = wednesday, deletedAt = wednesday),
        )
        val tasks = listOf(Task(text = "a"), Task(text = "b", done = true))
        assertEquals(1 to 1, Weekly.counts(notes, tasks, wednesday))
    }
}
