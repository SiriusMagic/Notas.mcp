package com.zirakusa.notas.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** «Resumen semanal» (off by default): every Monday at 9:00, what was written last week and the tasks still open. */
object Weekly {
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    /** The next Monday 9:00 after [now]. */
    fun next(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val t = Instant.ofEpochMilli(now).atZone(zone)
        var monday = t.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)).with(LocalTime.of(9, 0))
        if (!monday.isAfter(t)) monday = monday.plusWeeks(1)
        return monday.toInstant().toEpochMilli()
    }

    /** Notes edited in the last 7 days (not locked, not in the trash) and open tasks. */
    fun counts(notes: List<Note>, tasks: List<Task>, now: Long): Pair<Int, Int> =
        notes.count { it.deletedAt == null && !it.locked && now - it.updatedAt in 0..WEEK_MS } to tasks.count { !it.done }
}
