package com.formeofficial.ciunas.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.formeofficial.ciunas.MainActivity
import com.formeofficial.ciunas.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Ciúnas?": one gentle reminder a day, after a set time on the chosen apps.
 * Off until the user turns it on.
 *
 * Android already keeps a record of when apps open and close. Ciúnas adds up
 * today's time on the chosen apps from it, decides whether to remind, and
 * forgets it. No usage is saved or sent.
 */
object Reminders {
    val choices = listOf(30, 60, 120, 180)
    val againChoices = listOf(15, 30, 60)
    const val DEFAULT_MINUTES = 60
    private const val CHANNEL = "reminders"
    private const val NOTIFICATION = 2
    private const val MINUTE = 60_000L

    fun label(minutes: Int): String = when {
        minutes < 60 -> "$minutes minutes"
        minutes == 60 -> "1 hour"
        else -> "${minutes / 60} hours"
    }

    /** Reminds if a time has been reached, then sets the next check. Safe to call at any time. */
    fun check(context: Context, now: Long = System.currentTimeMillis()) {
        val store = Store(context)
        val apps = store.chosenApps
        if (!store.remindersOn || apps.isEmpty() || !Permissions.canSeeOpenApp(context)) {
            Alarms.cancel(context, Alarms.REMINDER)
            return
        }
        val zone = ZoneId.systemDefault()
        val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val midnight = startOf(day, zone)
        val limit = store.reminderMinutes * MINUTE
        val again = store.againMinutes.takeIf { it > 0 && store.againFrom >= midnight }

        // How much longer on the apps before there is something to say. Null: nothing more today.
        val left = when {
            store.reminderDay != day.toEpochDay() -> limit - timeOn(context, apps, maxOf(midnight, store.remindersFrom), now)
            again != null -> again * MINUTE - timeOn(context, apps, store.againFrom, now)
            else -> null
        }
        val blocking = store.block.isOn
        val next = when {
            left == null -> startOf(day.plusDays(1), zone) + limit
            // The apps are out of reach already. Look again later.
            left <= 0 && blocking -> now + 15 * MINUTE
            left <= 0 -> {
                if (store.reminderDay != day.toEpochDay()) {
                    store.reminderDay = day.toEpochDay()
                    show(context, "That's ${label(store.reminderMinutes)} on your chosen apps today.")
                } else {
                    show(context, "That's another ${label(store.againMinutes)} on your chosen apps.")
                }
                store.againMinutes = 0
                startOf(day.plusDays(1), zone) + limit
            }
            // It can't be reached any sooner than this.
            else -> now + left.coerceAtLeast(MINUTE)
        }
        Alarms.setLoose(context, Alarms.REMINDER, next)
    }

    /** "Remind me in…": after this many more minutes on the chosen apps, today only. */
    fun again(context: Context, minutes: Int, now: Long = System.currentTimeMillis()) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
        if (minutes !in againChoices) return
        val store = Store(context)
        store.againFrom = now
        store.againMinutes = minutes
        check(context, now)
    }

    private fun startOf(day: LocalDate, zone: ZoneId) = day.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun timeOn(context: Context, apps: Set<String>, from: Long, to: Long): Long {
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(from, to) ?: return 0
        val counter = TimeCounter(apps, from)
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            counter.apply(event.eventType, event.packageName, event.className, event.timeStamp)
        }
        return counter.total(to)
    }

    private fun show(context: Context, text: String) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val reminder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_lock)
            .setContentTitle("Ciúnas?")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(Notification.DEFAULT_SOUND)
        // Android shows three buttons at most. Tapping the reminder itself opens Ciúnas.
        againChoices.forEach {
            reminder.addAction(0, "In $it min", Alarms.intent(context, Alarms.AGAIN, it))
        }
        notifications.notify(NOTIFICATION, reminder.build())
    }
}

/** Adds up the time at least one of the chosen apps was on screen. */
class TimeCounter(private val apps: Set<String>, private val from: Long) {
    private val open = mutableSetOf<Pair<String, String?>>()
    private val seen = mutableSetOf<String>()
    private var since = 0L
    private var total = 0L

    @Suppress("DEPRECATION") // The old names, which older Android versions report.
    fun apply(type: Int, app: String?, screen: String?, at: Long) {
        when (type) {
            UsageEvents.Event.MOVE_TO_FOREGROUND -> if (app in apps) {
                if (open.isEmpty()) since = at
                open += app!! to screen
                seen += app
            }
            UsageEvents.Event.MOVE_TO_BACKGROUND -> if (app in apps) {
                if (open.remove(app!! to screen)) {
                    if (open.isEmpty()) total += at - since
                } else if (app !in seen && open.isEmpty()) {
                    // Already open when the count began.
                    total += at - from
                }
                seen += app
            }
            UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.DEVICE_STARTUP -> {
                if (open.isNotEmpty() && type == UsageEvents.Event.DEVICE_SHUTDOWN) total += at - since
                open.clear()
            }
        }
    }

    fun total(now: Long): Long = total + if (open.isEmpty()) 0 else now - since
}
