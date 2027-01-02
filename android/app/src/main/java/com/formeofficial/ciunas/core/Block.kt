package com.formeofficial.ciunas.core

import android.content.Context
import com.formeofficial.ciunas.widget.StampWidget

/** The block running now. Times are in milliseconds; 0 means not set. */
data class Block(
    val startedAt: Long = 0,
    /** When it ends by itself, if a timer or the schedule set one. */
    val endsAt: Long = 0,
    val breakEndsAt: Long = 0,
    /** Set while a scheduled block is running, to the schedule's end time. */
    val scheduleEndsAt: Long = 0,
) {
    /** On, including during a break. */
    val isOn: Boolean get() = startedAt > 0

    fun isOnBreak(now: Long): Boolean = isOn && breakEndsAt > now

    fun isScheduled(now: Long): Boolean = isOn && scheduleEndsAt > now

    /** What it should be at this moment: over, if its time has run out, or back from a break. */
    fun at(now: Long): Block = when {
        !isOn -> this
        endsAt in 1..now -> Block()
        breakEndsAt in 1..now -> copy(breakEndsAt = 0)
        else -> this
    }

    /**
     * With a schedule that runs until [end]. A block already running carries on,
     * and its timer may not end before the schedule does.
     */
    fun withSchedule(end: Long, now: Long): Block =
        if (isOn) copy(endsAt = if (endsAt in 1 until end) end else endsAt, scheduleEndsAt = end)
        else Block(startedAt = now, endsAt = end, scheduleEndsAt = end)
}

/**
 * Starts, pauses and stops blocking, and finishes timers and breaks. Safe to
 * call from anywhere: the screens, the service and Android's alarms all use it.
 */
object BlockControl {
    /** Starts blocking now. 0 minutes means no timer. */
    @Synchronized
    fun start(context: Context, timerMinutes: Int, now: Long = System.currentTimeMillis()) {
        val store = Store(context)
        if (store.block.at(now).isOn) return
        save(context, Block(now, endsAt = if (timerMinutes > 0) now + timerMinutes * MINUTE else 0))
    }

    @Synchronized
    fun startScheduled(context: Context, end: Long, now: Long) =
        save(context, Store(context).block.withSchedule(end, now))

    /** Ends the block completely: with a Ciúnas, an emergency unblock, or the timer. */
    @Synchronized
    fun stop(context: Context, at: Long = System.currentTimeMillis()) {
        val store = Store(context)
        val block = store.block
        if (!block.isOn) return
        if (at > block.startedAt) {
            store.sessions = Sessions.add(store.sessions, Session(block.startedAt, at))
        }
        save(context, Block())
    }

    /** Lifts the block for a set time. It comes back by itself. */
    @Synchronized
    fun startBreak(context: Context, minutes: Int, now: Long = System.currentTimeMillis()) {
        val block = Store(context).block.at(now)
        if (minutes <= 0 || !block.isOn || block.isOnBreak(now)) return
        save(context, block.copy(breakEndsAt = now + minutes * MINUTE))
    }

    /** Ends a block whose time has run out, and a break that is over. */
    @Synchronized
    fun reconcile(context: Context, now: Long = System.currentTimeMillis()) {
        val block = Store(context).block
        val next = block.at(now)
        when {
            next == block -> return
            next.isOn -> save(context, next)
            // The time it was due to end, which may be while the phone was asleep.
            else -> stop(context, at = block.endsAt)
        }
    }

    private fun save(context: Context, block: Block) {
        Store(context).block = block
        BlockService.sync(context)
        StampWidget.update(context)
    }

    private const val MINUTE = 60_000L
}
