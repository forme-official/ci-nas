package com.formeofficial.ciunas.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.formeofficial.ciunas.AppState
import com.formeofficial.ciunas.BuildConfig
import com.formeofficial.ciunas.Notice
import com.formeofficial.ciunas.R
import com.formeofficial.ciunas.core.PairedTag

/** Settings tab. Apps and Ciúnas are locked while blocking, so they can't be used to get round it. */
@Composable
fun SettingsScreen(
    state: AppState,
    modifier: Modifier,
    openApps: () -> Unit,
    openTags: () -> Unit,
    openAbout: () -> Unit,
) {
    val locked = state.isBlocking
    val context = LocalContext.current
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
                        "Ciúnas needs usage access to see when a blocked app is opened. It checks only while blocking is on, and never saves or sends it."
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
        }

        Column(Modifier.card()) {
            SettingsRow(
                R.drawable.ic_info, "About Ciúnas", "Privacy, support and credits", onClick = openAbout
            )
        }

        Text("Nothing leaves your phone. No account. No tracking.", style = Look.small)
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
                "Ciúnas collects nothing. There is no account, no tracking and no advertising, and the app has no internet access. Your choices stay on this phone. While blocking is on, Ciúnas checks which app is open so it can block the ones you chose. It never saves or sends this.",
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

@Composable
private fun ScrollPage(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

private const val SUPPORT_EMAIL = "forme.ie@outlook.ie"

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
