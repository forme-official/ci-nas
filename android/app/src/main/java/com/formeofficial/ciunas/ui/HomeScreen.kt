package com.formeofficial.ciunas.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.formeofficial.ciunas.AppState
import com.formeofficial.ciunas.Notice
import com.formeofficial.ciunas.R
import com.formeofficial.ciunas.core.EmergencyUnblocks
import kotlinx.coroutines.delay
import java.util.Date

/**
 * Home tab. "Blocking is off" with the start button, or "Blocking is on" with
 * only "Tap Ciúnas to stop". The big lock does the same as the Ciúnas button.
 */
@Composable
fun HomeScreen(state: AppState, modifier: Modifier = Modifier) {
    var confirmStart by remember { mutableStateOf(false) }
    var confirmEmergency by remember { mutableStateOf(false) }
    val blocking = state.isBlocking

    SpreadPage(modifier.padding(horizontal = 20.dp)) {
        Text("Ciúnas", style = Look.title, modifier = Modifier.padding(top = 12.dp))

        Column(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            val missing = state.missingStep
                            when {
                                blocking -> state.stopWithTag()
                                missing != null -> state.notice = Notice("Not ready yet", missing)
                                else -> state.startWithTag()
                            }
                        },
                    )
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LockCircle(isOn = blocking)
                Text(
                    if (blocking) "Tap your Ciúnas to stop" else "Tap here to begin",
                    style = Look.detail,
                    fontWeight = FontWeight.SemiBold,
                    color = if (blocking) Look.secondary else Look.mint,
                )
            }

            AnimatedContent(blocking, label = "heading") { on ->
                // The space on the left keeps the heading centred beside its ?.
                Row(
                    Modifier.fillMaxWidth().padding(start = 48.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val heading = if (on) "Blocking is on" else "Blocking is off"
                    Text(heading, style = Look.title, modifier = Modifier.weight(1f, fill = false))
                    HelpButton(heading, if (on) ON_HELP else OFF_HELP)
                }
            }

            Text(
                when {
                    blocking && state.chosenApps.size == 1 -> "1 app is blocked"
                    blocking -> "${state.chosenApps.size} apps are blocked"
                    else -> state.missingStep ?: "${appsText(state)} ready to block"
                },
                style = Look.body,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
            )

            if (blocking) BlockTimes(state.blockStartedAt)
        }

        Column(
            Modifier.fillMaxWidth().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!blocking) {
                MainButton("Start from phone", enabled = state.missingStep == null) { confirmStart = true }
            } else {
                if (!state.allowed) NotWorkingCard(state)
                OutlineButton("Tap Ciúnas to stop", R.drawable.ciunas_tile_small, state::stopWithTag)
                Text(
                    "Only your Ciúnas stops it.",
                    style = Look.small,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                LinkButton("Emergency unblock") { confirmEmergency = true }
            }
        }
    }

    if (confirmStart) {
        StartSheet(
            appsText = appsText(state),
            onStart = {
                confirmStart = false
                state.startFromPhone()
            },
            onCancel = { confirmStart = false },
        )
    }

    if (confirmEmergency && blocking) {
        val left = state.unblocksLeft
        val refill = "They refill on ${EmergencyUnblocks.nextRefillText()}."
        Popup(
            title = if (left > 0) "Unblock without your Ciúnas?" else "No emergency unblocks left",
            text = when {
                left > 1 -> "You have $left left this month. $refill"
                left == 1 -> "This is your last one this month. $refill"
                else -> "You have used your ${EmergencyUnblocks.FREE_PER_MONTH} this month. $refill"
            },
            confirm = if (left > 0) "Unblock now" else "OK",
            onConfirm = { if (left > 0) state.emergencyUnblock() },
            onClose = { confirmEmergency = false },
            cancel = if (left > 0) "Keep blocking" else null,
        )
    }
}

private fun appsText(state: AppState) =
    if (state.chosenApps.size == 1) "1 app" else "${state.chosenApps.size} apps"

/** "Started" and "Blocked for", kept up to date while on screen. */
@Composable
private fun BlockTimes(startedAt: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(10_000)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val started = DateFormat.getTimeFormat(LocalContext.current).format(Date(startedAt))
        InfoTile("Started", started, Modifier.weight(1f))
        InfoTile("Blocked for", durationText(now - startedAt), Modifier.weight(1f))
    }
}

/** Turns milliseconds into "1h 24m" or "35m". */
fun durationText(millis: Long): String {
    val minutes = (millis / 60_000).coerceAtLeast(0)
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0L -> "${rest}m"
        rest == 0L -> "${hours}h"
        else -> "${hours}h ${rest}m"
    }
}

/** Shown if a permission was switched off during a block, which stops it working. */
@Composable
private fun NotWorkingCard(state: AppState) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().card().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Your apps are not being blocked", style = Look.rowTitle)
        Text("Ciúnas was switched off in Android's settings. Allow it again to carry on.", style = Look.detail)
        MainButton("Fix it") { state.askForMissingPermission(context) }
    }
}

/** "Start blocking now?" Swiping it down or pressing Cancel starts nothing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartSheet(appsText: String, onStart: () -> Unit, onCancel: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Look.card,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Start blocking now?", style = Look.rowTitle, fontSize = 22.sp)
            Text(
                "Your $appsText will be blocked. Only your Ciúnas can stop it.",
                style = Look.body,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            MainButton("Start blocking", onClick = onStart)
            LinkButton("Cancel", onClick = onCancel)
        }
    }
}

private const val OFF_HELP =
    "Tap your Ciúnas to start, or start from the phone if it is not nearby. Either way, only your Ciúnas stops it."

private const val ON_HELP =
    "Your chosen apps are blocked. Press Tap Ciúnas to stop, then hold your Ciúnas to the back of your phone. " +
        "For a real emergency, Emergency unblock stops it without your Ciúnas, " +
        "${EmergencyUnblocks.FREE_PER_MONTH} times a month."
