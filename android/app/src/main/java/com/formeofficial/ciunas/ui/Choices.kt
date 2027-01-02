package com.formeofficial.ciunas.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A popup with a short list to choose one from. Choosing closes it. */
@Composable
fun <T> ChoicePopup(
    title: String,
    choices: List<T>,
    chosen: T,
    label: (T) -> String,
    onChoose: (T) -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title, style = Look.rowTitle, fontSize = 20.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                choices.forEach { choice ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(choice == chosen, role = Role.RadioButton) {
                                onChoose(choice)
                                onClose()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = choice == chosen, onClick = null)
                        Text(label(choice), style = Look.body, color = Look.text)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** One box in Settings with a switch. Tapping anywhere on it turns the switch. */
@Composable
fun SwitchRow(
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    help: String,
    on: Boolean,
    enabled: Boolean = true,
    recommended: Boolean = false,
    helpExtra: Pair<String, () -> Unit>? = null,
    onChange: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onChange).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconTile(icon)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = Look.rowTitle, modifier = Modifier.weight(1f, fill = false))
                HelpButton(title, help, helpExtra)
            }
            if (recommended) RecommendedBadge(Modifier.padding(bottom = 4.dp))
            Text(detail, style = Look.detail)
        }
        CiunasSwitch(title, on, enabled, onChange)
    }
}

@Composable
fun CiunasSwitch(name: String, on: Boolean, enabled: Boolean = true, onChange: () -> Unit) = Switch(
    checked = on,
    onCheckedChange = { onChange() },
    enabled = enabled,
    colors = SwitchDefaults.colors(
        checkedThumbColor = Look.onMint,
        checkedTrackColor = Look.mint,
        uncheckedThumbColor = Look.muted,
        uncheckedTrackColor = Look.tile,
        uncheckedBorderColor = Look.border,
    ),
    modifier = Modifier.semantics { contentDescription = name },
)

@Composable
fun RecommendedBadge(modifier: Modifier = Modifier) = Text(
    "Recommended",
    style = Look.small,
    fontWeight = FontWeight.SemiBold,
    color = Look.mint,
    modifier = modifier.clip(RoundedCornerShape(8.dp)).background(Look.tile)
        .padding(horizontal = 8.dp, vertical = 3.dp),
)
