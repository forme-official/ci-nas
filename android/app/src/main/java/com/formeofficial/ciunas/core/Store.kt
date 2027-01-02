package com.formeofficial.ciunas.core

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** Everything Ciúnas remembers. Kept in the app's private storage on this phone only. */
class Store(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("ciunas", Context.MODE_PRIVATE)

    var setupDone: Boolean
        get() = prefs.getBoolean("setupDone", false)
        set(value) = prefs.edit { putBoolean("setupDone", value) }

    /** Package names of the apps the user chose to block. */
    var chosenApps: Set<String>
        get() = prefs.getStringSet("chosenApps", emptySet()).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet("chosenApps", value) }

    /** When the current block started, or 0 when blocking is off. */
    var blockStartedAt: Long
        get() = prefs.getLong("blockStartedAt", 0)
        // Written straight away: a restart must not lose or undo it.
        set(value) = prefs.edit(commit = true) { putLong("blockStartedAt", value) }

    val isBlocking: Boolean get() = blockStartedAt > 0

    var pairedTags: List<PairedTag>
        get() = PairedTags.decode(prefs.getString("pairedTags", null))
        set(value) = prefs.edit(commit = true) { putString("pairedTags", PairedTags.encode(value)) }

    var unblocks: EmergencyUnblocks
        get() = EmergencyUnblocks(
            month = prefs.getString("emergencyMonth", null).orEmpty(),
            used = prefs.getInt("emergencyUsed", 0),
        )
        set(value) = prefs.edit(commit = true) {
            putString("emergencyMonth", value.month)
            putInt("emergencyUsed", value.used)
        }
}
