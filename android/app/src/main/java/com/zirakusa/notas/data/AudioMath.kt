package com.zirakusa.notas.data

/** Numbers of the voice recordings: «01:05» and the bars of the wave (pure, tested in AudioMathTest). */
object AudioMath {
    /** Longest recording: 30 minutes (then it stops and is kept). */
    const val MAX_MS = 30L * 60 * 1000

    fun clock(ms: Long): String {
        val s = (ms.coerceAtLeast(0) / 1000)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    }

    /** The microphone's level (MediaRecorder's 0–32767) as 0–1, softened so speech fills the bar. */
    fun level(amplitude: Int): Float = kotlin.math.sqrt(amplitude.coerceIn(0, 32767) / 32767f)

    /** The last [count] levels, padded with silence at the start, for the wave while recording. */
    fun bars(levels: List<Float>, count: Int): List<Float> = List((count - levels.size).coerceAtLeast(0)) { 0f } + levels.takeLast(count)
}
