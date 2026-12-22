package com.zirakusa.notas.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zirakusa.notas.data.AudioMath
import java.io.File

/** What records and plays sound on the phone (MediaRecorder and MediaPlayer in the app; a fake in tests). */
interface AudioEngine {
    /** Starts recording into [file]; false when the microphone is busy (a call, another app) or missing. */
    fun start(file: File): Boolean = false
    /** The microphone's level now, 0–32767. */
    fun amplitude(): Int = 0
    /** Stops and keeps the file; false when nothing usable was recorded. */
    fun stop(): Boolean = false
    fun cancel() = Unit
    /** Length of a sound file in ms (0 when it cannot be read). */
    fun durationOf(file: File): Long = 0
}

/**
 * «Grabar»: one recording at a time, with its clock and wave. [tick] is called by the screen every ~100 ms while
 * recording; at [AudioMath.MAX_MS] the recording stops by itself and is kept.
 */
class Recorder(private val engine: AudioEngine, private val newFile: () -> File, private val clock: () -> Long = System::currentTimeMillis) {
    var recording by mutableStateOf(false); private set
    var elapsed by mutableLongStateOf(0L); private set
    var levels by mutableStateOf(emptyList<Float>()); private set
    var failed by mutableStateOf(false); private set
    private var file: File? = null
    private var since = 0L

    fun start(): Boolean {
        if (recording) return true
        val f = newFile()
        failed = !engine.start(f)
        if (failed) { f.delete(); return false }
        file = f; since = clock(); elapsed = 0; levels = emptyList(); recording = true
        return true
    }

    /** Called while recording; returns the finished recording when the time limit was reached. */
    fun tick(): Pair<File, Long>? {
        if (!recording) return null
        elapsed = clock() - since
        levels = (levels + AudioMath.level(engine.amplitude())).takeLast(120)
        return if (elapsed >= AudioMath.MAX_MS) stop() else null
    }

    /** «Guardar»: the file and its length, or null when nothing was recorded. */
    fun stop(): Pair<File, Long>? {
        val f = file ?: return null
        recording = false; file = null
        val ok = engine.stop()
        val length = engine.durationOf(f).takeIf { it > 0 } ?: (clock() - since)
        if (!ok || !f.exists() || f.length() == 0L) { f.delete(); return null }
        return f to length
    }

    /** «Descartar»: nothing is kept. */
    fun cancel() {
        val f = file ?: return
        recording = false; file = null
        engine.cancel(); f.delete()
    }
}
