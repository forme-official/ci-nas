package com.formeofficial.ciunas.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.formeofficial.ciunas.core.ScheduleTimes
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

/** The schedule's short video: shown the first time, and again from its ?. */
@Composable
fun ScheduleVideo(modifier: Modifier, onDone: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.weight(1f).semantics {
                contentDescription =
                    "Pick a time. Your apps go quiet by themselves. Tap your Ciúnas to stop early."
            },
            contentAlignment = Alignment.Center,
        ) {
            if (animationsOff(context)) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    (1..3).forEach { number ->
                        val still = remember {
                            context.assets.open("schedule-step-$number.jpg").use(BitmapFactory::decodeStream)
                                .asImageBitmap()
                        }
                        Image(still, null, Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)))
                    }
                }
            } else {
                AndroidView(
                    ::LoopingVideo,
                    Modifier.aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(24.dp)),
                )
            }
        }
        MainButton("Got it", onClick = onDone)
    }
}

/** True if the user has switched animations off in Android's settings. */
fun animationsOff(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** Plays the video over and over, with no controls. It has no sound track. */
private class LoopingVideo(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null

    init {
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        player = MediaPlayer().apply {
            context.assets.openFd("schedule-explainer.mp4").use {
                setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            setSurface(Surface(texture))
            isLooping = true
            setVolume(0f, 0f)
            setOnPreparedListener { it.start() }
            prepareAsync()
        }
    }

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        player?.release()
        player = null
        return true
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}

/** Pick when blocking starts and ends, and on which days. Nothing is saved until the button. */
@Composable
fun ScheduleEditor(
    saved: ScheduleTimes,
    isOn: Boolean,
    modifier: Modifier,
    onSave: (ScheduleTimes) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var times by remember { mutableStateOf(saved) }
    var picking by remember { mutableStateOf<String?>(null) }

    SpreadPage(modifier.padding(horizontal = 20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PageTitle("Schedule", onCancel)
            Column(Modifier.card()) {
                TimeRow("Start", times.start) { picking = "Start" }
                HorizontalDivider(color = Look.border)
                TimeRow("End", times.end) { picking = "End" }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DayOfWeek.entries.forEach { day ->
                    val on = day.value in times.days
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) Look.mint else Look.tile)
                            .toggleable(on, role = Role.Checkbox) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                times = times.copy(days = if (on) times.days - day.value else times.days + day.value)
                            }
                            .semantics { contentDescription = day.getDisplayName(TextStyle.FULL, Locale.UK) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            day.getDisplayName(TextStyle.NARROW, Locale.UK),
                            style = Look.detail,
                            fontWeight = FontWeight.SemiBold,
                            color = if (on) Look.onMint else Look.muted,
                        )
                    }
                }
            }
            Text(
                when {
                    times.days.isEmpty() -> "Choose at least one day."
                    times.length < 15 -> "Make the end at least 15 minutes after the start."
                    else -> "Starts by itself from the next ${clock(context, times.start)}. Ends at ${clock(context, times.end)}, or tap your Ciúnas."
                },
                style = Look.small,
            )
        }
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MainButton(if (isOn) "Save" else "Turn on schedule", enabled = times.isValid) { onSave(times) }
            LinkButton("Cancel", onClick = onCancel)
        }
    }

    picking?.let { which ->
        TimePopup(
            which,
            if (which == "Start") times.start else times.end,
            onClose = { picking = null },
        ) { times = if (which == "Start") times.copy(start = it) else times.copy(end = it) }
    }
}

@Composable
private fun TimeRow(name: String, minutes: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = Look.rowTitle, modifier = Modifier.weight(1f))
        Text(
            clock(LocalContext.current, minutes),
            style = Look.rowTitle,
            color = Look.mint,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Look.tile)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePopup(title: String, minutes: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val picker = rememberTimePickerState(minutes / 60, minutes % 60, DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title, style = Look.rowTitle, fontSize = 20.sp) },
        text = {
            Box(Modifier.fillMaxWidth().height(400.dp).verticalScroll(rememberScrollState())) { TimePicker(picker) }
        },
        confirmButton = {
            TextButton(onClick = {
                onPick(picker.hour * 60 + picker.minute)
                onClose()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** "22:30", or "10:30 pm" if that is how the phone shows the time. */
fun clock(context: Context, minutes: Int): String {
    val at = LocalDate.now().atTime(LocalTime.of(minutes / 60, minutes % 60)).atZone(ZoneId.systemDefault())
    return DateFormat.getTimeFormat(context).format(Date.from(at.toInstant()))
}

/** "every day", "weekdays", "weekends" or "Mon, Wed". */
fun daysText(days: Set<Int>): String = when (days) {
    (1..7).toSet() -> "every day"
    (1..5).toSet() -> "weekdays"
    setOf(6, 7) -> "weekends"
    else -> days.sorted().joinToString(", ") { DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, Locale.UK) }
}
