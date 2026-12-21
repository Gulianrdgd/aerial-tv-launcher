package nl.julian.aerial.ui.widgets

import nl.julian.aerial.theme.GoogleSansFlex
import nl.julian.aerial.theme.DisplayClockStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import android.os.Build
import androidx.compose.foundation.layout.Spacer
import nl.julian.aerial.ui.FocusStyle
import nl.julian.aerial.data.TopBarStyle
import androidx.compose.ui.unit.Dp
import nl.julian.aerial.data.TopTile
import nl.julian.aerial.data.wifiBarsFlow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import nl.julian.aerial.data.ClockFace
import nl.julian.aerial.data.networkFlow
import nl.julian.aerial.data.lowStorageFlow
import nl.julian.aerial.data.bluetoothOnFlow
import nl.julian.aerial.data.NetKind
import nl.julian.aerial.data.vpnFlow
import nl.julian.aerial.data.downloadRateFlow
import nl.julian.aerial.data.formatRate
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import androidx.compose.runtime.Immutable
import android.content.Intent
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import nl.julian.aerial.ui.Text
import nl.julian.aerial.ui.tr
import kotlinx.coroutines.delay
import nl.julian.aerial.data.ClockFormat
import nl.julian.aerial.data.NowPlaying
import nl.julian.aerial.data.Weather
import nl.julian.aerial.theme.ClockStyle
import nl.julian.aerial.theme.EyebrowStyle
import nl.julian.aerial.theme.FluidEasing
import nl.julian.aerial.theme.LocalSurfaces
import nl.julian.aerial.theme.PANEL_RADIUS
import nl.julian.aerial.theme.panel
import nl.julian.aerial.theme.topHighlight
import nl.julian.aerial.theme.Symbols
import nl.julian.aerial.ui.FocusSurface
import nl.julian.aerial.wallpaper.Aerial
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Height of the top bar: compact, so the aerial stays the main thing on screen. */
private val BAR_HEIGHT = 140.dp
private val BAR_RADIUS: Dp @Composable get() = PANEL_RADIUS
private val BAR_INSET = 12.dp
// Never below a small curve: with Square corners the bar's radius is smaller than its inset.
internal val INNER: Dp @Composable get() = (BAR_RADIUS - BAR_INSET).coerceAtLeast(4.dp)
/** Every tile in the bar shares this inner padding. */
internal val TILE_PADDING = 16.dp

/** Tile background: the theme's container, letting a little aerial through. */
@Composable
internal fun tileColor() = LocalSurfaces.current.high.copy(alpha = 0.88f)

/**
 * The top bar: one translucent bar with the clock, the weather and a
 * toolbar with inputs, notifications and settings. Optionally, between
 * them: what's playing ([showMusic]) or the aerial on screen ([showAerial]).
 */
@Composable
fun WidgetBand(
    clockFormat: ClockFormat,
    clockFace: ClockFace = ClockFace.Standard,
    media: NowPlaying?,
    clip: Aerial?,
    weather: Weather?,
    showWeather: Boolean,
    showAerial: Boolean,
    showMusic: Boolean,
    compactButtons: Boolean,
    notificationCount: Int,
    onOpenInputs: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** Shows a search button first in the rail. */
    onSearch: (() -> Unit)? = null,
    /** Makes the weather tile selectable, opening the forecast. */
    onWeather: (() -> Unit)? = null,
    status: StatusIcons = StatusIcons(),
    /** Left to right. */
    order: List<TopTile> = TopTile.entries,
    /** Focus targets for the toolbar buttons, so focus can return there when their panel closes. */
    railFocus: RailFocus = RailFocus(),
    style: TopBarStyle = TopBarStyle.Editorial,
) {
    if (style == TopBarStyle.Editorial) {
        EditorialBar(
            clockFormat, clockFace, if (showMusic) media else null, clip.takeIf { showAerial }, weather.takeIf { showWeather },
            onWeather, railFocus.weather, status, modifier,
        ) {
            ControlRail(notificationCount, onSearch, onOpenInputs, onOpenNotifications, onOpenSettings, railFocus, stacked = compactButtons, onPanel = true)
        }
        return
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(BAR_HEIGHT)
            .panel(RoundedCornerShape(BAR_RADIUS))
            .padding(BAR_INSET),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val playing = if (showMusic) media else null
        val middle = playing != null || showAerial
        // While music shows the weather narrows (dropping the place) so the
        // Now Playing card gets the room. With nothing in the middle the
        // clock and weather split the free space equally.
        val compact = playing != null
        val weatherWidth by animateDpAsState(if (compact) 132.dp else 196.dp, tween(500, easing = FluidEasing), label = "weatherW")
        order.forEach { part ->
            when (part) {
                TopTile.Clock -> ClockTile(
                    clockFormat, clockFace,
                    Modifier.fillMaxHeight().then(if (middle) Modifier.width(176.dp) else Modifier.weight(1f)), status,
                )
                TopTile.Middle -> when {
                    playing != null -> NowPlayingCard(playing, INNER, Modifier.weight(1f).fillMaxHeight())
                    showAerial -> NowShowingTile(clip, Modifier.weight(1f).fillMaxHeight())
                }
                TopTile.Weather -> weather?.takeIf { showWeather }?.let {
                    val size = if (middle) Modifier.width(weatherWidth) else Modifier.weight(1f)
                    WeatherTile(it, INNER, Modifier.fillMaxHeight().then(size).focusRequester(railFocus.weather), compact, wide = !middle, onClick = onWeather)
                }
                TopTile.Buttons -> ControlRail(
                    notificationCount, onSearch, onOpenInputs, onOpenNotifications, onOpenSettings, railFocus, stacked = compactButtons,
                )
            }
        }
    }
}

/**
 * Clock, Material 3 Expressive: hours and minutes each in their own filled
 * pill (primary and tertiary containers, so they follow the aerial's
 * colours), with the date underneath.
 */
@Composable
private fun ClockTile(format: ClockFormat, face: ClockFace, modifier: Modifier, status: StatusIcons = StatusIcons()) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    // Ticks exactly on the minute boundary, not every second.
    val now by produceState(Date()) {
        while (true) {
            value = Date()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val h24 = format.is24Hour(context)
    val hours = SimpleDateFormat(if (h24) "HH" else "h", Locale.getDefault()).format(now)
    val minutes = SimpleDateFormat("mm", Locale.getDefault()).format(now)

    Column(
        modifier
            .background(tileColor(), RoundedCornerShape(INNER))
            .topHighlight(RoundedCornerShape(INNER))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        when (face) {
            ClockFace.Standard -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DigitPill(hours, cs.primaryContainer, cs.onPrimaryContainer)
                DigitPill(minutes, cs.tertiaryContainer, cs.onTertiaryContainer)
            }
            ClockFace.Thin -> Text(
                "$hours:$minutes", maxLines = 1, color = cs.onSurface,
                style = ClockStyle.copy(fontWeight = FontWeight(250), fontSize = 54.sp, lineHeight = 58.sp),
            )
            ClockFace.Analog -> AnalogClock(now, 64.dp, cs.onSurface, cs.primary, cs.onSurfaceVariant.copy(alpha = 0.5f))
            ClockFace.Words -> Text(
                timeInWords(now), maxLines = 2, color = cs.onSurface, textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now),
                style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant, maxLines = 1,
            )
            StatusRow(status)
        }
    }
}

/** Which status icons the top bar shows. */
@Immutable
data class StatusIcons(
    val network: Boolean = false, val bluetooth: Boolean = false, val storage: Boolean = false,
    val vpn: Boolean = false, val speed: Boolean = false,
)

@Composable
private fun StatusRow(show: StatusIcons) {
    if (!show.network && !show.bluetooth && !show.storage && !show.vpn && !show.speed) return
    val app = LocalContext.current.applicationContext
    val net by remember { networkFlow(app) }.collectAsStateWithLifecycle(NetKind.Other)
    val bt by remember { bluetoothOnFlow(app) }.collectAsStateWithLifecycle(null)
    val low by remember { lowStorageFlow(app) }.collectAsStateWithLifecycle(false)
    val bars by remember { wifiBarsFlow(app) }.collectAsStateWithLifecycle(null)
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val icon: @Composable (Int, String, Color) -> Unit = { res, label, color ->
        Icon(painterResource(res), contentDescription = tr(label), tint = color, modifier = Modifier.size(16.dp))
    }
    if (show.network) when (net) {
        NetKind.Ethernet -> icon(Symbols.Ethernet, "Ethernet", tint)
        NetKind.WiFi -> icon(
            when (bars) { 1 -> Symbols.Wifi1; 2 -> Symbols.Wifi2; 3 -> Symbols.Wifi3; else -> Symbols.Wifi },
            bars?.let { "Wi-Fi, $it of 4 bars" } ?: "Wi-Fi", tint,
        )
        NetKind.Other -> icon(Symbols.Wifi, "Network", tint)
        NetKind.None -> icon(Symbols.Offline, "Offline", MaterialTheme.colorScheme.error)
    }
    if (show.bluetooth && bt == true) icon(Symbols.Bluetooth, "Bluetooth on", tint)
    if (show.storage && low) icon(Symbols.Storage, "Storage almost full", MaterialTheme.colorScheme.error)
    if (show.vpn) {
        val vpn by remember { vpnFlow(app) }.collectAsStateWithLifecycle(false)
        if (vpn) icon(Symbols.Vpn, "VPN on", tint)
    }
    if (show.speed) {
        val rate by remember { downloadRateFlow() }.collectAsStateWithLifecycle(null)
        rate?.let {
            icon(Symbols.Speed, "Download speed", tint)
            Text(formatRate(it), style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
        }
    }
}

@Composable
private fun DigitPill(text: String, container: Color, content: Color) {
    Box(
        Modifier
            .height(60.dp)
            .widthIn(min = 64.dp)
            .background(container, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = ClockStyle, color = content, maxLines = 1)
    }
}

/** The aerial on screen: its scenery as an eyebrow over its name. Display only. */
@Composable
private fun NowShowingTile(clip: Aerial?, modifier: Modifier) {
    Column(
        modifier
            .background(tileColor(), RoundedCornerShape(INNER))
            .topHighlight(RoundedCornerShape(INNER))
            .padding(horizontal = TILE_PADDING + 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            clip?.let { sceneryLabel(it.kind) }?.uppercase() ?: "NOW SHOWING",
            style = EyebrowStyle, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            clip?.title ?: "Aerials", style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun sceneryLabel(kind: String) = when (kind) {
    "city" -> "City"
    "nature" -> "Nature"
    "water" -> "Underwater"
    "space" -> "From space"
    else -> "Ambient"
}

/**
 * Inputs, notifications and settings as one segmented control: a single
 * tile split into three equal parts by hairline separators, each an icon
 * with a small label. The outer corners follow the tile; on focus only
 * that part inverts.
 */
@Composable
private fun ControlRail(
    notifications: Int,
    onSearch: (() -> Unit)?,
    onInputs: () -> Unit,
    onNotifications: () -> Unit,
    onSettings: () -> Unit,
    focus: RailFocus,
    /** Space saver: a narrow column of icons instead of a labelled row. */
    stacked: Boolean,
    /** On the same translucent panel as the dock (editorial bar), instead of a tile inside the classic bar. */
    onPanel: Boolean = false,
) {
    val tile = RoundedCornerShape(INNER)
    // Inner corners stay small; outer ones match the tile (inset by the 4dp padding).
    val outer = (INNER - 4.dp).coerceAtLeast(0.dp)
    val inner = 8.dp
    val first = if (stacked) RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    else RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
    val last = if (stacked) RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    else RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer)
    val container = Modifier
        .fillMaxHeight()
        .then(if (onPanel) Modifier.panel(tile) else Modifier.background(tileColor(), tile).topHighlight(tile))
        .padding(4.dp)
    val segments: @Composable (Modifier) -> Unit = { size ->
        if (onSearch != null) {
            RailSegment(Symbols.Search, "Search", onSearch, focus.search, first, size, stacked)
            SegmentDivider(stacked)
        }
        RailSegment(Symbols.Input, "Inputs", onInputs, focus.inputs, if (onSearch != null) RoundedCornerShape(inner) else first, size, stacked)
        SegmentDivider(stacked)
        RailSegment(Symbols.Notifications, "Alerts", onNotifications, focus.notifications, RoundedCornerShape(inner), size, stacked, notifications)
        SegmentDivider(stacked)
        RailSegment(Symbols.Settings, "Settings", onSettings, focus.settings, last, size, stacked)
    }
    if (stacked) {
        Column(container.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            segments(Modifier.fillMaxWidth().weight(1f))
        }
    } else {
        Row(container, verticalAlignment = Alignment.CenterVertically) {
            // Wider where a label needs it: "Instellingen", "Configurações".
            segments(Modifier.widthIn(min = 68.dp).fillMaxHeight())
        }
    }
}

/** Hairline between two segments, like the edge of the glass panels. */
@Composable
private fun SegmentDivider(horizontal: Boolean) {
    val line = Color.White.copy(alpha = 0.10f)
    if (horizontal) Box(Modifier.height(1.dp).fillMaxWidth(0.5f).background(line))
    else Box(Modifier.width(1.dp).fillMaxHeight(0.5f).background(line))
}

class RailFocus(
    val search: FocusRequester = FocusRequester(),
    val inputs: FocusRequester = FocusRequester(),
    val notifications: FocusRequester = FocusRequester(),
    val settings: FocusRequester = FocusRequester(),
    val weather: FocusRequester = FocusRequester(),
)

@Composable
private fun RailSegment(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    focus: FocusRequester,
    shape: Shape,
    size: Modifier,
    iconOnly: Boolean,
    badge: Int = 0,
) {
    FocusSurface(
        onClick = onClick,
        shape = shape,
        container = Color.Transparent,
        modifier = size.focusRequester(focus),
        focusedScale = 1.04f,
    ) {
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = if (iconOnly) 0.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box {
                Icon(
                    painterResource(icon), contentDescription = if (iconOnly) tr(label) else null,
                    modifier = Modifier.size(if (iconOnly) 22.dp else 26.dp),
                )
                // Stacked segments are only about as tall as the icon, and clip:
                // a smaller badge that stays inside them.
                if (badge > 0) {
                    if (iconOnly) Badge(badge, Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-2).dp), size = 14.dp)
                    else Badge(badge, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp))
                }
            }
            if (!iconOnly) Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** M3 badge: a small error-coloured pill with the count. */
@Composable
private fun Badge(count: Int, modifier: Modifier, size: Dp = 18.dp) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.height(size).aspectRatio(if (count > 9) 1.5f else 1f, matchHeightConstraintsFirst = true)
            .background(cs.error, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = if (size < 18.dp) 9.sp else 11.sp, lineHeight = 12.sp),
            color = cs.onError,
        )
    }
}

/** Whether to show a 24-hour clock: the user's choice, or the TV's own setting. */
internal fun ClockFormat.is24Hour(context: android.content.Context) = when (this) {
    ClockFormat.H24 -> true
    ClockFormat.H12 -> false
    ClockFormat.System -> DateFormat.is24HourFormat(context)
}

/**
 * Voice search: the Assistant, else the system's global search, else
 * whatever search the TV hands an activity (TVs differ in what they register).
 */
internal fun android.content.Context.startSearch() {
    val tries = listOf(Intent.ACTION_ASSIST, android.app.SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
    if (tries.any { runCatching { startActivity(Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }) return
    (this as? android.app.Activity)?.startSearch(null, false, null, true)
}

internal fun android.content.Context.startSafely(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * The default top bar: no panel. A large, bold clock sits on the aerial
 * with the date, weather and (optionally) the clip's name on one line under
 * it; the buttons float in a pill on the right, with Now Playing beside them.
 */
@Composable
private fun EditorialBar(
    clockFormat: ClockFormat,
    clockFace: ClockFace,
    playing: NowPlaying?,
    clip: Aerial?,
    weather: Weather?,
    onWeather: (() -> Unit)?,
    weatherFocus: FocusRequester,
    status: StatusIcons,
    modifier: Modifier,
    buttons: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val now by produceState(Date()) {
        while (true) {
            value = Date()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val white = Color.White
    val soft = Color.White.copy(alpha = 0.82f)
    Row(
        modifier.fillMaxWidth().height(BAR_HEIGHT).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            when (clockFace) {
                ClockFace.Analog -> AnalogClock(now, 84.dp, white, MaterialTheme.colorScheme.primary, soft)
                ClockFace.Words -> GlowText(timeInWords(now), MaterialTheme.typography.displaySmall.copy(fontFamily = GoogleSansFlex, fontWeight = FontWeight(700)))
                else -> GlowText(
                    SimpleDateFormat(if (clockFormat.is24Hour(context)) "HH:mm" else "h:mm", Locale.getDefault()).format(now),
                    // Standard is bold; "Large and thin" is the same clock in a light weight.
                    if (clockFace == ClockFace.Thin) DisplayClockStyle.copy(fontFamily = GoogleSansFlex, fontWeight = FontWeight(250))
                    else DisplayClockStyle,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val line = MaterialTheme.typography.titleMedium
                GlowText(SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(now), line, soft)
                StatusRow(status)
                weather?.let { w ->
                    GlowText("·", line, soft)
                    val content: @Composable () -> Unit = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(painterResource(skyIcon(w)), w.sky.name, tint = skyTint(w), modifier = Modifier.size(22.dp))
                            GlowText("${w.temperature}°", line, white)
                            GlowText(w.rainOutlook, line, if (w.rainExpected) Color(0xFF9CCBFF) else soft)
                        }
                    }
                    // Selectable for the forecast, as the weather tile is in the classic bar.
                    if (onWeather != null) FocusSurface(
                        onClick = onWeather, shape = CircleShape, container = Color.Transparent,
                        style = FocusStyle.Ring, focusedScale = 1.04f,
                        modifier = Modifier.focusRequester(weatherFocus),
                    ) { Box(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) { content() } }
                    else content()
                }
                clip?.let {
                    GlowText("·", line, soft)
                    GlowText(it.title, line, soft)
                }
            }
        }
        playing?.let {
            NowPlayingCard(it, INNER, Modifier.width(360.dp).height(84.dp), onPanel = true)
            Spacer(Modifier.width(14.dp))
        }
        Box(Modifier.height(84.dp)) { buttons() }
    }
}

/**
 * White text on the aerial with a soft dark glow behind it. Android's text
 * shadow is drawn from a coarse copy of each glyph and looks blocky, so the
 * glow is a second, dark copy blurred on the GPU (Android 12 and newer;
 * older TVs get the text without it). The blur runs once per text change
 * (once a minute for the clock) and is kept as a bitmap: a live blur would
 * run again whenever this part of the screen redraws, every frame of a scroll.
 */
@Composable
private fun GlowText(text: String, style: TextStyle, color: Color = Color.White) {
    // The glow scales with the text: wide for the clock, tight for the date line.
    val radius = if (style.fontSize.value > 40f) 14.dp else 6.dp
    Box {
        if (Build.VERSION.SDK_INT >= 31) {
            val layer = rememberGraphicsLayer()
            val scope = rememberCoroutineScope()
            val baked = remember(text, style) { BakedGlow() }
            Text(
                text, style = style, color = Color.Black.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.offset(y = 1.dp).drawWithContent {
                    // Room around the text for the blur to spread into.
                    val pad = radius.toPx() * 2
                    baked.image.value?.takeIf { baked.size == size }?.let {
                        drawImage(it, Offset(-pad, -pad))
                        return@drawWithContent
                    }
                    if (baked.size == size) return@drawWithContent // already baking
                    baked.size = size
                    val r = radius.toPx()
                    layer.renderEffect = BlurEffect(r, r, TileMode.Decal)
                    layer.record(IntSize((size.width + 2 * pad).roundToInt(), (size.height + 2 * pad).roundToInt())) {
                        translate(pad, pad) { this@drawWithContent.drawContent() }
                    }
                    scope.launch { baked.image.value = runCatching { layer.toImageBitmap() }.getOrNull() }
                },
            )
        }
        Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** [GlowText]'s blurred copy, baked for one text at one [size]. */
private class BakedGlow {
    var size = Size.Unspecified
    val image = mutableStateOf<ImageBitmap?>(null)
}
