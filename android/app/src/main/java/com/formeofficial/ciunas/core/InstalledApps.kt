package com.formeofficial.ciunas.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/** An app the user can choose to block. */
data class InstalledApp(val id: String, val name: String)

object InstalledApps {
    /**
     * Every app with an icon, in name order. Leaves out Ciúnas itself, the Home
     * screen, the phone app and Settings, so nobody can lock themselves out.
     */
    fun load(context: Context): List<InstalledApp> {
        val packages = context.packageManager
        val neverBlock = neverBlock(context)
        return packages.queryIntentActivities(launcherIntent, 0)
            .map { it.activityInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName !in neverBlock }
            .map { InstalledApp(it.packageName, it.applicationInfo.loadLabel(packages).toString()) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    fun isInstalled(context: Context, id: String): Boolean =
        context.packageManager.getLaunchIntentForPackage(id) != null

    private val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    private fun neverBlock(context: Context): Set<String> {
        val packages = context.packageManager
        val system = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            Intent(Intent.ACTION_DIAL),
            Intent(Settings.ACTION_SETTINGS),
        ).mapNotNull {
            packages.resolveActivity(it, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }
        return system.toSet() + context.packageName
    }
}
