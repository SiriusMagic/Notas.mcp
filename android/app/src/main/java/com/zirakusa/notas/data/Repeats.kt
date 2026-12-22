package com.zirakusa.notas.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** «Repetir»: when a repeating reminder rings next (pure, tested in RepeatsTest). */
object Repeats {
    /** «Posponer 10 min». */
    const val SNOOZE_MS = 10L * 60 * 1000

    /** The time after [at] for [repeat], at the same hour of the day; null for [Repeat.ONCE]. */
    fun next(at: Long, repeat: Repeat, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val t = Instant.ofEpochMilli(at).atZone(zone)
        val n: ZonedDateTime = when (repeat) {
            Repeat.ONCE -> return null
            Repeat.DAILY -> t.plusDays(1)
            Repeat.WEEKDAYS -> {
                var d = t.plusDays(1)
                while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) d = d.plusDays(1)
                d
            }
            Repeat.WEEKLY -> t.plusWeeks(1)
            Repeat.BIWEEKLY -> t.plusWeeks(2)
            // The 31st becomes the last day of a shorter month, and the next one goes back to the 31st when it can.
            Repeat.MONTHLY -> t.plusMonths(1)
            Repeat.YEARLY -> t.plusYears(1)
        }
        return n.toInstant().toEpochMilli()
    }

    /** The first time of the series that is still to come after [now] ([at] itself when it is in the future). */
    fun upcoming(at: Long, repeat: Repeat, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        var t = at
        var guard = 0
        while (t <= now) {
            t = next(t, repeat, zone) ?: return null
            if (++guard > 100_000) return null
        }
        return t
    }
}
