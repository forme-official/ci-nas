package com.formeofficial.ciunas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.formeofficial.ciunas.DeletePauseActivity
import com.formeofficial.ciunas.R
import kotlinx.coroutines.delay

/** "Give it a minute": shown before an app can be deleted during a block. */
@Composable
fun DeletePauseScreen(onKeep: () -> Unit, onDelete: () -> Unit) {
    var left by rememberSaveable { mutableIntStateOf(DeletePauseActivity.WAIT_SECONDS) }
    LaunchedEffect(Unit) {
        while (left > 0) {
            delay(1000)
            left--
        }
    }

    SpreadPage(Modifier.background(Look.background).safeDrawingPadding().padding(24.dp)) {
        Text("")
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                painterResource(R.drawable.ciunas_tile),
                contentDescription = null,
                tint = Look.mint,
                modifier = Modifier.padding(bottom = 12.dp).size(96.dp),
            )
            Text("Give it a minute", style = Look.title, textAlign = TextAlign.Center)
            Text(
                "Blocking is on, so Ciúnas makes you wait before you delete an app. If it's Ciúnas you're deleting, your stamps go with it.",
                style = Look.body,
                textAlign = TextAlign.Center,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MainButton("Keep blocking", onClick = onKeep)
            TextButton(onClick = onDelete, enabled = left == 0, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (left > 0) "You can delete in $left seconds" else "Let me delete",
                    style = Look.detail,
                    fontWeight = FontWeight.SemiBold,
                    color = if (left > 0) Look.muted else Look.mint,
                )
            }
            Text(
                "After that, delete the app again within ${DeletePauseActivity.OPEN_MINUTES} minutes.",
                style = Look.small,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
