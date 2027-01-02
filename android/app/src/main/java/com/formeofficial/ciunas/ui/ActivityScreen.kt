package com.formeofficial.ciunas.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.formeofficial.ciunas.AppState
import com.formeofficial.ciunas.R
import com.formeofficial.ciunas.core.ActivityStats
import com.formeofficial.ciunas.core.PlacedStamp
import com.formeofficial.ciunas.core.StampCards
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

/** The time now, kept up to date while on screen. */
@Composable
fun rememberNow(every: Long = 10_000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(every) {
        while (true) {
            now = System.currentTimeMillis()
            delay(every)
        }
    }
    return now
}

/**
 * Activity tab: time won back this month, today's progress, and the stamp card.
 * The other numbers are one tap away in Breakdown. Built only from the start and
 * stop times saved on this phone.
 */
@Composable
fun ActivityScreen(state: AppState, modifier: Modifier, openBreakdown: () -> Unit) {
    val now = maxOf(rememberNow(), state.block.startedAt)
    val stats = remember(now, state.sessions, state.block) {
        ActivityStats(state.sessions, state.block.startedAt, now)
    }
    val today = stats.today
    val card = StampCards.current(state.cards, today)
    val stamped = StampCards.stampedToday(card, today)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<PlacedStamp?>(null) }
    var showComplete by remember { mutableStateOf(false) }
    var justStamped by remember { mutableStateOf(false) }

    ScrollPage(modifier) {
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Activity", style = Look.title)
            HelpButton(
                "Activity",
                "Block for an hour in a day to earn that day's stamp. Tap a stamp to turn it over and see what it is. Fill 20 in a month to get money off at FORME. Worked out from your block times, which stay on this phone.",
            )
        }
        WonBack(state, stats.timeThisMonth, today)
        TodayBar(stats.blockedToday, stamped)
        StampCardView(
            card = card,
            catalog = state.catalog,
            toGo = (StampCards.DAILY_GOAL - stats.blockedToday).takeIf { it > 0 && !stamped },
            canStamp = StampCards.canStamp(card, stats.blockedToday, today),
            onStamp = {
                justStamped = true
                if (state.stamp(stats.blockedToday)) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (StampCards.current(state.cards, today).isFull) scope.launch {
                        delay(800)
                        showComplete = true
                    }
                }
            },
            dropNewest = justStamped,
            onTapStamp = { open = it },
        )
        if (card.isFull) MainButton("See your discount code") { showComplete = true }
        Row(
            Modifier.fillMaxWidth().card().clickable(onClick = openBreakdown).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Breakdown", style = Look.rowTitle)
                Text("${spacedDuration(stats.timeLast7Days)} in the last 7 days", style = Look.detail)
            }
            Icon(painterResource(R.drawable.ic_chevron), null, tint = Look.muted, modifier = Modifier.size(20.dp))
        }
    }

    open?.let { StampFlipSheet(it, state.catalog.about[it.art]) { open = null } }
    if (showComplete && card.isFull) CardCompleteSheet(card, state.catalog) { showComplete = false }
}

/** "Won back this month", the big number, and a comparison to make it feel real. */
@Composable
private fun WonBack(state: AppState, total: Long, today: LocalDate) {
    // Rolls up from the last number shown.
    var shown by remember { mutableFloatStateOf(state.wonBackShown.toFloat()) }
    LaunchedEffect(total) {
        animate(shown, total.toFloat(), animationSpec = tween(500, delayMillis = 100, easing = FastOutSlowInEasing)) { value, _ ->
            shown = value
        }
        shown = total.toFloat()
        state.wonBackShown = total
    }
    val minutes = (shown / 60_000).toInt()
    Column(Modifier.fillMaxWidth()) {
        Text("Won back this month", style = Look.body, fontSize = 20.sp)
        Row(Modifier.clearAndSetSemantics { contentDescription = spacedDuration(total) }) {
            Text(
                if (minutes < 60) "$minutes" else "${minutes / 60}",
                fontSize = 96.sp, lineHeight = 100.sp, fontWeight = FontWeight.Bold, color = Look.mint,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                if (minutes < 60) "m" else "h",
                fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Look.mint,
                modifier = Modifier.alignByBaseline().padding(start = 4.dp),
            )
        }
        comparison(total, today)?.let {
            Text(it, style = Look.body, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = Look.text)
        }
    }
}

private class Thing(val one: String, val many: String, val hours: Double)

private val things = listOf(
    Thing("film", "films", 2.0),
    Thing("book", "books", 7.0),
    Thing("walk round Lough Gill", "walks round Lough Gill", 3.0),
    Thing("coffee with a friend", "coffees with a friend", 1.0),
    Thing("trad session", "trad sessions", 3.0),
    Thing("swim at Strandhill", "swims at Strandhill", 1.5),
)

/** "That's 7 films, or 2 books." The pair changes each day. Skips anything that would be 0. */
fun comparison(millis: Long, today: LocalDate): String? {
    val hours = millis / 3_600_000.0
    val first = (today.toEpochDay() % things.size).toInt()
    val shown = (things.drop(first) + things.take(first)).mapNotNull {
        val count = (hours / it.hours).toInt()
        if (count == 0) null else "$count ${if (count == 1) it.one else it.many}"
    }
    return when (shown.size) {
        0 -> null
        1 -> "That's ${shown[0]}."
        else -> "That's ${shown[0]}, or ${shown[1]}."
    }
}

/** "40 m", "1 h", "1 h 10 m" */
fun spacedDuration(millis: Long): String {
    val minutes = (millis / 60_000).coerceAtLeast(0)
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0L -> "$rest m"
        rest == 0L -> "$hours h"
        else -> "$hours h $rest m"
    }
}

/** Progress to today's stamp. */
@Composable
private fun TodayBar(blocked: Long, stamped: Boolean) {
    val reached = blocked >= StampCards.DAILY_GOAL
    Column(
        Modifier.fillMaxWidth().card(18.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row {
            Text("Today", style = Look.body, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text(
                when {
                    stamped -> "Stamped. See you tomorrow."
                    reached -> "Stamp ready"
                    else -> "${spacedDuration(blocked)} of ${spacedDuration(StampCards.DAILY_GOAL)}"
                },
                style = Look.body,
                fontSize = 16.sp,
                color = if (reached || stamped) Look.mint else Look.secondary,
                fontWeight = if (reached || stamped) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Look.tile)) {
            Box(
                Modifier.fillMaxWidth((blocked.toFloat() / StampCards.DAILY_GOAL).coerceIn(0f, 1f))
                    .fillMaxHeight().clip(CircleShape).background(Look.mint)
            )
        }
    }
}

// Breakdown

private val grid = listOf(Color(0xFF34423B), Color(0xFF2F5A45), Color(0xFF4E9A73), Color(0xFF8EDDB0))

/** The last 7 days, the 4-week grid, recent sessions and past cards. */
@Composable
fun BreakdownScreen(state: AppState, modifier: Modifier, onBack: () -> Unit) {
    val now = maxOf(rememberNow(), state.block.startedAt)
    val stats = remember(now, state.sessions, state.block) {
        ActivityStats(state.sessions, state.block.startedAt, now)
    }
    ScrollPage(modifier) {
        PageTitle("Breakdown", onBack)
        Text("Last 7 days", style = Look.rowTitle)
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val tile = Modifier.weight(1f).fillMaxHeight()
            StatTile("${stats.sessionsLast7Days}", "Sessions", tile)
            StatTile(durationText(stats.timeLast7Days), "Time blocked", tile)
            StatTile(durationText(stats.longestLast7Days), "Longest session", tile)
        }
        FourWeeks(stats.days)
        RecentSessions(stats.recent, stats.today)
        PastCards(state, stats.today)
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    Column(modifier.card(18.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = Look.rowTitle, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, style = Look.small, color = Look.muted)
    }
}

@Composable
private fun FourWeeks(days: List<ActivityStats.Day>) {
    Column(Modifier.fillMaxWidth().card().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("Last 4 weeks", style = Look.rowTitle, modifier = Modifier.weight(1f))
            Text("Less", style = Look.small, color = Look.muted)
            grid.forEach { Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(it)) }
            Text("More", style = Look.small, color = Look.muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            "MTWTFSS".forEach {
                Text("$it", style = Look.small, color = Look.muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        days.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                week.forEach { DayCell(it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCell(day: ActivityStats.Day, modifier: Modifier) {
    val shape = RoundedCornerShape(8.dp)
    val said = "${day.date.format(longDay)}: ${durationText(day.blocked)} blocked"
    val cell = modifier.height(30.dp)
    when {
        day.isFuture -> Box(cell.drawBehind {
            drawRoundRect(
                Look.border,
                cornerRadius = CornerRadius(8.dp.toPx()),
                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
            )
        })
        day.isToday -> Box(
            cell.semantics { contentDescription = said }
                .border(2.dp, Look.text, RoundedCornerShape(10.dp)).padding(4.dp)
                .clip(RoundedCornerShape(6.dp)).background(shade(day.blocked))
        )
        else -> Box(cell.semantics { contentDescription = said }.clip(shape).background(shade(day.blocked)))
    }
}

/** No time, under 1 hour, under 3 hours, 3 hours or more. */
private fun shade(blocked: Long): Color = grid[
    when {
        blocked < 60_000 -> 0
        blocked < 3_600_000 -> 1
        blocked < 3 * 3_600_000 -> 2
        else -> 3
    }
]

private val longDay = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)

@Composable
private fun RecentSessions(recent: List<ActivityStats.Recent>, today: LocalDate) {
    val clock = DateFormat.getTimeFormat(LocalContext.current)
    Column(Modifier.fillMaxWidth().card()) {
        Text("Recent sessions", style = Look.rowTitle, modifier = Modifier.padding(18.dp, 16.dp, 18.dp, 8.dp))
        if (recent.isEmpty()) {
            Text(
                "No sessions yet. Your blocks will show here.",
                style = Look.detail,
                modifier = Modifier.padding(18.dp, 0.dp, 18.dp, 16.dp),
            )
        }
        recent.forEachIndexed { index, item ->
            val session = item.session
            if (index > 0) HorizontalDivider(color = Look.border)
            Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(dayName(session.start, today), style = Look.detail, fontWeight = FontWeight.SemiBold, color = Look.text)
                    val end = if (item.isRunning) "now" else clock.format(Date(session.end))
                    Text("${clock.format(Date(session.start))} to $end", style = Look.small, color = Look.muted)
                }
                if (item.isRunning) {
                    Text(
                        "Blocking now",
                        style = Look.small,
                        fontWeight = FontWeight.SemiBold,
                        color = Look.onMint,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Look.mint)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                } else {
                    Text(durationText(session.length), style = Look.detail, fontWeight = FontWeight.SemiBold, color = Look.text)
                }
            }
        }
    }
}

private fun dayName(time: Long, today: LocalDate): String {
    val day = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()
    return when {
        day == today -> "Today"
        day == today.minusDays(1) -> "Yesterday"
        day > today.minusDays(6) -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)
        else -> day.format(DateTimeFormatter.ofPattern("d MMMM", Locale.UK))
    }
}

@Composable
private fun PastCards(state: AppState, today: LocalDate) {
    val past = StampCards.past(state.cards, today)
    if (past.isEmpty()) return
    Column(Modifier.fillMaxWidth().card()) {
        Text("Past cards", style = Look.rowTitle, modifier = Modifier.padding(18.dp, 16.dp, 18.dp, 8.dp))
        past.forEachIndexed { index, card ->
            if (index > 0) HorizontalDivider(color = Look.border)
            Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text(
                    StampCards.monthName(card.month),
                    style = Look.detail, fontWeight = FontWeight.SemiBold, color = Look.text,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (card.isFull) "Card full" else "Card closed: ${card.stamps.size} of ${StampCards.SLOTS}",
                    style = Look.detail,
                    color = if (card.isFull) Look.mint else Look.muted,
                )
            }
        }
    }
}
