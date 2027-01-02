package com.formeofficial.ciunas.core

import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings

/** The two things Android has to allow before Ciúnas can block apps. */
object Permissions {
    /** Lets Ciúnas see which app is open. */
    fun canSeeOpenApp(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val op = AppOpsManager.OPSTR_GET_USAGE_STATS
        @Suppress("DEPRECATION") // The new call needs Android 10.
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(op, Process.myUid(), context.packageName)
        } else {
            ops.checkOpNoThrow(op, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Lets Ciúnas show its screen over a blocked app. */
    fun canCoverApps(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun allAllowed(context: Context): Boolean = canSeeOpenApp(context) && canCoverApps(context)

    fun askToSeeOpenApp(context: Context) = open(context, Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun askToCoverApps(context: Context) = open(context, Settings.ACTION_MANAGE_OVERLAY_PERMISSION)

    /** Opens the page for Ciúnas itself, or the full list on phones without one. */
    private fun open(context: Context, action: String) {
        val page = Intent(action, Uri.parse("package:${context.packageName}"))
        try {
            context.startActivity(page)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(action))
        }
    }
}
