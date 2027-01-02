package com.formeofficial.ciunas.ui

import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.formeofficial.ciunas.R
import com.formeofficial.ciunas.core.InstalledApp
import com.formeofficial.ciunas.core.InstalledApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Choose the apps to block. Nothing is saved until Done. */
@Composable
fun AppPicker(
    chosen: Set<String>,
    modifier: Modifier,
    onBack: () -> Unit,
    onDone: (Set<String>) -> Unit,
) {
    val context = LocalContext.current
    var picked by rememberSaveable { mutableStateOf(chosen.toList()) }
    var search by rememberSaveable { mutableStateOf("") }
    val apps by produceState<List<InstalledApp>?>(null) {
        value = withContext(Dispatchers.IO) { InstalledApps.load(context) }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        PageTitle("Apps to block", onBack)
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search", style = Look.body, color = Look.muted) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
        val shown = apps?.filter { it.name.contains(search.trim(), ignoreCase = true) }
        if (shown == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(shown, key = { it.id }) { app ->
                    AppRow(app, app.id in picked) { on ->
                        picked = if (on) picked + app.id else picked - app.id
                    }
                }
            }
        }
        Box(Modifier.padding(vertical = 16.dp)) {
            MainButton(if (picked.isEmpty()) "Done" else "Done (${picked.size} chosen)") {
                onDone(picked.toSet())
            }
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, chosen: Boolean, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app.id) {
        value = withContext(Dispatchers.IO) { context.packageManager.iconOf(app.id) }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(chosen, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp)) { icon?.let { Image(it, contentDescription = null) } }
        Text(app.name, style = Look.rowTitle, modifier = Modifier.weight(1f))
        Checkbox(
            checked = chosen,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(checkmarkColor = Look.onMint, uncheckedColor = Look.muted),
            modifier = Modifier.padding(end = 8.dp),
        )
    }
}

private fun PackageManager.iconOf(id: String): ImageBitmap? = try {
    getApplicationIcon(id).toBitmap(128, 128).asImageBitmap()
} catch (_: PackageManager.NameNotFoundException) {
    null // Uninstalled while the list was open.
}

/** Back arrow and heading, for pages opened from Settings. */
@Composable
fun PageTitle(title: String, onBack: () -> Unit, after: @Composable () -> Unit = {}) {
    Column {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_back), contentDescription = "Back", Modifier.size(24.dp), tint = Look.mint)
        }
        Row(
            Modifier.padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = Look.title)
            after()
        }
    }
}
