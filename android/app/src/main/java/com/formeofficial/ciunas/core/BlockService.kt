package com.formeofficial.ciunas.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.formeofficial.ciunas.BlockedActivity
import com.formeofficial.ciunas.DeletePauseActivity
import com.formeofficial.ciunas.MainActivity
import com.formeofficial.ciunas.R
import com.formeofficial.ciunas.widget.StampWidget
import java.util.Date

/**
 * Runs only while blocking is on. A few times a second it checks which app is
 * open, and puts the Ciúnas screen over it if it is a blocked one. It also ends
 * the block when its timer runs out, and brings it back after a break.
 */
class BlockService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val foreground = Foreground()
    private val newEvents = NewEvents()
    private val probe = NewEvents()
    private lateinit var store: Store
    private lateinit var usage: UsageStatsManager
    private lateinit var power: PowerManager

    /** Usage events up to here have been read. */
    private var readUpTo = 0L
    private var lastCovered = 0L
    private var widgetUpdated = 0L

    private val check = object : Runnable {
        override fun run() {
            BlockControl.reconcile(this@BlockService)
            val block = store.block
            if (!block.isOn) {
                stopSelf()
                return
            }
            val screenOn = power.isInteractive
            val onBreak = block.isOnBreak(System.currentTimeMillis())
            if (screenOn) {
                readEvents()
                if (!onBreak) coverIfBlocked()
                updateWidget()
            }
            handler.postDelayed(this, if (screenOn && !onBreak) CHECK_EVERY else CHECK_SLOWLY)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        usage = getSystemService(UsageStatsManager::class.java)
        power = getSystemService(PowerManager::class.java)
        readUpTo = System.currentTimeMillis() - LOOK_BACK
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION, notification(), type)
        handler.removeCallbacks(check)
        handler.post(check)
        // Android restarts it by itself if it has to close it for memory.
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(check)
        super.onDestroy()
    }

    private fun coverIfBlocked() {
        // The Ciúnas screen is up. If the app opens another screen over it, cover that at once.
        if (foreground.app == packageName) lastCovered = 0L
        val cover = when {
            foreground.app in store.chosenApps -> BlockedActivity::class.java
            foreground.isDeletingApp && store.slowDeleting && !DeletePauseActivity.isDeletingOpen() ->
                DeletePauseActivity::class.java
            else -> return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastCovered < COVER_AGAIN) return
        lastCovered = now
        startActivity(
            Intent(this, cover).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        )
    }

    /** Keeps "25 min to your next stamp" counting down. */
    private fun updateWidget() {
        val now = SystemClock.elapsedRealtime()
        if (now - widgetUpdated < WIDGET_EVERY) return
        widgetUpdated = now
        StampWidget.update(this)
    }

    private fun readEvents() {
        val now = System.currentTimeMillis()
        // The clock was moved back.
        if (readUpTo > now) readUpTo = now
        // Reads the last few seconds again each time, as a busy phone can report an
        // app opening late.
        val events = eventsBetween(readUpTo - OVERLAP, now).toMutableList()
        val shift = ClockShift.now(this)
        if (shift != 0L) {
            // The clock was moved, so the phone may be putting the wrong time on
            // events. Look there too. Android won't read from a time still to come.
            events += eventsBetween(minOf(readUpTo + shift - OVERLAP, now), now + shift + OVERLAP)
        }
        // TEMPORARY, test builds only.
        val wide = eventsBetween(now - 30L * 86_400_000, now + 90L * 86_400_000)
        val fresh = probe.of(wide) { "${it.timeStamp} ${it.eventType} ${it.className}" }
        Log.w("PROBE", "shift=$shift wide=${wide.size} new=${fresh.size} open=${foreground.app}")
        fresh.takeLast(6).filter { it.eventType in 1..2 }.forEach {
            Log.w("PROBE", "  off by ${it.timeStamp - now} ms: ${it.eventType} ${it.className?.substringAfterLast('.')}")
        }
        newEvents.of(events) { "${it.timeStamp} ${it.eventType} ${it.packageName} ${it.className}" }
            .forEach { foreground.apply(it.eventType, it.packageName, it.className) }
        readUpTo = now
    }

    private fun eventsBetween(from: Long, to: Long): List<UsageEvents.Event> {
        val events = usage.queryEvents(from, to) ?: return emptyList()
        return buildList {
            while (events.hasNextEvent()) add(UsageEvents.Event().also(events::getNextEvent))
        }
    }

    private fun notification(): Notification {
        val channel = NotificationChannel(
            CHANNEL, "Blocking is on", NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val block = store.block
        fun time(at: Long) = DateFormat.getTimeFormat(this).format(Date(at))
        val (title, text) = when {
            block.isOnBreak(System.currentTimeMillis()) ->
                "On a break" to "Blocking comes back at ${time(block.breakEndsAt)}."
            block.endsAt > 0 ->
                "Blocking is on" to "Ends by itself at ${time(block.endsAt)}, or tap your Ciúnas."
            else -> "Blocking is on" to "Tap your Ciúnas to stop."
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_lock)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "blocking"
        private const val NOTIFICATION = 1
        private const val CHECK_EVERY = 300L
        private const val CHECK_SLOWLY = 1_000L
        private const val WIDGET_EVERY = 5 * 60 * 1_000L
        private const val COVER_AGAIN = 800L
        private const val OVERLAP = 15_000L
        /** On starting, how far back to look for the app that is open now. */
        private const val LOOK_BACK = 60 * 60 * 1_000L

        /** Starts or updates it if blocking is on, and stops it if not. */
        fun sync(context: Context) {
            val service = Intent(context, BlockService::class.java)
            if (!Store(context).block.isOn) {
                context.stopService(service)
                return
            }
            try {
                ContextCompat.startForegroundService(context, service)
            } catch (error: IllegalStateException) {
                // Android would not allow it from the background. It starts when Ciúnas is next opened.
                Log.w("Ciunas", "Blocking could not start yet", error)
            }
        }
    }
}
