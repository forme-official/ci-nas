package com.formeofficial.ciunas.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.graphics.toColorInt
import com.formeofficial.ciunas.R
import com.formeofficial.ciunas.core.PlacedStamp
import com.formeofficial.ciunas.core.StampCard
import com.formeofficial.ciunas.core.StampCards
import com.formeofficial.ciunas.core.StampCatalog
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Paper colours for the stamp card. */
private object Paper {
    val card = Color(0xFFEEE6D6)
    val stamp = Color(0xFFF5F0E3)
    val ink = Color(0xFF1A1A17)
    val faint = Color(0xFF8F8778)
    val slotLine = Color(0xFFC9BFAB)
    val green = Color(0xFF2D5A3D)
    val readyFill = Color(0xFFD3EBDC)
}

private const val STAMP_SHAPE = 160f / 196f
private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", Locale.UK)

/** The cream paper card with 20 stamp slots, 5 across. */
@Composable
fun StampCardView(
    card: StampCard,
    catalog: StampCatalog,
    /** Time left today before the next stamp, or null to leave it out. */
    toGo: Long? = null,
    canStamp: Boolean = false,
    onStamp: () -> Unit = {},
    dropNewest: Boolean = false,
    /** Null when the card is only shown. */
    onTapStamp: ((PlacedStamp) -> Unit)? = null,
) {
    val month = StampCards.monthName(card.month)
    val title = catalog.county(card.month)?.let { "$month in $it" } ?: "$month card"
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Paper.card).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row {
            Text(
                title, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = Paper.ink,
                modifier = Modifier.weight(1f).alignByBaseline(),
            )
            Text(
                "${card.stamps.size} of ${StampCards.SLOTS}",
                fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Paper.green,
                modifier = Modifier.alignByBaseline(),
            )
        }
        Text(
            buildAnnotatedString {
                append("Fill the card to get ${catalog.percent}% off at ")
                // Opens the shop. On a shared picture it is just the address.
                val look = SpanStyle(Paper.green, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)
                withLink(LinkAnnotation.Url(catalog.shopUrl, TextLinkStyles(look))) {
                    append(catalog.shopUrl.removePrefix("https://"))
                }
            },
            style = Look.detail,
            color = Paper.ink.copy(alpha = 0.7f),
            modifier = Modifier.padding(bottom = 4.dp),
        )
        repeat(StampCards.SLOTS / 5) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(5) { column ->
                    val index = row * 5 + column
                    Box(Modifier.weight(1f).aspectRatio(STAMP_SHAPE)) {
                        val stamp = card.stamps.getOrNull(index)
                        when {
                            stamp != null -> StampView(
                                stamp,
                                Color(catalog.color(card.month).toColorInt()),
                                drop = dropNewest && index == card.stamps.lastIndex,
                                onTap = onTapStamp?.let { { it(stamp) } },
                            )
                            index == card.stamps.size && canStamp -> ReadySlot(onStamp)
                            else -> EmptySlot(
                                index + 1,
                                note = if (index == card.stamps.size) toGo?.let { "${spacedDuration(it)} to go" } else null,
                                badge = if (index == StampCards.SLOTS - 1) "${catalog.percent}%" else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A placed stamp, slightly tilted, sometimes with a dated postmark. */
@Composable
private fun BoxScope.StampView(stamp: PlacedStamp, postmark: Color, drop: Boolean, onTap: (() -> Unit)?) {
    // The stamper drop: lands from above, a little bigger, then settles.
    val fall = remember(stamp.day) { Animatable(if (drop) 1f else 0f) }
    LaunchedEffect(stamp.day) {
        fall.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
    }
    val said = "Stamp, ${stamp.day.format(dayMonth)}"
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val scale = 1f + 0.6f * fall.value
                scaleX = scale
                scaleY = scale
                translationY = -36.dp.toPx() * fall.value
                alpha = 1f - fall.value.coerceIn(0f, 1f)
                rotationZ = stamp.tilt
            }
            .then(
                if (onTap == null) Modifier
                else Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onTap)
            )
    ) {
        Image(
            painterResource(StampCatalog.picture(LocalContext.current, stamp.art)),
            contentDescription = said,
            modifier = Modifier.fillMaxSize(),
        )
    }
    if (stamp.postmark) {
        Box(
            Modifier.align(Alignment.TopEnd).offset(6.dp, 6.dp).requiredSize(30.dp).rotate(-12f)
                .graphicsLayer { alpha = 1f - fall.value.coerceIn(0f, 1f) }
                .border(1.5.dp, postmark.copy(alpha = 0.75f), CircleShape).padding(3.dp)
                .border(0.75.dp, postmark.copy(alpha = 0.5f), CircleShape)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            FixedText(stamp.day.format(DateTimeFormatter.ofPattern("d MMM", Locale.UK)).uppercase(), 6f, postmark.copy(alpha = 0.85f), FontWeight.Bold)
        }
    }
}

/** Text in a space that can't grow, so it keeps its size whatever the phone's text size. */
@Composable
private fun FixedText(text: String, size: Float, color: Color, weight: FontWeight) {
    val density = LocalDensity.current
    val sp = with(density) { size.dp.toSp() }
    Text(text, fontSize = sp, lineHeight = sp * 1.15f, color = color, fontWeight = weight, textAlign = TextAlign.Center)
}

/** Today's slot once an hour is blocked. Stamped by holding it. */
@Composable
private fun ReadySlot(onStamp: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val stampNow by rememberUpdatedState(onStamp)
    var pressing by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressing) 0.92f else 1f, tween(200), label = "press")
    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(Paper.readyFill)
            .dashedEdge(Paper.green, 1.5f, 4f, 3f)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressing = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tryAwaitRelease()
                        pressing = false
                    },
                    onLongPress = { stampNow() },
                )
            }
            .clearAndSetSemantics {
                contentDescription = "Today's stamp is ready"
                role = Role.Button
                onClick("Stamp") {
                    stampNow()
                    true
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(painterResource(R.drawable.ic_stamper), null, tint = Paper.green, modifier = Modifier.size(26.dp))
        FixedText("Hold to\nstamp", 10f, Paper.green, FontWeight.SemiBold)
    }
}

/** An empty slot: its number, and maybe "40 m to go" or the reward badge. */
@Composable
private fun BoxScope.EmptySlot(number: Int, note: String?, badge: String?) {
    Column(
        Modifier.fillMaxSize().dashedEdge(Paper.slotLine, 1f, 2f, 3f)
            .clearAndSetSemantics { contentDescription = if (note == null) "Empty slot $number" else "Slot $number, $note" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        FixedText("$number", 19f, Paper.faint, FontWeight.Normal)
        if (note != null) FixedText(note, 9.5f, Paper.faint, FontWeight.Medium)
    }
    if (badge != null) {
        Box(
            Modifier.align(Alignment.TopEnd).offset(8.dp, (-8).dp).requiredSize(32.dp)
                .clip(CircleShape).background(Paper.green).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) { FixedText(badge, 10f, Color.White, FontWeight.Bold) }
    }
}

private fun Modifier.dashedEdge(color: Color, width: Float, on: Float, off: Float) = drawBehind {
    drawRect(
        color,
        style = Stroke(width.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(on.dp.toPx(), off.dp.toPx()))),
    )
}

// A tapped stamp

/** A tapped stamp, shown large. It turns over by itself to say what it is. Tap to turn it back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StampFlipSheet(stamp: PlacedStamp, about: StampCatalog.About?, onClose: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    var back by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    val angle by animateFloatAsState(if (back) 180f else 0f, tween(600, easing = FastOutSlowInEasing), label = "flip")
    LaunchedEffect(Unit) {
        // A moment to see the picture first.
        delay(700)
        if (!touched) back = true
    }
    val stamped = "Stamped ${stamp.day.format(dayMonth)}"
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Look.card,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(
                Modifier
                    .width(230.dp)
                    .aspectRatio(STAMP_SHAPE)
                    .clickable(remember { MutableInteractionSource() }, null) {
                        touched = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        back = !back
                    }
                    .graphicsLayer {
                        rotationY = angle
                        cameraDistance = 14f
                    }
                    .clearAndSetSemantics {
                        contentDescription =
                            if (about == null) stamped else "${about.title}, ${about.place}. ${about.text} $stamped."
                    },
            ) {
                // Swaps sides when it is edge-on.
                if (angle < 90f) {
                    Image(
                        painterResource(StampCatalog.picture(LocalContext.current, stamp.art)), null, Modifier.fillMaxSize()
                    )
                } else {
                    Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) { StampBack(about, stamped) }
                }
            }
            Text("Tap the stamp to turn it over", style = Look.small)
        }
    }
}

@Composable
private fun StampBack(about: StampCatalog.About?, stamped: String) {
    val assets = LocalContext.current.assets
    // Old Irish manuscript lettering, and a plain book face so the line about the place is easy to read.
    val heading = remember { FontFamily(Font("Fonts/UncialAntiqua-Regular.ttf", assets)) }
    val book = remember { FontFamily(Font("Fonts/EBGaramond-Medium.ttf", assets)) }
    // Sized to the stamp, not to the phone's text size. The whole back is read out by TalkBack.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, 1f)) {
        Column(
            Modifier.fillMaxSize().background(Paper.stamp).padding(9.dp).border(1.5.dp, Paper.ink).padding(11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(about?.place ?: "Ireland", fontFamily = heading, fontSize = 14.sp, color = Paper.green)
            Text(
                about?.title ?: "Stamp", fontFamily = heading, fontSize = 20.sp, lineHeight = 24.sp, color = Paper.ink,
                textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 6.dp),
            )
            if (about != null) {
                Text(
                    about.text, fontFamily = book, fontSize = 17.sp, lineHeight = 20.sp,
                    color = Paper.ink.copy(alpha = 0.8f), textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(stamped, fontFamily = book, fontSize = 13.sp, color = Paper.ink.copy(alpha = 0.65f))
        }
    }
}

// Full card

/** Shown when the card is full: the card, the code, Shop FORME and Share. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardCompleteSheet(card: StampCard, catalog: StampCatalog, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picture = rememberGraphicsLayer()
    var copied by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Look.background,
    ) {
        // Drawn out of sight, ready to share.
        ShareCard(card, catalog, Modifier.drawWithContent {
            picture.record { this@drawWithContent.drawContent() }
        })
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Card complete!", style = Look.bigTitle)
            Text(
                "Here's ${catalog.percent}% off a Ciúnas for someone who needs one, or anything else from FORME for you.",
                style = Look.body, fontSize = 16.sp, textAlign = TextAlign.Center,
            )
            StampCardView(card, catalog)
            Column(
                Modifier.fillMaxWidth().card().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Your code", style = Look.small, color = Look.muted)
                if (card.code != null) {
                    SelectionContainer {
                        Text(card.code, fontFamily = FontFamily.Monospace, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Look.text, modifier = Modifier.padding(top = 10.dp))
                    }
                    LinkButton(if (copied) "Copied" else "Copy") {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("FORME code", card.code))
                        copied = true
                    }
                } else {
                    Text(
                        "Your code isn't in this version of the app yet. Email us a screenshot of this page and we'll send it.",
                        style = Look.body, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
            MainButton("Shop FORME") {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(catalog.shopUrl)))
                } catch (_: ActivityNotFoundException) {
                    // No browser.
                }
            }
            OutlineButton("Share my card") {
                scope.launch { share(context, picture.toImageBitmap().asAndroidBitmap()) }
            }
            Text(
                "Code not working? Email us at $SUPPORT_EMAIL with a screenshot of this page.",
                style = Look.small, textAlign = TextAlign.Center,
            )
        }
    }
}

/** A 1080×1920 picture of the finished card, for Instagram Stories. Takes up no room on screen. */
@Composable
private fun ShareCard(card: StampCard, catalog: StampCatalog, record: Modifier) {
    CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
        Box(
            Modifier.layout { measurable, _ ->
                val content = measurable.measure(Constraints.fixed(1080, 1920))
                layout(0, 0) { content.place(0, 0) }
            }.clearAndSetSemantics {}
        ) {
            Column(
                record.fillMaxSize().background(Look.background).padding(horizontal = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
            ) {
                Text(
                    "I won back 20 days\nwith Ciúnas",
                    fontSize = 25.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, color = Look.text, textAlign = TextAlign.Center,
                )
                StampCardView(card, catalog)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ciúnas by", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Look.secondary)
                    Image(
                        painterResource(R.drawable.forme_logo), null,
                        Modifier.clip(RoundedCornerShape(8.dp)).background(Look.logoBadge)
                            .padding(horizontal = 9.dp, vertical = 6.dp).height(15.dp),
                    )
                }
            }
        }
    }
}

private suspend fun share(context: Context, picture: Bitmap) {
    val file = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "share").apply { mkdirs() }
        File(folder, "ciunas-card.png").also { file ->
            // The layer's picture lives in graphics memory, which can't be saved directly.
            val copy = picture.copy(Bitmap.Config.ARGB_8888, false)
            file.outputStream().use { copy.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, "Share my card"))
}
