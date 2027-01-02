package com.formeofficial.ciunas.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.formeofficial.ciunas.AppState
import com.formeofficial.ciunas.BuildConfig
import com.formeofficial.ciunas.Notice
import com.formeofficial.ciunas.R
import com.formeofficial.ciunas.core.EmergencyUnblocks
import com.formeofficial.ciunas.core.PairedTag
import com.formeofficial.ciunas.core.Reminders

/** Settings tab. Most of it is locked while blocking, so it can't be used to get round it. */
@Composable
fun SettingsScreen(
    state: AppState,
    modifier: Modifier,
    openApps: () -> Unit,
    openTags: () -> Unit,
    openAbout: () -> Unit,
    openSchedule: () -> Unit,
    openVideo: () -> Unit,
) {
    val locked = state.isBlocking
    val context = LocalContext.current
    var choosing by remember { mutableStateOf<Choosing?>(null) }
    var confirmFreeOff by remember { mutableStateOf(false) }
    val turnOnReminders = rememberReminderStarter(state)
    // A tap on a locked box says why nothing happens.
    fun unlessLocked(action: () -> Unit) {
        if (locked) state.notice = Notice("Settings", "Locked while blocking is on.") else action()
    }

    ScrollPage(modifier) {
        Text("Settings", style = Look.title, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))

        if (!state.allowed) {
            Column(
                Modifier.fillMaxWidth().card().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    if (!state.canSeeOpenApp) {
                        "Ciúnas needs usage access to see when a blocked app is opened. It never saves or sends this."
                    } else {
                        "Ciúnas needs to display over other apps, so it can cover the blocked ones."
                    },
                    style = Look.detail,
                    color = Look.secondary,
                )
                MainButton(if (!state.canSeeOpenApp) "Allow usage access" else "Allow display over apps") {
                    state.askForMissingPermission(context)
                }
            }
        }

        Column(Modifier.card()) {
            SettingsRow(
                R.drawable.ic_apps,
                "Apps to block",
                when {
                    locked -> "Locked while blocking"
                    state.chosenApps.isEmpty() -> "Nothing chosen yet"
                    state.chosenApps.size == 1 -> "1 app chosen"
                    else -> "${state.chosenApps.size} apps chosen"
                },
                onClick = { unlessLocked(openApps) },
                help = "Choose the apps you want out of reach. They are blocked only while blocking is on. The phone app and Settings are left out, so you can always use them.",
                action = "Change",
                enabled = !locked,
            )
            HorizontalDivider(color = Look.border)
            SettingsRow(
                R.drawable.ciunas_tile_small,
                "Your Ciúnas",
                when {
                    locked -> "Locked while blocking"
                    state.pairedTags.isEmpty() -> "Not paired yet"
                    state.pairedTags.size == 1 -> "1 paired. Add more in Manage"
                    else -> "${state.pairedTags.size} paired"
                },
                onClick = { unlessLocked { if (state.hasPairedTag) openTags() else state.pair() } },
                help = "Your Ciúnas is the only thing that stops blocking. Pair it once. Then keep it somewhere out of reach, such as in the car. You can pair more than one, and any of them works.",
                action = if (state.hasPairedTag) "Manage" else "Pair",
                enabled = !locked,
            )
            HorizontalDivider(color = Look.border)
            SettingsRow(
                R.drawable.ic_break,
                "Breaks",
                if (locked) "Locked while blocking" else breakLabel(state.breakMinutes, " each"),
                onClick = { unlessLocked { choosing = Choosing.Break } },
                help = "Lets you take a short break while blocking is on. Your apps open for the time set here, then blocking comes back by itself, even if Ciúnas is closed. Choose Off to have no breaks.",
                action = "Change",
                enabled = !locked,
            )
            HorizontalDivider(color = Look.border)
            SwitchRow(
                R.drawable.ic_shield,
                "Slow down deleting",
                "A one-minute wait to delete an app while blocking is on",
                help = "Without this, you could delete Ciúnas in a second to get your apps back. With it on, you have to wait a minute before deleting any app while blocking is on. Android does not let an app stop itself being deleted, so this gives you time to think instead.",
                on = state.slowDeleting,
                enabled = !locked,
                recommended = true,
            ) { unlessLocked { state.changeSlowDeleting(!state.slowDeleting) } }
            HorizontalDivider(color = Look.border)
            SwitchRow(
                R.drawable.ic_lifebuoy,
                "Free unblocks",
                when {
                    locked -> "Locked while blocking"
                    state.freeUnblocksOn -> "On. Turning this off is not recommended"
                    else -> "Off. You can still buy one"
                },
                help = "Emergency unblock stops blocking without your Ciúnas, and you get ${EmergencyUnblocks.FREE_PER_MONTH} free each month. Turn this off and you have to buy each one instead. We don't recommend turning it off.",
                on = state.freeUnblocksOn,
                enabled = !locked,
            ) {
                // Turning it off asks first. Turning it back on doesn't.
                unlessLocked { if (state.freeUnblocksOn) confirmFreeOff = true else state.changeFreeUnblocks(true) }
            }
        }

        ScheduleBox(state, openSchedule, openVideo)

        Column(Modifier.card()) {
            SwitchRow(
                R.drawable.ic_bell,
                "Reminders",
                if (state.remindersOn) "On. Once a day" else "Off",
                help = "Sends one reminder a day when you've spent the set time on the apps you chose to block. Its buttons remind you again later. To do this, Ciúnas adds up today's time on those apps from your phone's own record. It never saves or sends it.",
                on = state.remindersOn,
                enabled = state.canSeeOpenApp,
            ) {
                when {
                    !state.canSeeOpenApp -> {}
                    state.remindersOn -> state.turnOffReminders()
                    else -> turnOnReminders()
                }
            }
            if (state.remindersOn) {
                HorizontalDivider(color = Look.border)
                SettingsRow(
                    R.drawable.ic_clock,
                    "Remind me after",
                    if (state.chosenApps.isEmpty()) "Choose apps first" else "${Reminders.label(state.reminderMinutes)} a day",
                    onClick = { choosing = Choosing.Reminder },
                    help = "How long you can spend on your chosen apps in a day before Ciúnas reminds you. It can come a few minutes late, to save battery.",
                    action = "Change",
                )
            }
        }

        Column(Modifier.card()) {
            SettingsRow(
                R.drawable.ic_info, "About Ciúnas", "Privacy, support and credits", onClick = openAbout
            )
        }

        Text("Nothing leaves your phone. No account. No tracking.", style = Look.small)
    }

    when (choosing) {
        Choosing.Break -> ChoicePopup(
            "Break length", listOf(0, 15, 30, 60), state.breakMinutes, { breakLabel(it) }, state::changeBreak,
        ) { choosing = null }
        Choosing.Reminder -> ChoicePopup(
            "Remind me after", Reminders.choices, state.reminderMinutes, Reminders::label, state::changeReminder,
        ) { choosing = null }
        null -> {}
    }

    if (confirmFreeOff) {
        Popup(
            "Turn off free unblocks?",
            "This is not recommended. If your Ciúnas is lost, broken or out of reach while blocking is on, you will have to buy an emergency unblock. You can't turn free ones back on until blocking stops.",
            confirm = "Turn off anyway",
            onConfirm = { state.changeFreeUnblocks(false) },
            onClose = { confirmFreeOff = false },
            cancel = "Keep on",
        )
    }
}

private enum class Choosing { Break, Reminder }

private fun breakLabel(minutes: Int, each: String = "") = if (minutes == 0) "Off" else "$minutes minutes$each"

@Composable
private fun ScheduleBox(state: AppState, openSchedule: () -> Unit, openVideo: () -> Unit) {
    val context = LocalContext.current
    val running = state.scheduleRunning
    fun tapped() {
        val missing = state.missingStep
        when {
            running -> state.notice = Notice("Schedule", "Locked while a schedule is running.")
            state.scheduleOn -> openSchedule()
            !state.hasPairedTag -> state.notice = Notice("Schedule", "Pair your Ciúnas first.")
            missing != null -> state.notice = Notice("Not ready yet", missing)
            else -> openSchedule()
        }
    }
    Column(Modifier.card()) {
        SwitchRow(
            R.drawable.ic_calendar,
            "Schedule",
            when {
                !state.scheduleOn -> "Off"
                state.chosenApps.isEmpty() -> "Choose apps first"
                else -> state.scheduleTimes.let {
                    "${clock(context, it.start)} to ${clock(context, it.end)}, ${daysText(it.days)}"
                }
            },
            help = "Schedule starts blocking for you at the times you choose, so you don't have to remember. It ends by itself at your end time, or sooner if you tap your Ciúnas.",
            on = state.scheduleOn,
            enabled = !running,
            helpExtra = "Watch again" to openVideo,
        ) { if (state.scheduleOn && !running) state.turnOffSchedule() else tapped() }
        if (state.scheduleOn) {
            HorizontalDivider(color = Look.border)
            SettingsRow(
                R.drawable.ic_clock,
                "Times and days",
                if (running) "Locked while a schedule is running" else "When blocking starts and ends",
                onClick = ::tapped,
                help = "Pick when blocking starts, when it ends, and on which days.",
                action = "Change",
                enabled = !running,
            )
            if (!state.canStartOnTime) {
                HorizontalDivider(color = Look.border)
                SettingsRow(
                    R.drawable.ic_info,
                    "May start late",
                    "Android has not allowed Ciúnas to start on time",
                    onClick = state::askToStartOnTime,
                    action = "Fix it",
                )
            }
        }
    }
}

/**
 * Turns reminders on, asking to send notifications first if Android needs it.
 * This is the only time Ciúnas asks. [then] runs whatever the answer was.
 */
@Composable
fun rememberReminderStarter(state: AppState, then: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) state.turnOnReminders() else state.notificationsRefused()
        then()
    }
    return {
        val allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!allowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            if (allowed) state.turnOnReminders() else state.notificationsRefused()
            then()
        }
    }
}

/** Every paired Ciúnas, with add, rename and remove. Opened only while blocking is off. */
@Composable
fun TagsScreen(state: AppState, modifier: Modifier, onBack: () -> Unit) {
    var renaming by remember { mutableStateOf<PairedTag?>(null) }
    var removing by remember { mutableStateOf<PairedTag?>(null) }

    ScrollPage(modifier) {
        PageTitle("Your Ciúnas", onBack) {
            HelpButton(
                "Your Ciúnas",
                "You can pair more than one, such as one in the car and one at work. Any of them can start or stop blocking. The more you keep close by, the easier it is to give in.",
            )
        }
        if (state.hasPairedTag) {
            Column(Modifier.card()) {
                state.pairedTags.forEachIndexed { index, tag ->
                    if (index > 0) HorizontalDivider(color = Look.border)
                    TagRow(tag, onRename = { renaming = tag }, onRemove = { removing = tag })
                }
            }
        }
        MainButton(if (state.hasPairedTag) "Add another Ciúnas" else "Pair Ciúnas") { state.pair() }
        Text(
            "Tap the button, then hold your Ciúnas to the back of your phone.",
            style = Look.small,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    renaming?.let { tag ->
        var name by remember(tag.id) { mutableStateOf(tag.name) }
        Popup(
            "Rename",
            "A name helps you tell them apart, such as Car or Work.",
            confirm = "Save",
            onConfirm = { state.rename(tag, name) },
            onClose = { renaming = null },
            cancel = "Cancel",
        ) { OutlinedTextField(name, { name = it }, singleLine = true) }
    }

    removing?.let { tag ->
        Popup(
            "Remove this Ciúnas?",
            if (state.pairedTags.size == 1) {
                "${tag.name} is the only one paired. You will need to pair one again before you can start blocking."
            } else {
                "${tag.name} will no longer start or stop blocking. You can pair it again at any time."
            },
            confirm = "Remove",
            onConfirm = { state.remove(tag) },
            onClose = { removing = null },
            cancel = "Cancel",
        )
    }
}

@Composable
private fun TagRow(tag: PairedTag, onRename: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onRename).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconTile(R.drawable.ciunas_tile_small)
        Text(tag.name, style = Look.rowTitle, modifier = Modifier.weight(1f))
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(
                    painterResource(R.drawable.ic_more),
                    contentDescription = "Rename or remove ${tag.name}",
                    tint = Look.mint,
                    modifier = Modifier.size(22.dp),
                )
            }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem({ Text("Rename") }, onClick = {
                    menu = false
                    onRename()
                })
                DropdownMenuItem({ Text("Remove") }, onClick = {
                    menu = false
                    onRemove()
                })
            }
        }
    }
}

/** Privacy statement, Foqos licence credit and support email. */
@Composable
fun AboutScreen(modifier: Modifier, onBack: () -> Unit) {
    val context = LocalContext.current
    ScrollPage(modifier) {
        PageTitle("About Ciúnas", onBack)
        Section("Privacy") {
            Text(
                "Ciúnas collects nothing. There is no account, no tracking and no advertising, and the app has no internet access. Your choices stay on this phone. While blocking is on, Ciúnas checks which app is open so it can block the ones you chose. If you turn reminders on, it adds up today's time on those apps from your phone's own record. It never saves or sends any of this. Your block start and stop times are kept on this phone for Activity. If you buy an emergency unblock, Google Play takes the payment and Ciúnas never sees your details.",
                style = Look.body,
            )
        }
        Section("Support") {
            LinkButton(SUPPORT_EMAIL, modifier = Modifier) {
                try {
                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SUPPORT_EMAIL")))
                } catch (_: ActivityNotFoundException) {
                    // No email app. The address is on screen to copy.
                }
            }
        }
        Section("Credits") {
            Text(
                "Ciúnas is built on ideas and code from Foqos, an open-source app by Ali Waseem, used under the MIT licence.",
                style = Look.body,
            )
            Text(FOQOS_LICENCE, style = Look.small, color = Look.muted)
            Text(
                "The stamps use two typefaces under the SIL Open Font License: Uncial Antiqua, copyright 2011 Brian J. Bonislawsky DBA Astigmatic, and EB Garamond, copyright 2017 The EB Garamond Project Authors.",
                style = Look.small,
                color = Look.muted,
            )
        }
        Row(Modifier.fillMaxWidth().card().padding(18.dp)) {
            Text("Version", style = Look.body, color = Look.text, modifier = Modifier.weight(1f))
            Text(BuildConfig.VERSION_NAME, style = Look.body, color = Look.muted)
        }
        MadeByForme(Modifier.padding(top = 8.dp), after = "in Sligo, Ireland")
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().card().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = Look.rowTitle)
        content()
    }
}

const val SUPPORT_EMAIL = "forme.ie@outlook.ie"

/** The MIT licence requires this notice to ship with the app. */
private const val FOQOS_LICENCE =
    "MIT License\n\n" +
        "Copyright (c) 2024 Ali Waseem\n\n" +
        "Permission is hereby granted, free of charge, to any person obtaining a copy of this " +
        "software and associated documentation files (the \"Software\"), to deal in the Software " +
        "without restriction, including without limitation the rights to use, copy, modify, merge, " +
        "publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons " +
        "to whom the Software is furnished to do so, subject to the following conditions:\n\n" +
        "The above copyright notice and this permission notice shall be included in all copies or " +
        "substantial portions of the Software.\n\n" +
        "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, " +
        "INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR " +
        "PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE " +
        "FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR " +
        "OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER " +
        "DEALINGS IN THE SOFTWARE."
