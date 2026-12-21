package nl.julian.aerial.ui.widgets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import nl.julian.aerial.ui.Text
import nl.julian.aerial.ui.tr
import nl.julian.aerial.data.Sky
import nl.julian.aerial.data.Weather
import nl.julian.aerial.theme.EyebrowStyle
import nl.julian.aerial.theme.Symbols
import nl.julian.aerial.theme.topHighlight
import nl.julian.aerial.ui.FocusStyle
import nl.julian.aerial.ui.FocusSurface

/**
 * Sky glyph; beside it the place, the temperature with the next two hours
 * of rain, and a one-line rain outlook. [compact] (while media plays) drops
 * the place and outlook but keeps the rain bars. Display only.
 */
@Composable
fun WeatherTile(
    weather: Weather,
    radius: Dp,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    /** The tile has the bar's free space: larger icon, temperature and rain bars. */
    wide: Boolean = false,
    /** Makes the tile focusable; selecting it opens the forecast. */
    onClick: (() -> Unit)? = null,
) {
    if (onClick != null) {
        FocusSurface(
            onClick = onClick, shape = RoundedCornerShape(radius), modifier = modifier,
            container = Color.Transparent, style = FocusStyle.Ring, focusedScale = 1.03f,
        ) { WeatherTile(weather, radius, Modifier.fillMaxSize(), compact, wide) }
        return
    }
    val cs = MaterialTheme.colorScheme
    Row(
        modifier
            .background(tileColor(), RoundedCornerShape(radius))
            .topHighlight(RoundedCornerShape(radius))
            .padding(horizontal = TILE_PADDING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (compact) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(skyIcon(weather)), contentDescription = weather.sky.name, tint = skyTint(weather), modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("${weather.temperature}°", style = MaterialTheme.typography.headlineSmall, color = cs.onSurface)
                }
                if (weather.rain.isNotEmpty()) RainBars(weather.rain)
            }
            return@Row
        }
        Icon(
            painterResource(skyIcon(weather)), contentDescription = weather.sky.name, tint = skyTint(weather),
            modifier = Modifier.size(if (wide) 52.dp else 36.dp),
        )
        Spacer(Modifier.width(if (wide) 18.dp else 12.dp))
        Column {
            Text(
                weather.place.uppercase(), style = EyebrowStyle, color = cs.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${weather.temperature}°", color = cs.onSurface,
                    style = if (wide) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
                )
                if (weather.rain.isNotEmpty()) {
                    Spacer(Modifier.width(if (wide) 16.dp else 10.dp))
                    RainBars(weather.rain, if (wide) 136.dp else 72.dp)
                }
            }
            Text(
                weather.rainOutlook, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                color = if (weather.rainExpected) RainBlue else cs.onSurfaceVariant,
            )
        }
    }
}

private val RainBlue = Color(0xFF9CCBFF)

/**
 * The next two hours in eight quarter-hour bars: rain in blue, rising
 * with the amount (2 mm per quarter, heavy rain, fills the bar; even
 * drizzle gets a third so it's visible); dry quarters are small dots.
 */
@Composable
private fun RainBars(rain: List<Float>, width: Dp = 72.dp) {
    val dry = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val label = tr("Rain over the next 2 hours")
    Canvas(Modifier.width(width).height(16.dp).semantics { contentDescription = label }) {
        val n = rain.size.coerceAtLeast(1)
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        rain.forEachIndexed { i, mm ->
            val wet = mm >= 0.1f
            val h = if (wet) (mm / 2f).coerceIn(0.33f, 1f) * size.height else w
            drawRoundRect(
                color = if (wet) RainBlue else dry,
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2),
            )
        }
    }
}

internal fun skyIcon(w: Weather) = when (w.sky) {
    Sky.Clear -> if (w.isDay) Symbols.Sun else Symbols.Moon
    Sky.PartlyCloudy -> if (w.isDay) Symbols.PartlyCloudy else Symbols.Cloud
    Sky.Cloudy -> Symbols.Cloud
    Sky.Fog -> Symbols.Fog
    Sky.Rain -> Symbols.Rain
    Sky.Snow -> Symbols.Snow
    Sky.Storm -> Symbols.Storm
}

/** A colour per sky, like a weather app: amber sun, pale moon, blue rain, white clouds. */
internal fun skyTint(w: Weather): Color = when (w.sky) {
    Sky.Clear -> if (w.isDay) Color(0xFFFFC94D) else Color(0xFFE6E3FF)
    Sky.PartlyCloudy -> if (w.isDay) Color(0xFFFFD873) else Color(0xFFE8ECF5)
    Sky.Rain, Sky.Storm -> Color(0xFF9CCBFF)
    Sky.Snow -> Color(0xFFE3F1FF)
    Sky.Cloudy, Sky.Fog -> Color(0xFFE8ECF5)
}
