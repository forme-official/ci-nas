package com.formeofficial.ciunas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.mutableStateOf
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

private enum class Page { Home, Settings, Apps, Tags, About }

/** Setup the first time, then the two tabs and the pages opened from Settings. */
@Composable
fun CiunasApp(state: AppState) {
    var page by rememberSaveable { mutableStateOf(Page.Home) }

    if (!state.setupDone) {
        SetupScreen(state)
    } else when (page) {
        Page.Home, Page.Settings -> Scaffold(
            containerColor = Look.background,
            bottomBar = { Tabs(page) { page = it } },
        ) { space ->
            BackHandler(enabled = page == Page.Settings) { page = Page.Home }
            if (page == Page.Home) {
                HomeScreen(state, Modifier.padding(space))
            } else {
                SettingsScreen(
                    state,
                    Modifier.padding(space),
                    openApps = { page = Page.Apps },
                    openTags = { page = Page.Tags },
                    openAbout = { page = Page.About },
                )
            }
        }
        else -> {
            val back = { page = Page.Settings }
            BackHandler(onBack = back)
            when (page) {
                Page.Apps -> AppPicker(state.chosenApps, Modifier.safeDrawingPadding(), onBack = back) {
                    state.chooseApps(it)
                    back()
                }
                Page.Tags -> TagsScreen(state, Modifier.safeDrawingPadding(), back)
                else -> AboutScreen(Modifier.safeDrawingPadding(), back)
            }
        }
    }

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
            Icon(
                painterResource(if (state.scanRead) R.drawable.ic_check else R.drawable.ciunas_tile),
                contentDescription = null,
                tint = Look.mint,
                modifier = Modifier.padding(vertical = 12.dp).size(96.dp),
            )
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
