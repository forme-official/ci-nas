package com.formeofficial.ciunas.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.formeofficial.ciunas.widget.StampWidget
import kotlin.concurrent.thread

/** Wake-ups set with Android, so things happen on time while Ciúnas is closed. */
object Alarms {
    const val SCHEDULE = "com.formeofficial.ciunas.SCHEDULE"
    const val REMINDER = "com.formeofficial.ciunas.REMINDER"
    const val AGAIN = "com.formeofficial.ciunas.AGAIN"
    const val NEW_DAY = "com.formeofficial.ciunas.NEW_DAY"
    const val MINUTES = "minutes"

    /** On time if Android allows it, otherwise as near as Android gives. */
    fun setExact(context: Context, action: String, at: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        try {
            if (Schedule.canStartOnTime(context)) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context, action))
                return
            }
        } catch (_: SecurityException) {
            // Switched off a moment ago.
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context, action))
    }

    /** Within ten minutes of the time, and only while the phone is awake. Uses very little battery. */
    fun setLoose(context: Context, action: String, at: Long) =
        context.getSystemService(AlarmManager::class.java)
            .setWindow(AlarmManager.RTC, at, 10 * 60_000L, intent(context, action))

    fun cancel(context: Context, action: String) =
        context.getSystemService(AlarmManager::class.java).cancel(intent(context, action))

    fun intent(context: Context, action: String, minutes: Int = 0): PendingIntent =
        PendingIntent.getBroadcast(
            context, minutes,
            Intent(context, WakeReceiver::class.java).setAction(action).putExtra(MINUTES, minutes),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

/**
 * Woken by the alarms above, by a button on a reminder, and by Android when the
 * phone restarts, Ciúnas is updated, or the clock changes. Puts everything right.
 */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val waiting = goAsync()
        thread {
            try {
                // Notes the clock when the phone is switched on, so a later change is noticed.
                ClockShift.now(context)
                when (intent.action) {
                    Alarms.SCHEDULE -> Schedule.sync(context)
                    Alarms.REMINDER -> Reminders.check(context)
                    Alarms.AGAIN -> Reminders.again(context, intent.getIntExtra(Alarms.MINUTES, 0))
                    Alarms.NEW_DAY -> StampWidget.update(context)
                    else -> {
                        Schedule.sync(context)
                        BlockService.sync(context)
                        Reminders.check(context)
                        StampWidget.update(context)
                    }
                }
            } finally {
                waiting.finish()
            }
        }
    }
}
