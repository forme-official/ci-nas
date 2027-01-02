package com.formeofficial.ciunas.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.formeofficial.ciunas.BlockedActivity
import com.formeofficial.ciunas.MainActivity
import com.formeofficial.ciunas.R

/**
 * Runs only while blocking is on. A few times a second it checks which app is
 * open, and puts the Ciúnas screen over it if it is a blocked one.
 */
class BlockService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val foreground = Foreground()
    private lateinit var store: Store
    private lateinit var usage: UsageStatsManager
    private lateinit var power: PowerManager

    /** Usage events up to here have been read. */
    private var readUpTo = 0L
    private var lastCovered = 0L

    private val check = object : Runnable {
        override fun run() {
            if (!store.isBlocking) {
                stopSelf()
                return
            }
            val screenOn = power.isInteractive
            if (screenOn) coverIfBlocked()
            handler.postDelayed(this, if (screenOn) CHECK_EVERY else CHECK_SCREEN_OFF)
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
        readEvents()
        val now = SystemClock.elapsedRealtime()
        if (foreground.app !in store.chosenApps || now - lastCovered < COVER_AGAIN) return
        lastCovered = now
        startActivity(
            Intent(this, BlockedActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        )
    }

    private fun readEvents() {
        val now = System.currentTimeMillis()
        // The clock was moved back.
        if (readUpTo > now) readUpTo = now
        // Reads a little again each time, as events can arrive late. Replaying is harmless.
        val events = usage.queryEvents(readUpTo - OVERLAP, now) ?: return
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            foreground.apply(event.eventType, event.packageName, event.className)
        }
        readUpTo = now
    }

    private fun notification(): Notification {
        val channel = NotificationChannel(
            CHANNEL, "Blocking is on", NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_lock)
            .setContentTitle("Blocking is on")
            .setContentText("Tap your Ciúnas to stop.")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "blocking"
        private const val NOTIFICATION = 1
        private const val CHECK_EVERY = 300L
        private const val CHECK_SCREEN_OFF = 1_000L
        private const val COVER_AGAIN = 800L
        private const val OVERLAP = 2_000L
        /** On starting, how far back to look for the app that is open now. */
        private const val LOOK_BACK = 60 * 60 * 1_000L

        /** Starts it if blocking is on. Safe to call at any time the app is open. */
        fun sync(context: Context) {
            val service = Intent(context, BlockService::class.java)
            if (Store(context).isBlocking) {
                ContextCompat.startForegroundService(context, service)
            } else {
                context.stopService(service)
            }
        }
    }
}

/** Carries on blocking after the phone restarts or Ciúnas is updated. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> BlockService.sync(context)
        }
    }
}
