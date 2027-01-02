package com.formeofficial.ciunas.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.formeofficial.ciunas.AppState
import com.formeofficial.ciunas.R
import com.formeofficial.ciunas.core.Permissions
import com.formeofficial.ciunas.core.Reminders

private const val STEPS = 6

/** What one setup page says. */
private class Step(
    @param:DrawableRes val icon: Int,
    val title: String,
    val text: String,
    val note: String?,
    val button: String,
    val smallPrint: String,
)

private val seeOpenApp = Step(
    R.drawable.ic_eye,
    "Let Ciúnas see which app is open",
    "While blocking is on, Ciúnas checks which app is open, so it can block the ones you chose. It never saves this or sends it anywhere.",
    "Android opens its settings. Tap Ciúnas if you see a list, switch on usage access, then come back here.",
    "Allow usage access",
    "Ciúnas never asks for camera, location or contacts.",
)
private val coverApps = Step(
    R.drawable.ic_layers,
    "Let Ciúnas cover blocked apps",
    "When you open a blocked app, Ciúnas shows its own screen over it. This is how your phone blocks apps.",
    "Android opens its settings. Tap Ciúnas if you see a list, switch on display over other apps, then come back here.",
    "Allow display over apps",
    "You can switch this off at any time in Android's settings.",
)
private val chooseApps = Step(
    R.drawable.ic_apps,
    "Choose apps to block",
    "Pick the apps that pull you in the most. Everything else keeps working as normal.",
    "You can change your choice later in Settings.",
    "Choose apps",
    "Your choices stay on this phone.",
)
private val pairNow = Step(
    R.drawable.ciunas_tile_small,
    "Pair your Ciúnas",
    "Hold your Ciúnas to the back of your phone. Once it is paired, only your Ciúnas switches your apps back on.",
    "If nothing happens, move it slowly around the back of your phone. The spot is often near the top or the middle.",
    "Pair Ciúnas",
    "Keep your Ciúnas somewhere out of reach, so the apps stay out of reach too.",
)
private val pairLater = Step(
    R.drawable.ciunas_tile_small,
    "Pair it later",
    "When you have your Ciúnas, open Settings at the bottom right of the app. Next to Your Ciúnas, tap Pair.",
    "You can't start blocking until your Ciúnas is paired, because it is what switches your apps back on.",
    "Continue",
    "Keep your Ciúnas somewhere out of reach, so the apps stay out of reach too.",
)

private val slowDeleting = Step(
    R.drawable.ic_shield,
    "Slow down deleting",
    "While blocking is on, there is a one-minute wait before any app on this phone can be deleted. This gives you time to think before deleting Ciúnas to get around the block.",
    null,
    "Next",
    "You can change this, your apps and your Ciúnas later in Settings.",
)
private val reminder = Step(
    R.drawable.ic_bell,
    "A gentle reminder",
    "Ciúnas can ask \"Ciúnas?\" once you've spent this long in a day on the apps you chose.",
    null,
    "Turn on reminders",
    "Ciúnas adds up today's time on those apps from your phone's own record, and never saves or sends it. Change this any time in Settings.",
)

/** First-run setup, shown once: Welcome, then six one-setting pages. Reminders can be skipped. */
@Composable
fun SetupScreen(state: AppState) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var later by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val turnOnReminders = rememberReminderStarter(state, then = state::finishSetup)

    // Moves on by itself on coming back from Android's settings.
    LaunchedEffect(page, state.canSeeOpenApp, state.canCoverApps) {
        if (page == 1 && state.canSeeOpenApp) page = 2
        if (page == 2 && state.canCoverApps) page = 3
    }

    if (picking) {
        BackHandler { picking = false }
        AppPicker(state.chosenApps, Modifier.safeDrawingPadding(), onBack = { picking = false }) {
            state.chooseApps(it)
            picking = false
            if (it.isNotEmpty()) page = 4
        }
        return
    }

    val step = when (page) {
        0 -> null
        1 -> seeOpenApp
        2 -> coverApps
        3 -> chooseApps
        4 -> if (later) pairLater else pairNow
        5 -> slowDeleting
        else -> reminder
    }

    SpreadPage(Modifier.safeDrawingPadding().padding(24.dp)) {
        ProgressBar(filled = page)

        Column(Modifier.padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (step == null) Welcome() else StepText(page, step)
            if (page == 5) {
                Row(
                    Modifier.fillMaxWidth().card(18.dp)
                        .clickable { state.changeSlowDeleting(!state.slowDeleting) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Slow down deleting apps", style = Look.rowTitle)
                        RecommendedBadge()
                    }
                    CiunasSwitch("Slow down deleting apps", state.slowDeleting) {
                        state.changeSlowDeleting(!state.slowDeleting)
                    }
                }
            }
            if (page == 6) ReminderTimes(state)
        }

        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MainButton(step?.button ?: "Get started") {
                when (page) {
                    0 -> page = 1
                    1 -> Permissions.askToSeeOpenApp(context)
                    2 -> Permissions.askToCoverApps(context)
                    3 -> picking = true
                    4 -> if (later) page = 5 else state.pair { page = 5 }
                    5 -> page = 6
                    else -> turnOnReminders()
                }
            }
            if (page == 4) {
                LinkButton(if (later) "Pair it now instead" else "I don't have it yet, set up later") {
                    later = !later
                }
            }
            if (page == STEPS) {
                LinkButton("Not now") {
                    state.turnOffReminders()
                    state.finishSetup()
                }
            }
            Text(
                step?.smallPrint ?: "Nothing leaves your phone. No account. No tracking.",
                style = Look.small,
                textAlign = TextAlign.Center,
            )
            if (step == null) MadeByForme()
        }
    }
}

@Composable
private fun Welcome() {
    IconTile(R.drawable.ic_lock, large = true)
    Text("Welcome to Ciúnas", style = Look.bigTitle)
    Text("Ciúnas blocks the apps you choose. Only your Ciúnas switches them back on.", style = Look.body)
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        listOf(
            "Let Ciúnas see which app is open",
            "Let Ciúnas cover blocked apps",
            "Choose apps to block",
            "Pair your Ciúnas",
            "Slow down deleting",
            "Reminders (optional)",
        ).forEachIndexed { index, name ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Look.card)
                        .border(1.dp, Look.border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${index + 1}", style = Look.detail, fontWeight = FontWeight.SemiBold, color = Look.mint)
                }
                Text(name, style = Look.rowTitle, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun StepText(number: Int, step: Step) {
    IconTile(step.icon, large = true)
    Text(
        "STEP $number OF $STEPS",
        style = Look.small,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        color = Look.mint,
    )
    Text(step.title, style = Look.bigTitle)
    Text(step.text, style = Look.body)
    if (step.note != null) Row(
        Modifier.fillMaxWidth().card(16.dp).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(R.drawable.ic_info), null, tint = Look.muted, modifier = Modifier.size(20.dp))
        Text(step.note, style = Look.detail)
    }
}

/** 30 minutes, 1 hour, 2 hours or 3 hours, side by side. */
@Composable
private fun ReminderTimes(state: AppState) {
    Row(Modifier.fillMaxWidth().card(16.dp).padding(4.dp)) {
        Reminders.choices.forEach { minutes ->
            val on = minutes == state.reminderMinutes
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) Look.mint else Look.card)
                    .selectable(on, role = Role.RadioButton) { state.changeReminder(minutes) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    Reminders.label(minutes).replace("minutes", "min"),
                    style = Look.detail,
                    fontWeight = FontWeight.SemiBold,
                    color = if (on) Look.onMint else Look.muted,
                )
            }
        }
    }
}

/** Thin bars across the top, one for each step. */
@Composable
private fun ProgressBar(filled: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(STEPS) { index ->
            Box(
                Modifier.weight(1f).height(4.dp).clip(CircleShape)
                    .background(if (index < filled) Look.mint else Look.border)
            )
        }
    }
}
