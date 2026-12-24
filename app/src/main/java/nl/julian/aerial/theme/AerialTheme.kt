package nl.julian.aerial.theme

import com.materialkolor.scheme.SchemeMonochrome
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeTonalSpot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Used until the first aerial frame has been sampled: a dusk blue. */
private const val DEFAULT_SEED = 0xFF4A5BA8.toInt()

/**
 * Material 3 surface-container roles. tv-material's ColorScheme predates
 * them, so they ride alongside it.
 */
@Immutable
data class SurfaceContainers(
    val lowest: Color,
    val low: Color,
    val default: Color,
    val high: Color,
    val highest: Color,
)

val LocalSurfaces = compositionLocalOf {
    SurfaceContainers(Color.Black, Color.DarkGray, Color.DarkGray, Color.Gray, Color.Gray)
}

/** Below this chroma a sampled frame (fog, dusk, grey city) gives a muddy scheme. */
private const val MIN_SEED_CHROMA = 36.0

/** A complete dark Material You scheme (M3 Expressive spec) for [seed]. */
fun schemeFromSeed(seed: Int, mono: Boolean = false): Pair<ColorScheme, SurfaceContainers> {
    val hct = Hct.fromInt(seed)
    val vivid = Hct.from(hct.hue, maxOf(hct.chroma, MIN_SEED_CHROMA), hct.tone)
    val s = if (mono) SchemeMonochrome(vivid, true, 0.0, ColorSpec.SpecVersion.SPEC_2025)
    else SchemeTonalSpot(vivid, true, 0.0, ColorSpec.SpecVersion.SPEC_2025)
    val m = MaterialDynamicColors()
    fun c(role: com.materialkolor.dynamiccolor.DynamicColor) = Color(role.getArgb(s))
    val scheme = darkColorScheme(
        primary = c(m.primary), onPrimary = c(m.onPrimary),
        primaryContainer = c(m.primaryContainer), onPrimaryContainer = c(m.onPrimaryContainer),
        inversePrimary = c(m.inversePrimary),
        secondary = c(m.secondary), onSecondary = c(m.onSecondary),
        secondaryContainer = c(m.secondaryContainer), onSecondaryContainer = c(m.onSecondaryContainer),
        tertiary = c(m.tertiary), onTertiary = c(m.onTertiary),
        tertiaryContainer = c(m.tertiaryContainer), onTertiaryContainer = c(m.onTertiaryContainer),
        background = c(m.background), onBackground = c(m.onBackground),
        surface = c(m.surface), onSurface = c(m.onSurface),
        surfaceVariant = c(m.surfaceVariant), onSurfaceVariant = c(m.onSurfaceVariant),
        surfaceTint = c(m.surfaceTint),
        inverseSurface = c(m.inverseSurface), inverseOnSurface = c(m.inverseOnSurface),
        error = c(m.error), onError = c(m.onError),
        errorContainer = c(m.errorContainer), onErrorContainer = c(m.onErrorContainer),
        border = c(m.outline), borderVariant = c(m.outlineVariant),
        scrim = c(m.scrim),
    )
    val surfaces = SurfaceContainers(
        lowest = c(m.surfaceContainerLowest),
        low = c(m.surfaceContainerLow),
        default = c(m.surfaceContainer),
        high = c(m.surfaceContainerHigh),
        highest = c(m.surfaceContainerHighest),
    )
    return scheme to surfaces
}

/** True when two seeds are close enough that re-theming isn't worth it. */
fun seedsSimilar(a: Int, b: Int): Boolean {
    val x = Hct.fromInt(a)
    val y = Hct.fromInt(b)
    val dh = Math.abs(x.hue - y.hue).let { if (it > 180) 360 - it else it }
    return dh < 10 && Math.abs(x.chroma - y.chroma) < 8
}

/**
 * Material 3 theme whose colours come from the playing aerial ([seed]). A new
 * scheme is applied at once: fading to it recomposed every tile on every frame
 * for 1.6 seconds, just as the first aerial came up. Only the [Haze][nl.julian.aerial.ui.Haze],
 * the largest area it colours, fades, as that's a redraw.
 */
@Composable
fun AerialTheme(
    seed: Int?,
    /** Multiplies every font size (Settings > Text size). */
    textScale: Float = 1f,
    /** Secondary text at full brightness, for reading from far away. */
    highContrast: Boolean = false,
    /** Black and white: Material's monochrome scheme instead of a coloured one. */
    mono: Boolean = false,
    /** Added to every font weight: -100 lighter, 100 bolder. */
    weightDelta: Int = 0,
    content: @Composable () -> Unit,
) {
    val key = (seed ?: DEFAULT_SEED) to mono
    var colours by remember { mutableStateOf(key to schemeFromSeed(key.first, mono)) }
    LaunchedEffect(key) {
        // Working out a scheme takes a slow TV a few frames: in the background.
        if (colours.first != key) colours = key to withContext(Dispatchers.Default) { schemeFromSeed(key.first, mono) }
    }
    val (target, surfaces) = colours.second
    val scheme = remember(target, highContrast) { if (highContrast) target.copy(onSurfaceVariant = target.onSurface) else target }
    val typography = remember(weightDelta) { AerialTypography.withWeight(weightDelta) }
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = AerialShapes) {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalSurfaces provides surfaces,
            LocalDensity provides Density(density.density, density.fontScale * textScale),
            content = content,
        )
    }
}
