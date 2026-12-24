package nl.julian.aerial.ui.widgets

import nl.julian.aerial.theme.panelColor
import nl.julian.aerial.ui.focusEffects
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
import androidx.compose.ui.unit.Dp
import nl.julian.aerial.data.wifiBarsFlow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalDensity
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
import nl.julian.aerial.theme.PANEL_RADIUS
import nl.julian.aerial.theme.panel
import nl.julian.aerial.theme.Symbols
import nl.julian.aerial.ui.FocusSurface
import nl.julian.aerial.wallpaper.Aerial
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Height of the top bar: compact, so the aerial stays the main thing on screen. */
private val BAR_HEIGHT = 140.dp
/** Height of what sits right of the clock: Now Playing and the stacked buttons. */
private val SIDE_HEIGHT = 84.dp
/** Corner radius of those. Never below a small curve, also with Square corners. */
private val SIDE_RADIUS: Dp @Composable get() = (PANEL_RADIUS - 12.dp).coerceAtLeast(4.dp)

/**
 * The top bar: no panel. A large, bold clock sits on the aerial with the
 * date, weather and (optionally) the clip's name on one line under it; small
 * round buttons on the right, with Now Playing beside them.
 */
@Composable
fun WidgetBand(
    clockFormat: ClockFormat,
    clockFace: ClockFace,
    media: NowPlaying?,
    /** Read only where its name shows, so a new clip redraws nothing else. */
    clip: () -> Aerial?,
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
    /** Shows a search button first. */
    onSearch: (() -> Unit)? = null,
    /** Makes the weather selectable, opening the forecast. */
    onWeather: (() -> Unit)? = null,
    status: StatusIcons = StatusIcons(),
    /** Focus targets for the buttons, so focus can return there when their panel closes. */
    railFocus: RailFocus = RailFocus(),
) {
    val context = LocalContext.current
    val now by produceState(Date()) {
        while (true) {
            value = Date()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val playing = media?.takeIf { showMusic }
    val white = Color.White
    val soft = Color.White.copy(alpha = 0.9f)
    Row(
        modifier.fillMaxWidth().height(BAR_HEIGHT),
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
                // Short beside Now Playing, or the weather's temperature gets cut off.
                GlowText(SimpleDateFormat(if (playing != null) "EEE d MMM" else "EEEE d MMMM", Locale.getDefault()).format(now), line, soft)
                StatusRow(status)
                weather?.takeIf { showWeather }?.let { w ->
                    GlowText("·", line, soft)
                    val content: @Composable () -> Unit = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(painterResource(skyIcon(w)), w.sky.name, tint = skyTint(w), modifier = Modifier.size(22.dp))
                            GlowText("${w.temperature}°", line, white)
                            GlowText(w.rainOutlook, line, if (w.rainExpected) Color(0xFF9CCBFF) else soft)
                        }
                    }
                    // Selectable for the forecast.
                    if (onWeather != null) FocusSurface(
                        onClick = onWeather, shape = CircleShape, container = Color.Transparent,
                        style = FocusStyle.Ring, focusedScale = 1.04f,
                        modifier = Modifier.focusRequester(railFocus.weather),
                    ) { Box(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) { content() } }
                    else content()
                }
                (if (showAerial) clip() else null)?.let {
                    GlowText("·", line, soft)
                    GlowText(it.title, line, soft)
                }
            }
        }
        playing?.let {
            // Title and artist above the 28dp buttons, inside 10dp padding: taller with large text, or the buttons are squashed.
            val text = with(LocalDensity.current) { (MaterialTheme.typography.titleSmall.lineHeight.toDp() + MaterialTheme.typography.bodySmall.lineHeight.toDp()) }
            NowPlayingCard(it, SIDE_RADIUS, Modifier.width(340.dp).height((text + 52.dp).coerceAtLeast(SIDE_HEIGHT)))
            Spacer(Modifier.width(14.dp))
        }
        // Four stacked buttons need more room than three.
        Box(Modifier.height(if (compactButtons && onSearch != null) 112.dp else SIDE_HEIGHT)) {
            if (compactButtons) StackedButtons(notificationCount, onSearch, onOpenInputs, onOpenNotifications, onOpenSettings, railFocus)
            else RoundButtons(notificationCount, onSearch, onOpenInputs, onOpenNotifications, onOpenSettings, railFocus)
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

internal fun sceneryLabel(kind: String) = when (kind) {
    "city" -> "City"
    "nature" -> "Nature"
    "water" -> "Underwater"
    "space" -> "From space"
    else -> "Ambient"
}

/** Space saver: the buttons as a narrow column of icons on one panel, split by hairlines. */
@Composable
private fun StackedButtons(
    notifications: Int,
    onSearch: (() -> Unit)?,
    onInputs: () -> Unit,
    onNotifications: () -> Unit,
    onSettings: () -> Unit,
    focus: RailFocus,
) {
    // Inner corners stay small; outer ones match the panel (inset by the 4dp padding).
    val outer = (SIDE_RADIUS - 4.dp).coerceAtLeast(0.dp)
    val inner = 8.dp
    val first = RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    val last = RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    Column(
        Modifier.fillMaxHeight().panel(RoundedCornerShape(SIDE_RADIUS)).padding(4.dp).width(56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val size = Modifier.fillMaxWidth().weight(1f)
        if (onSearch != null) {
            StackedButton(Symbols.Search, "Search", onSearch, focus.search, first, size)
            ButtonDivider()
        }
        StackedButton(Symbols.Input, "Inputs", onInputs, focus.inputs, if (onSearch != null) RoundedCornerShape(inner) else first, size)
        ButtonDivider()
        StackedButton(Symbols.Notifications, "Alerts", onNotifications, focus.notifications, RoundedCornerShape(inner), size, notifications)
        ButtonDivider()
        StackedButton(Symbols.Settings, "Settings", onSettings, focus.settings, last, size)
    }
}

/** The buttons: small round icons that say what they are when focused. */
@Composable
private fun RoundButtons(
    notifications: Int,
    onSearch: (() -> Unit)?,
    onInputs: () -> Unit,
    onNotifications: () -> Unit,
    onSettings: () -> Unit,
    focus: RailFocus,
) {
    Row(Modifier.fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        onSearch?.let { RoundButton(Symbols.Search, "Search", it, focus.search) }
        RoundButton(Symbols.Input, "Inputs", onInputs, focus.inputs)
        RoundButton(Symbols.Notifications, "Alerts", onNotifications, focus.notifications, notifications)
        RoundButton(Symbols.Settings, "Settings", onSettings, focus.settings)
    }
}

@Composable
private fun RoundButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, focus: FocusRequester, badge: Int = 0) {
    FocusSurface(
        onClick = onClick,
        shape = CircleShape,
        container = panelColor(),
        modifier = Modifier.focusRequester(focus).focusEffects(1.1f, label = tr(label), shadow = false, fitLabel = false).size(48.dp),
        focusedScale = 1.1f,
    ) {
        Icon(painterResource(icon), contentDescription = tr(label), modifier = Modifier.align(Alignment.Center).size(24.dp))
        if (badge > 0) Badge(badge, Modifier.align(Alignment.TopEnd).offset(x = (-6).dp, y = 6.dp), size = 16.dp)
    }
}

/** Hairline between two stacked buttons, like the edge of the glass panels. */
@Composable
private fun ButtonDivider() {
    Box(Modifier.height(1.dp).fillMaxWidth(0.5f).background(Color.White.copy(alpha = 0.10f)))
}

class RailFocus(
    val search: FocusRequester = FocusRequester(),
    val inputs: FocusRequester = FocusRequester(),
    val notifications: FocusRequester = FocusRequester(),
    val settings: FocusRequester = FocusRequester(),
    val weather: FocusRequester = FocusRequester(),
)

@Composable
private fun StackedButton(
    @DrawableRes icon: Int, label: String, onClick: () -> Unit, focus: FocusRequester, shape: Shape, modifier: Modifier, badge: Int = 0,
) {
    FocusSurface(
        onClick = onClick,
        shape = shape,
        container = Color.Transparent,
        modifier = modifier.focusRequester(focus),
        focusedScale = 1.04f,
    ) {
        Box(Modifier.align(Alignment.Center)) {
            Icon(painterResource(icon), contentDescription = tr(label), modifier = Modifier.size(22.dp))
            // The buttons are only about as tall as the icon, and clip: a small badge that stays inside them.
            if (badge > 0) Badge(badge, Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-2).dp), size = 14.dp)
        }
    }
}

/** M3 badge: a small error-coloured pill with the count. */
@Composable
private fun Badge(count: Int, modifier: Modifier, size: Dp) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.height(size).aspectRatio(if (count > 9) 1.5f else 1f, matchHeightConstraintsFirst = true)
            .background(cs.error, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 12.sp),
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
