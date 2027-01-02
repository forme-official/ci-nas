package com.formeofficial.ciunas.ui

import android.text.format.DateFormat
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.formeofficial.ciunas.AppState
import com.formeofficial.ciunas.Notice
import com.formeofficial.ciunas.R
import com.formeofficial.ciunas.core.EmergencyUnblocks
import java.util.Date

/**
 * Home tab. "Blocking is off" with the start button, or "Blocking is on" with
 * "Tap Ciúnas to stop". The big lock does the same as the Ciúnas button.
 */
@Composable
fun HomeScreen(state: AppState, blocking: Boolean, modifier: Modifier = Modifier) {
    var confirmStart by remember { mutableStateOf(false) }
    var confirmEmergency by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val onBreak = blocking && state.isOnBreak
    fun time(at: Long) = DateFormat.getTimeFormat(context).format(Date(at))

    SpreadPage(modifier.padding(horizontal = 20.dp)) {
        Text("Ciúnas", style = Look.title, modifier = Modifier.padding(top = 12.dp))

        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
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
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val missing = state.missingStep
                            when {
                                state.isBlocking -> state.stopWithTag()
                                missing != null -> state.notice = Notice("Not ready yet", missing)
                                else -> state.startWithTag()
                            }
                        },
                    )
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LockCircle(isOn = blocking && !onBreak, pulses = !blocking)
                Text(
                    if (blocking) "Tap your Ciúnas to stop" else "Tap here to begin",
                    style = Look.detail,
                    fontWeight = FontWeight.SemiBold,
                    color = if (blocking) Look.secondary else Look.mint,
                )
            }

            val heading = when {
                onBreak -> "On a break"
                blocking -> "Blocking is on"
                else -> "Blocking is off"
            }
            AnimatedContent(
                heading,
                transitionSpec = {
                    (fadeIn(tween(400)) + slideInVertically(tween(400)) { it / 4 }) togetherWith
                        (fadeOut(tween(400)) + slideOutVertically(tween(400)) { -it / 4 })
                },
                label = "heading",
            ) { shown ->
                // The space on the left keeps the heading centred beside its ?.
                Row(
                    Modifier.fillMaxWidth().padding(start = 48.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(shown, style = Look.title, modifier = Modifier.weight(1f, fill = false))
                    HelpButton(
                        shown,
                        when (shown) {
                            "On a break" -> BREAK_HELP
                            "Blocking is on" -> onHelp(state)
                            else -> OFF_HELP
                        },
                    )
                }
            }

            Text(
                when {
                    onBreak -> "Blocking comes back at ${time(state.block.breakEndsAt)}"
                    blocking && state.chosenApps.size == 1 -> "1 app is blocked"
                    blocking -> "${state.chosenApps.size} apps are blocked"
                    else -> state.missingStep ?: "${appsText(state)} ready to block"
                },
                style = Look.body,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
            )

            if (blocking && state.isBlocking) {
                val started = state.block.startedAt
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoTile("Started", time(started), Modifier.weight(1f))
                    InfoTile("Blocked for", durationText(rememberNow() - started), Modifier.weight(1f))
                }
            }
        }

        if (!blocking) {
            Column(
                Modifier.fillMaxWidth().padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                TimerBox(state)
                MainButton("Start from phone", enabled = state.missingStep == null) { confirmStart = true }
            }
        } else {
            Column(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!state.allowed) NotWorkingCard(state)
                OutlineButton("Tap Ciúnas to stop", R.drawable.ciunas_tile_small, state::stopWithTag)
                Text(
                    buildString {
                        append(
                            if (state.block.endsAt > 0) "Ends by itself at ${time(state.block.endsAt)}, or tap your Ciúnas."
                            else "Only your Ciúnas stops it."
                        )
                        if (state.slowDeleting) append(" There is a one-minute wait to delete an app while blocking is on.")
                    },
                    style = Look.small,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                // Not shown during a break: the apps are already open.
                if (!onBreak) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.canTakeBreak) {
                            LinkButton("${state.breakMinutes}-minute break", Modifier.weight(1f), onClick = state::takeBreak)
                        }
                        LinkButton(
                            if (state.shopBusy) "Please wait…" else "Emergency unblock",
                            Modifier.weight(1f),
                            enabled = !state.shopBusy,
                        ) {
                            // With none left, gets the price first so the popup can show it.
                            if (state.freeLeft > 0 || state.boughtLeft > 0) confirmEmergency = true
                            else state.loadUnblockPrice { confirmEmergency = true }
                        }
                    }
                }
            }
        }
    }

    if (confirmStart) {
        StartSheet(
            appsText = appsText(state),
            timerMinutes = state.timerMinutes,
            onStart = {
                confirmStart = false
                state.startFromPhone()
            },
            onCancel = { confirmStart = false },
        )
    }

    // A timer may have ended the block in the meantime.
    if (confirmEmergency && state.isBlocking) EmergencyPopup(state) { confirmEmergency = false }
}

private fun appsText(state: AppState) =
    if (state.chosenApps.size == 1) "1 app" else "${state.chosenApps.size} apps"

/** "Are you sure?" for an emergency unblock, or the offer to buy one. */
@Composable
private fun EmergencyPopup(state: AppState, onClose: () -> Unit) {
    val activity = LocalActivity.current
    val free = state.freeLeft
    val bought = state.boughtLeft
    val price = state.unblockPrice
    val refill = EmergencyUnblocks.nextRefillText()
    val why = if (state.freeUnblocksOn) "Your free ones are used up until $refill." else "Free unblocks are turned off."
    val used = if (state.freeUnblocksOn) {
        "You have used your ${EmergencyUnblocks.FREE_PER_MONTH} free ones this month. They refill on $refill."
    } else {
        why
    }
    val has = free > 0 || bought > 0
    Popup(
        title = if (has) "Unblock without your Ciúnas?" else "No emergency unblocks left",
        text = when {
            free > 1 -> "You have $free free ones left this month. They refill on $refill."
            free == 1 -> "This is your last free one this month. They refill on $refill."
            bought > 0 -> "$why This uses one you bought. You have $bought."
            price != null -> "$used You can buy one for $price, which unblocks your apps straight away. Your Ciúnas still does it for free."
            else -> "$used Buying more is not available right now. Check your internet connection and try again."
        },
        confirm = when {
            has -> "Unblock now"
            price != null -> "Buy 1 for $price"
            else -> "OK"
        },
        onConfirm = {
            when {
                has -> state.emergencyUnblock()
                price != null && activity != null -> state.buyUnblock(activity)
            }
        },
        onClose = onClose,
        cancel = if (has || price != null) "Keep blocking" else null,
    )
}

/** In minutes. 0 means no timer. */
private val timerChoices = listOf(0, 30, 60, 120, 240, 480)

private fun timerLabel(minutes: Int) = when {
    minutes == 0 -> "Never, only your Ciúnas"
    minutes == 60 -> "After 1 hour"
    minutes % 60 == 0 -> "After ${minutes / 60} hours"
    else -> "After $minutes minutes"
}

/** "Ends by itself": pick a timer before starting, or none. */
@Composable
private fun TimerBox(state: AppState) {
    var choosing by remember { mutableStateOf(false) }
    Column(Modifier.card()) {
        SettingsRow(
            R.drawable.ic_timer,
            "Ends by itself",
            timerLabel(state.timerMinutes),
            onClick = { choosing = true },
            help = "Choose a time and blocking stops by itself when it runs out, even if Ciúnas is closed. Your Ciúnas can still stop it sooner. Choose Never and only your Ciúnas stops it.",
            action = "Change",
        )
    }
    if (choosing) {
        ChoicePopup("Ends by itself", timerChoices, state.timerMinutes, ::timerLabel, state::changeTimer) { choosing = false }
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
private fun StartSheet(appsText: String, timerMinutes: Int, onStart: () -> Unit, onCancel: () -> Unit) {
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
                "Your $appsText will be blocked. " +
                    if (timerMinutes == 0) "Only your Ciúnas can stop it."
                    else "Ends by itself in ${shortLength(timerMinutes)}, or tap your Ciúnas.",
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

private const val BREAK_HELP =
    "Your apps are open for now. Blocking comes back by itself at the time shown, even if Ciúnas is closed. To end the block completely, tap your Ciúnas."

private fun onHelp(state: AppState) =
    "Your chosen apps are blocked. Press Tap Ciúnas to stop, then hold your Ciúnas to the back of your phone. " +
        "If you set a break length in Settings, you can take a short break and blocking comes back by itself. " +
        if (state.freeUnblocksOn) {
            "For a real emergency, Emergency unblock stops it without your Ciúnas, " +
                "${EmergencyUnblocks.FREE_PER_MONTH} times a month for free. After that you can buy more."
        } else {
            "For a real emergency, you can buy an Emergency unblock to stop it without your Ciúnas."
        }

/** "30 min", "1 hr", "2 hrs" */
private fun shortLength(minutes: Int) = when {
    minutes < 60 -> "$minutes min"
    minutes == 60 -> "1 hr"
    else -> "${minutes / 60} hrs"
}
