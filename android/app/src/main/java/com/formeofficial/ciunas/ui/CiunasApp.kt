package com.formeofficial.ciunas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.formeofficial.ciunas.AppState
import com.formeofficial.ciunas.R
import kotlinx.coroutines.delay

private enum class Page { Home, Activity, Settings, Apps, Tags, About, Breakdown, ScheduleVideo, Schedule }

/** Setup the first time, then the three tabs and the pages opened from them. */
@Composable
fun CiunasApp(state: AppState) {
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    // After the schedule's video: its times the first time, or back to Settings.
    var videoOnly by rememberSaveable { mutableStateOf(false) }

    // What Home shows. It waits for the scan sheet to close, so the change is seen.
    var shownBlocking by remember { mutableStateOf(state.isBlocking) }
    // Goes up each time blocking starts, to play the glow once.
    var starts by remember { mutableIntStateOf(0) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state.scan, state.isBlocking) {
        if (state.scan != null || state.isBlocking == shownBlocking) return@LaunchedEffect
        shownBlocking = state.isBlocking
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (shownBlocking) starts++
    }

    // Setup is skipped if blocking is somehow already on.
    if (!state.setupDone && !state.isBlocking) {
        SetupScreen(state)
    } else when (page) {
        Page.Home, Page.Activity, Page.Settings -> Scaffold(
            containerColor = Look.background,
            bottomBar = { Tabs(page) { page = it } },
        ) { space ->
            BackHandler(enabled = page != Page.Home) { page = Page.Home }
            val inside = Modifier.padding(space)
            when (page) {
                Page.Home -> HomeScreen(state, shownBlocking, inside)
                Page.Activity -> ActivityScreen(state, inside) { page = Page.Breakdown }
                else -> SettingsScreen(
                    state,
                    inside,
                    openApps = { page = Page.Apps },
                    openTags = { page = Page.Tags },
                    openAbout = { page = Page.About },
                    openSchedule = {
                        videoOnly = false
                        page = if (state.scheduleVideoSeen) Page.Schedule else Page.ScheduleVideo
                    },
                    openVideo = {
                        videoOnly = true
                        page = Page.ScheduleVideo
                    },
                )
            }
        }
        else -> {
            val back = { page = if (page == Page.Breakdown) Page.Activity else Page.Settings }
            BackHandler(onBack = back)
            val inside = Modifier.safeDrawingPadding()
            when (page) {
                Page.Apps -> AppPicker(state.chosenApps, inside, onBack = back) {
                    state.chooseApps(it)
                    back()
                }
                Page.Tags -> TagsScreen(state, inside, back)
                Page.Breakdown -> BreakdownScreen(state, inside, back)
                Page.ScheduleVideo -> ScheduleVideo(inside) {
                    state.videoSeen()
                    if (videoOnly) back() else page = Page.Schedule
                }
                Page.Schedule -> ScheduleEditor(
                    state.scheduleTimes,
                    state.scheduleOn,
                    inside,
                    onSave = {
                        state.saveSchedule(it)
                        back()
                    },
                    onCancel = back,
                )
                else -> AboutScreen(inside, back)
            }
        }
    }
    StartGlow(starts)

    if (state.scan != null) ScanSheet(state)

    state.notice?.let { notice ->
        val context = LocalContext.current
        Popup(
            title = notice.title,
            text = notice.text,
            confirm = notice.actionLabel ?: "OK",
            onConfirm = { notice.action(context) },
            onClose = { state.notice = null },
            cancel = if (notice.actionLabel != null) "Not now" else null,
        )
    }
}

@Composable
private fun Tabs(page: Page, open: (Page) -> Unit) {
    NavigationBar(containerColor = Look.tabBar) {
        listOf(
            Triple(Page.Home, "Home", R.drawable.ic_home),
            Triple(Page.Activity, "Activity", R.drawable.ic_chart),
            Triple(Page.Settings, "Settings", R.drawable.ic_settings),
        ).forEach { (tab, label, icon) ->
            NavigationBarItem(
                selected = page == tab,
                onClick = { open(tab) },
                icon = { Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp)) },
                label = { Text(label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Look.mint,
                    selectedTextColor = Look.mint,
                    indicatorColor = Look.tile,
                    unselectedIconColor = Look.muted,
                    unselectedTextColor = Look.muted,
                ),
            )
        }
    }
}

/** "Ready to scan", like the sheet an iPhone shows. Android has none of its own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanSheet(state: AppState) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(state.scanRead) {
        if (state.scanRead) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            // Long enough to see the tick.
            delay(700)
            sheet.hide()
            state.closeScan()
        }
    }

    ModalBottomSheet(onDismissRequest = state::closeScan, sheetState = sheet, containerColor = Look.card) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                if (state.scanRead) "Ciúnas read" else "Ready to scan",
                style = Look.rowTitle,
                fontSize = 22.sp,
            )
            // A circle turns while waiting, then closes round a tick.
            Box(Modifier.padding(vertical = 8.dp).size(132.dp), contentAlignment = Alignment.Center) {
                if (state.scanRead) {
                    CircularProgressIndicator({ 1f }, Modifier.fillMaxSize(), strokeWidth = 5.dp)
                } else {
                    CircularProgressIndicator(Modifier.fillMaxSize(), strokeWidth = 5.dp, trackColor = Look.border)
                }
                Crossfade(state.scanRead, label = "tick") { read ->
                    Icon(
                        painterResource(if (read) R.drawable.ic_check else R.drawable.ciunas_tile),
                        contentDescription = null,
                        tint = Look.mint,
                        modifier = Modifier.size(64.dp),
                    )
                }
            }
            Text(
                state.scanProblem ?: state.scan?.prompt.orEmpty(),
                style = Look.body,
                color = if (state.scanProblem == null) Look.secondary else Look.text,
                textAlign = TextAlign.Center,
                minLines = 2,
            )
            LinkButton("Cancel", onClick = state::closeScan)
        }
    }
}
