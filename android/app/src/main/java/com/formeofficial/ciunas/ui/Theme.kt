package com.formeofficial.ciunas.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.formeofficial.ciunas.R

/** The app's approved dark look, the same as on iPhone (brief section 4b). */
object Look {
    val background = Color(0xFF0F1412)
    val card = Color(0xFF19211D)
    val tile = Color(0xFF222C27)
    val border = Color(0xFF2C3832)
    val tabBar = Color(0xFF131A16)
    val text = Color(0xFFF1F4F1)
    val secondary = Color(0xFFC5CEC8)
    val muted = Color(0xFFA3B0A8)
    val mint = Color(0xFF8EDDB0)
    val onMint = Color(0xFF0B1A12)
    val ring = Color(0xFF2F5A45)
    val logoBadge = Color(0xFFF0F1F0)

    val title = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = text)
    val bigTitle = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, color = text)
    val rowTitle = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = text)
    val body = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, color = secondary)
    val detail = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, color = muted)
    val small = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = secondary)
}

@Composable
fun CiunasTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Look.mint,
            onPrimary = Look.onMint,
            background = Look.background,
            onBackground = Look.text,
            surface = Look.background,
            onSurface = Look.text,
            onSurfaceVariant = Look.secondary,
            surfaceContainer = Look.card,
            surfaceContainerLow = Look.card,
            surfaceContainerHigh = Look.card,
            surfaceContainerHighest = Look.tile,
            // The chosen parts of Android's clock.
            primaryContainer = Look.mint,
            onPrimaryContainer = Look.onMint,
            tertiaryContainer = Look.mint,
            onTertiaryContainer = Look.onMint,
            outline = Look.border,
            outlineVariant = Look.border,
        ),
        content = content,
    )
}

// Buttons

private val buttonShape = RoundedCornerShape(18.dp)
private val buttonText = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)

/** Main button: mint, 56dp tall, 18dp corners. Gives a little under the finger. */
@Composable
fun MainButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = buttonShape,
        interactionSource = touches,
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = Look.mint.copy(alpha = 0.4f),
            disabledContentColor = Look.onMint,
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressIn(touches),
    ) { Text(text, style = buttonText) }
}

/** Outlined mint button, used for "Tap Ciúnas to stop". */
@Composable
fun OutlineButton(text: String, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        shape = buttonShape,
        border = BorderStroke(1.5.dp, Look.mint),
        interactionSource = touches,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressIn(touches),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.padding(end = 10.dp).size(24.dp))
        }
        Text(text, style = buttonText)
    }
}

/** Text-only mint button. */
@Composable
fun LinkButton(
    text: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp)) {
        Text(text, style = Look.detail, color = Look.mint, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Modifier.pressIn(touches: MutableInteractionSource): Modifier {
    val pressed by touches.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(100), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

// Building blocks

/** Rounded dark card with a thin border. */
fun Modifier.card(radius: Dp = 24.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return clip(shape).background(Look.card).border(1.dp, Look.border, shape)
}

/** A full-screen page, spread from top to bottom. Scrolls only when it can't fit. */
@Composable
fun SpreadPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            verticalArrangement = Arrangement.SpaceBetween,
            content = content,
        )
    }
}

/** A page of boxes that scrolls. */
@Composable
fun ScrollPage(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

/** The small ? button. Tapping it shows a short explanation, maybe with a second button. */
@Composable
fun HelpButton(title: String, text: String, extra: Pair<String, () -> Unit>? = null) {
    var shown by remember { mutableStateOf(false) }
    IconButton(onClick = { shown = true }) {
        Icon(
            painterResource(R.drawable.ic_help),
            contentDescription = "What is $title?",
            tint = Look.muted,
            modifier = Modifier.size(22.dp),
        )
    }
    if (shown) {
        Popup(
            title, text, confirm = "OK", onConfirm = {}, onClose = { shown = false },
            cancel = extra?.first, onCancel = extra?.second ?: {},
        )
    }
}

/** A popup with one or two buttons. Either one closes it. */
@Composable
fun Popup(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onClose: () -> Unit,
    cancel: String? = null,
    onCancel: () -> Unit = {},
    extra: @Composable () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title, style = Look.rowTitle, fontSize = 20.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(text, style = Look.detail, color = Look.secondary)
                extra()
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onClose()
                onConfirm()
            }) { Text(confirm) }
        },
        dismissButton = cancel?.let {
            {
                TextButton(onClick = {
                    onClose()
                    onCancel()
                }) { Text(it) }
            }
        },
    )
}

/** Square icon on a tile. The large version is for setup pages. */
@Composable
fun IconTile(@DrawableRes icon: Int, large: Boolean = false) {
    val size = if (large) 88.dp else 40.dp
    val shape = RoundedCornerShape(if (large) 28.dp else 12.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(if (large) Look.card else Look.tile)
            .then(if (large) Modifier.border(1.dp, Look.border, shape) else Modifier),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = Look.mint,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}

/** One box in Settings: icon, title with ?, a line of detail, and an action on the right. */
@Composable
fun SettingsRow(
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    onClick: () -> Unit,
    help: String? = null,
    action: String? = null,
    enabled: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        IconTile(icon)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = Look.rowTitle, modifier = Modifier.weight(1f, fill = false))
                if (help != null) HelpButton(title, help)
            }
            Text(detail, style = Look.detail)
        }
        if (action != null) {
            Text(
                action,
                style = Look.detail,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) Look.mint else Look.mint.copy(alpha = 0.4f),
            )
        } else {
            Icon(painterResource(R.drawable.ic_chevron), null, tint = Look.muted, modifier = Modifier.size(20.dp))
        }
    }
}

/** "Made by" and the FORME logo on its light badge. */
@Composable
fun MadeByForme(modifier: Modifier = Modifier, after: String? = null) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Made by", style = Look.small)
        Image(
            painterResource(R.drawable.forme_logo),
            contentDescription = "FORME",
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Look.logoBadge)
                .padding(horizontal = 12.dp, vertical = 7.dp)
                .size(width = 94.dp, height = 16.dp),
        )
        if (after != null) Text(after, style = Look.small)
    }
}

/**
 * Big round lock on Home: grey and open when off, mint and closed when on.
 * While off, the outer ring pulses slowly to show it can be tapped. All of it
 * stays still if animations are switched off in Android's settings.
 */
@Composable
fun LockCircle(isOn: Boolean, pulses: Boolean) {
    val closed by animateFloatAsState(if (isOn) 1f else 0f, tween(400), label = "lock")
    val fill by animateColorAsState(if (isOn) Look.mint else Look.card, tween(400), label = "fill")
    val ring by animateColorAsState(if (isOn) Look.ring else Look.border, tween(400), label = "ring")
    val ink by animateColorAsState(if (isOn) Look.onMint else Look.secondary, tween(400), label = "ink")
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "pulse"
    )
    Canvas(Modifier.size(180.dp)) {
        val grow = if (pulses) pulse else 0f
        drawCircle(
            ring.copy(alpha = 1f - 0.45f * grow),
            radius = 84.dp.toPx() * (1f + 0.06f * grow),
            style = Stroke(1.dp.toPx()),
        )
        drawCircle(fill, radius = 62.dp.toPx())
        if (!isOn) drawCircle(Look.border, radius = 62.dp.toPx(), style = Stroke(1.dp.toPx()))

        val line = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round)
        val width = 30.dp.toPx()
        val height = 24.dp.toPx()
        val left = center.x - width / 2
        val top = center.y - 2.dp.toPx()
        drawRoundRect(
            ink, Offset(left, top), Size(width, height), CornerRadius(4.dp.toPx()), style = line
        )
        // The shackle: its right leg lifts clear of the body when open.
        val reach = 9.dp.toPx()
        val lift = 7.dp.toPx() * (1f - closed)
        val bend = top - 9.dp.toPx() - lift
        val shackle = Path().apply {
            moveTo(center.x - reach, top)
            lineTo(center.x - reach, bend)
            cubicTo(
                center.x - reach, bend - 12.dp.toPx(),
                center.x + reach, bend - 12.dp.toPx(),
                center.x + reach, bend,
            )
            lineTo(center.x + reach, top - lift)
        }
        drawPath(shackle, ink, style = line)
    }
}

/** Small labelled value, such as "Started 09:12". */
@Composable
fun InfoTile(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.card(18.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = Look.small, color = Look.muted)
        Text(value, style = Look.rowTitle, fontSize = 20.sp)
    }
}


/** One soft mint glow round the screen edges as blocking starts, about 1.2 seconds. */
@Composable
fun StartGlow(starts: Int) {
    val glow = remember { Animatable(0f) }
    LaunchedEffect(starts) {
        if (starts == 0) return@LaunchedEffect
        glow.animateTo(0.9f, tween(450))
        glow.animateTo(0f, tween(750))
    }
    if (glow.value > 0f) {
        Canvas(Modifier.fillMaxSize()) {
            // Thin outlines that fade inwards look soft without needing blur, which older phones lack.
            val steps = 14
            repeat(steps) { step ->
                val inset = step * 2.dp.toPx()
                val strength = (1f - step / steps.toFloat()).let { it * it }
                drawRoundRect(
                    Look.mint.copy(alpha = glow.value * strength),
                    Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset),
                    CornerRadius((40.dp.toPx() - inset).coerceAtLeast(0f)), style = Stroke(2.5.dp.toPx()),
                )
            }
        }
    }
}
