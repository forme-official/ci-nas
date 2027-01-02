package com.formeofficial.ciunas.core

import android.app.usage.UsageEvents

/**
 * Works out which app is open from Android's usage events.
 *
 * It remembers one thing, in memory only: the app open right now. Nothing is
 * counted, saved or sent.
 */
class Foreground {
    private var screen: Pair<String, String?>? = null

    /** The app that opened last, even if it has since gone behind a permission question. */
    private var lastApp: String? = null

    /** The app on screen, or null if that is not known or nothing is open. */
    val app: String? get() = screen?.first

    /** True while Android asks "Do you want to uninstall this app?". */
    val isDeletingApp: Boolean
        get() = screen?.second?.substringAfterLast('.')?.contains("uninstall", ignoreCase = true) == true

    @Suppress("DEPRECATION") // The old names, which older Android versions report.
    fun apply(type: Int, app: String?, screenName: String?) {
        when (type) {
            UsageEvents.Event.MOVE_TO_FOREGROUND -> if (app != null) {
                // "Allow this app to...?" belongs to the app that is asking.
                if (screenName?.endsWith("GrantPermissionsActivity") != true) lastApp = app
                screen = (lastApp ?: app) to screenName
            }
            // Ignored if another screen has already opened in front.
            UsageEvents.Event.MOVE_TO_BACKGROUND -> if (screen?.second == screenName) {
                if (screen?.first == app || screenName?.endsWith("GrantPermissionsActivity") == true) screen = null
            }
            UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.DEVICE_STARTUP -> {
                screen = null
                lastApp = null
            }
        }
    }
}
