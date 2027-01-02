package com.formeofficial.ciunas.core

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import kotlin.math.abs

/**
 * How far the phone's clock has been moved since the phone was switched on.
 *
 * After the clock is changed, some phones (Android 16) put the wrong time on
 * "this app opened" until they restart: out by as much as the clock moved.
 * Without this, changing the clock would be a way round a block.
 */
object ClockShift {
    /** In milliseconds. 0 if the clock has not been moved, give or take a small correction. */
    fun now(context: Context): Long {
        val saved = context.applicationContext.getSharedPreferences("clock", Context.MODE_PRIVATE)
        val restarts = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val startedAt = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        // First look since the phone was switched on.
        if (!saved.contains("startedAt") || saved.getInt("restarts", -1) != restarts) {
            saved.edit {
                putInt("restarts", restarts)
                putLong("startedAt", startedAt)
            }
            return 0
        }
        val shift = startedAt - saved.getLong("startedAt", startedAt)
        return if (abs(shift) < SMALL) 0 else shift
    }

    private const val SMALL = 2_000L
}

/** Picks out the events that were not there last time. */
class NewEvents {
    private var before = emptySet<String>()

    /** Takes everything read this time, oldest first, and returns what is new. */
    fun <T> of(events: List<T>, name: (T) -> String): List<T> {
        val names = events.map(name)
        val fresh = events.filterIndexed { i, _ -> names[i] !in before }
        before = names.toHashSet()
        return fresh
    }
}
