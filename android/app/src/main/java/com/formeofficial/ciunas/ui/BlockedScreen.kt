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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.formeofficial.ciunas.R

/** What shows instead of a blocked app, as on iPhone. */
@Composable
fun BlockedScreen(message: String, onClose: () -> Unit) {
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
            Text(message, style = Look.title, textAlign = TextAlign.Center)
            Text("Tap your Ciúnas to unlock.", style = Look.body, textAlign = TextAlign.Center)
        }
        MainButton("Close", onClick = onClose)
    }
}
