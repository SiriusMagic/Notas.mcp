package com.zirakusa.notas

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import com.zirakusa.notas.data.AudioMath
import com.zirakusa.notas.ui.AudioEngine
import java.io.File

/** Voice notes with the phone's MediaRecorder (AAC in .m4a, kept in the app's private folder) and MediaPlayer. */
class PhoneAudio(private val context: Context) : AudioEngine {
    private var recorder: MediaRecorder? = null

    override fun start(file: File): Boolean = runCatching {
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioEncodingBitRate(96_000)
        r.setAudioSamplingRate(44_100)
        r.setMaxDuration(AudioMath.MAX_MS.toInt())
        r.setOutputFile(file.path)
        r.prepare()
        r.start()
        recorder = r
        true
    }.getOrElse { recorder?.release(); recorder = null; false }

    override fun amplitude(): Int = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)

    override fun stop(): Boolean {
        val r = recorder ?: return false
        recorder = null
        return runCatching { r.stop(); true }.getOrDefault(false).also { r.release() }
    }

    override fun cancel() { recorder?.let { runCatching { it.stop() }; it.release() }; recorder = null }

    override fun durationOf(file: File): Long = Companion.durationOf(file)

    companion object {
        fun durationOf(file: File): Long = runCatching {
            MediaMetadataRetriever().run {
                try { setDataSource(file.path); extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L } finally { release() }
            }
        }.getOrDefault(0L)
    }
}

/** One recording playing at a time (a new one stops the last). */
object Playback {
    private var player: MediaPlayer? = null
    var file: File? = null; private set

    fun play(f: File, from: Int = 0): Boolean {
        if (file != f) stop()
        val p = player ?: runCatching { MediaPlayer().apply { setDataSource(f.path); prepare() } }.getOrNull() ?: return false
        player = p; file = f
        p.setOnCompletionListener { it.seekTo(0) }
        if (from > 0) p.seekTo(from)
        p.start()
        return true
    }

    fun pause() { runCatching { player?.pause() } }
    fun seek(ms: Int) { runCatching { player?.seekTo(ms) } }
    fun playing(f: File) = file == f && runCatching { player?.isPlaying == true }.getOrDefault(false)
    fun position(f: File) = if (file == f) runCatching { player?.currentPosition ?: 0 }.getOrDefault(0) else 0
    fun stop() { runCatching { player?.release() }; player = null; file = null }
}
