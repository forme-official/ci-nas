package com.formeofficial.ciunas.core

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** Everything Ciúnas remembers. Kept in the app's private storage on this phone only. */
class Store(context: Context) {
    val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("ciunas", Context.MODE_PRIVATE)

    var setupDone: Boolean
        get() = prefs.getBoolean("setupDone", false)
        set(value) = prefs.edit { putBoolean("setupDone", value) }

    /** Package names of the apps the user chose to block. */
    var chosenApps: Set<String>
        get() = prefs.getStringSet("chosenApps", emptySet()).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet("chosenApps", value) }

    /** The block running now. Written straight away: a restart must not lose or undo it. */
    var block: Block
        get() = Block(
            startedAt = prefs.getLong("blockStartedAt", 0),
            endsAt = prefs.getLong("blockEndsAt", 0),
            breakEndsAt = prefs.getLong("breakEndsAt", 0),
            scheduleEndsAt = prefs.getLong("scheduleEndsAt", 0),
        )
        set(value) = prefs.edit(commit = true) {
            putLong("blockStartedAt", value.startedAt)
            putLong("blockEndsAt", value.endsAt)
            putLong("breakEndsAt", value.breakEndsAt)
            putLong("scheduleEndsAt", value.scheduleEndsAt)
        }

    /** Finished blocks: start and stop times only, for Activity. */
    var sessions: List<Session>
        get() = Sessions.decode(prefs.getString("sessions", null))
        set(value) = prefs.edit(commit = true) { putString("sessions", Sessions.encode(value)) }

    var pairedTags: List<PairedTag>
        get() = PairedTags.decode(prefs.getString("pairedTags", null))
        set(value) = prefs.edit(commit = true) { putString("pairedTags", PairedTags.encode(value)) }

    // Settings

    /** Chosen on Home before starting. 0 means no timer: only the Ciúnas stops it. */
    var timerMinutes: Int
        get() = prefs.getInt("timerMinutes", 0)
        set(value) = prefs.edit { putInt("timerMinutes", value) }

    /** 0 means breaks are off. */
    var breakMinutes: Int
        get() = prefs.getInt("breakMinutes", 0)
        set(value) = prefs.edit { putInt("breakMinutes", value) }

    /** Makes whoever deletes an app during a block wait first. On unless switched off. */
    var slowDeleting: Boolean
        get() = prefs.getBoolean("slowDeleting", true)
        set(value) = prefs.edit { putBoolean("slowDeleting", value) }

    // Emergency unblocks

    var freeUnblocksOn: Boolean
        get() = prefs.getBoolean("freeUnblocksOn", true)
        set(value) = prefs.edit { putBoolean("freeUnblocksOn", value) }

    var unblocks: EmergencyUnblocks
        get() = EmergencyUnblocks(
            month = prefs.getString("emergencyMonth", null).orEmpty(),
            used = prefs.getInt("emergencyUsed", 0),
        )
        set(value) = prefs.edit(commit = true) {
            putString("emergencyMonth", value.month)
            putInt("emergencyUsed", value.used)
        }

    /** Bought ones not used yet. Unlike the free ones, they do not run out each month. */
    var bought: BoughtUnblocks
        get() = BoughtUnblocks(
            left = prefs.getInt("boughtLeft", 0),
            added = prefs.getString("boughtAdded", null).orEmpty().split("\n").filter { it.isNotEmpty() },
        )
        set(value) = prefs.edit(commit = true) {
            putInt("boughtLeft", value.left)
            putString("boughtAdded", value.added.joinToString("\n"))
        }

    /** True from pressing Buy until the purchase is settled, so a late one is picked up. */
    var purchaseOpen: Boolean
        get() = prefs.getBoolean("purchaseOpen", false)
        set(value) = prefs.edit(commit = true) { putBoolean("purchaseOpen", value) }

    // Schedule

    var scheduleOn: Boolean
        get() = prefs.getBoolean("scheduleOn", false)
        set(value) = prefs.edit(commit = true) { putBoolean("scheduleOn", value) }

    var scheduleTimes: ScheduleTimes
        get() = ScheduleTimes(
            start = prefs.getInt("scheduleStart", 22 * 60 + 30),
            end = prefs.getInt("scheduleEnd", 7 * 60),
            days = prefs.getStringSet("scheduleDays", null)?.map { it.toInt() }?.toSet() ?: (1..7).toSet(),
        )
        set(value) = prefs.edit(commit = true) {
            putInt("scheduleStart", value.start)
            putInt("scheduleEnd", value.end)
            putStringSet("scheduleDays", value.days.map { it.toString() }.toSet())
        }

    /** Times that began before this are left alone, so switching it on never blocks straight away. */
    var scheduleSavedAt: Long
        get() = prefs.getLong("scheduleSavedAt", 0)
        set(value) = prefs.edit(commit = true) { putLong("scheduleSavedAt", value) }

    /** The last scheduled time already started, so it is not started again after an early stop. */
    var scheduleLastStart: Long
        get() = prefs.getLong("scheduleLastStart", 0)
        set(value) = prefs.edit(commit = true) { putLong("scheduleLastStart", value) }

    var scheduleVideoSeen: Boolean
        get() = prefs.getBoolean("scheduleVideoSeen", false)
        set(value) = prefs.edit { putBoolean("scheduleVideoSeen", value) }

    // Reminders. Never any usage: only the setting, and the day one was last shown.

    var remindersOn: Boolean
        get() = prefs.getBoolean("remindersOn", false)
        set(value) = prefs.edit(commit = true) { putBoolean("remindersOn", value) }

    var reminderMinutes: Int
        get() = prefs.getInt("reminderMinutes", Reminders.DEFAULT_MINUTES)
        set(value) = prefs.edit(commit = true) { putInt("reminderMinutes", value) }

    /** When reminders were last switched on or changed. Time before that is not counted. */
    var remindersFrom: Long
        get() = prefs.getLong("remindersFrom", 0)
        set(value) = prefs.edit(commit = true) { putLong("remindersFrom", value) }

    /** The day (since 1970) the daily reminder was last shown. */
    var reminderDay: Long
        get() = prefs.getLong("reminderDay", 0)
        set(value) = prefs.edit(commit = true) { putLong("reminderDay", value) }

    /** "Remind me in…": when it was pressed and for how many minutes, or 0. */
    var againFrom: Long
        get() = prefs.getLong("againFrom", 0)
        set(value) = prefs.edit(commit = true) { putLong("againFrom", value) }
    var againMinutes: Int
        get() = prefs.getInt("againMinutes", 0)
        set(value) = prefs.edit(commit = true) { putInt("againMinutes", value) }

    // Stamps

    var cards: List<StampCard>
        get() = StampCards.decode(prefs.getString("stampCards", null))
        set(value) = prefs.edit(commit = true) { putString("stampCards", StampCards.encode(value)) }

    /** The last "won back" number shown, so it can roll up from there next time. */
    var wonBackShown: Long
        get() = prefs.getLong("wonBackShown", 0)
        set(value) = prefs.edit { putLong("wonBackShown", value) }
}
