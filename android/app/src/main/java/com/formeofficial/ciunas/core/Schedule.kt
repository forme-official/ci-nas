package com.formeofficial.ciunas.core

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** When scheduled blocking starts and ends, in minutes after midnight, and on which days. */
data class ScheduleTimes(
    val start: Int = 22 * 60 + 30,
    val end: Int = 7 * 60,
    /** The days it starts on: 1 is Monday, 7 is Sunday. */
    val days: Set<Int> = (1..7).toSet(),
) {
    /** In minutes, going over midnight if the end is earlier than the start. */
    val length: Int get() = Math.floorMod(end - start, 24 * 60)

    val isValid: Boolean get() = days.isNotEmpty() && length >= 15

    /** The start and end of the scheduled time running at [now], if any. */
    fun window(now: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long>? {
        val today = dayOf(now, zone)
        // One running now began today or, over midnight, yesterday.
        return listOf(today, today.minusDays(1)).firstNotNullOfOrNull { day ->
            window(day, zone)?.takeIf { now >= it.first && now < it.second }
        }
    }

    /** The next time it starts after [now]. */
    fun nextStart(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? =
        (0L..7L).firstNotNullOfOrNull { ahead ->
            window(dayOf(now, zone).plusDays(ahead), zone)?.first?.takeIf { it > now }
        }

    private fun window(day: LocalDate, zone: ZoneId): Pair<Long, Long>? {
        if (day.dayOfWeek.value !in days) return null
        fun at(date: LocalDate, minutes: Int) =
            date.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli()
        return at(day, start) to at(if (end > start) day else day.plusDays(1), end)
    }

    private fun dayOf(time: Long, zone: ZoneId) = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
}

/** One schedule: blocking starts by itself at a set time on chosen days. */
object Schedule {
    /** Starts the block if a scheduled time is running, and sets the alarm for the next one. */
    fun sync(context: Context, now: Long = System.currentTimeMillis()) {
        BlockControl.reconcile(context, now)
        val store = Store(context)
        val times = store.scheduleTimes
        val ready = store.scheduleOn && times.isValid && store.chosenApps.isNotEmpty() &&
            store.pairedTags.isNotEmpty()
        if (!ready) {
            Alarms.cancel(context, Alarms.SCHEDULE)
            return
        }
        val window = times.window(now)
        // After an early stop it stays off until the next one.
        if (window != null && window.first >= store.scheduleSavedAt && window.first != store.scheduleLastStart) {
            store.scheduleLastStart = window.first
            BlockControl.startScheduled(context, window.second, now)
        }
        times.nextStart(now)?.let { Alarms.setExact(context, Alarms.SCHEDULE, it) }
    }

    /** Android has to allow alarms before one can start blocking on time while Ciúnas is closed. */
    fun canStartOnTime(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
}
