package com.formeofficial.ciunas.core

import org.json.JSONArray
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** One finished block. Only its start and stop times are kept, never which apps were used. */
data class Session(val start: Long, val end: Long) {
    val length: Long get() = end - start

    /** How much of it falls between two times. */
    fun overlap(from: Long, to: Long): Long = (minOf(end, to) - maxOf(start, from)).coerceAtLeast(0)
}

object Sessions {
    private const val KEEP = 60 * 24 * 60 * 60 * 1000L

    /** Adds one and drops any older than 60 days. Activity only shows the last 4 weeks. */
    fun add(all: List<Session>, new: Session): List<Session> =
        (all + new).filter { it.end > new.end - KEEP }.sortedBy { it.start }

    fun encode(all: List<Session>): String =
        JSONArray(all.map { JSONArray(listOf(it.start, it.end)) }).toString()

    fun decode(text: String?): List<Session> {
        val list = JSONArray(text ?: return emptyList())
        return (0 until list.length()).map {
            val times = list.getJSONArray(it)
            Session(times.getLong(0), times.getLong(1))
        }
    }
}

/** The Activity numbers, worked out from the finished blocks and the one running now. */
class ActivityStats(
    finished: List<Session>,
    runningSince: Long,
    now: Long,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    class Day(val date: LocalDate, val blocked: Long, val isToday: Boolean, val isFuture: Boolean)

    /** A row in "Recent sessions". The running one is marked. */
    class Recent(val session: Session, val isRunning: Boolean)

    private val running = if (runningSince in 1 until now) Session(runningSince, now) else null
    private val all = finished + listOfNotNull(running)
    val today: LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

    /** Today and the six days before it, so the numbers don't empty every Monday. */
    val sessionsLast7Days: Int
    val timeLast7Days: Long
    val longestLast7Days: Long
    val timeThisMonth: Long = between(today.withDayOfMonth(1), today.plusDays(1))
    val blockedToday: Long = between(today, today.plusDays(1))
    /** Four full weeks, Monday to Sunday, ending with this week. */
    val days: List<Day>
    val recent: List<Recent> = all.sortedByDescending { it.start }.take(5).map { Recent(it, it === running) }

    init {
        val weekAgo = startOf(today.minusDays(6))
        val lastSeven = all.filter { it.end > weekAgo }
        sessionsLast7Days = lastSeven.size
        timeLast7Days = between(today.minusDays(6), today.plusDays(1))
        longestLast7Days = lastSeven.maxOfOrNull { it.length } ?: 0

        val first = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(3)
        days = (0L until 28L).map {
            val day = first.plusDays(it)
            Day(day, between(day, day.plusDays(1)), day == today, day > today)
        }
    }

    private fun startOf(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun between(from: LocalDate, to: LocalDate): Long =
        all.sumOf { it.overlap(startOf(from), startOf(to)) }
}
