package nl.julian.aerial.theme

import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import nl.julian.aerial.ui.Text

/** Corner radius of the translucent panels. */
val PANEL_RADIUS: Dp @Composable get() = 32.dp * LocalRoundness.current

/** Multiplies every corner radius (Settings > Corners). */
val LocalRoundness = staticCompositionLocalOf { 1f }
/** Inner padding of a section panel. */
val PANEL_PADDING = 14.dp

/** Corner radius for the home screen's tiles. */
val SECTION_TILE_RADIUS: Dp @Composable get() = (PANEL_RADIUS - PANEL_PADDING).coerceAtLeast(4.dp)

/**
 * The panels' fill: the theme's darkest container, mostly opaque. A lighter
 * tint washed out to a muddy grey over bright clips; a dark one stays crisp.
 */
@Composable
fun panelColor(): Color = LocalSurfaces.current.lowest.copy(alpha = LocalPanelAlpha.current)

/** How dark it is behind the rows, and how opaque the panels are (Settings > Dimming behind rows). */
val LocalPanelAlpha = staticCompositionLocalOf { 0.62f }

/** Hairline around a panel, like the edge of a glass plate. */
private val PanelRim = Color.White.copy(alpha = 0.10f)

/**
 * Frosted glass: a blurred frame of the video, stretched across the screen
 * behind the panels; null = tinted. Read only while drawing, so a new frame
 * redraws the panels without recomposing them.
 */
val LocalFrost = staticCompositionLocalOf<Frost?> { null }

/**
 * Frosted glass's picture. Each new frame fades in over the one before, so
 * the glass drifts along with the video instead of jumping to it.
 */
class Frost {
    var previous by mutableStateOf<ImageBitmap?>(null)
        private set
    var current by mutableStateOf<ImageBitmap?>(null)
        private set
    val fade = Animatable(1f)

    suspend fun show(frame: ImageBitmap?) {
        previous = if (frame == null) null else current
        current = frame
        fade.snapTo(0f)
        fade.animateTo(1f, tween(FROST_FADE_MS, easing = LinearEasing))
    }
}

private const val FROST_FADE_MS = 2_000

/** Translucent panel: dark fill plus a hairline rim; over the blurred video when [LocalFrost] has a frame. */
@Composable
fun Modifier.panel(shape: Shape): Modifier {
    val frost = LocalFrost.current ?: return this.background(panelColor(), shape).border(1.dp, PanelRim, shape)
    val root = LocalView.current.rootView
    var origin by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { origin = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            val frame = frost.current ?: return@drawBehind
            // Lined up with the screen, so the panel shows the blurred picture right behind it.
            fun draw(image: ImageBitmap, alpha: Float) = drawImage(
                image,
                dstOffset = IntOffset(-origin.x.toInt(), -origin.y.toInt()),
                dstSize = IntSize(root.width, root.height),
                alpha = alpha,
                filterQuality = FilterQuality.Low,
            )
            val fade = frost.fade.value
            if (fade < 1f) frost.previous?.let { draw(it, 1f) }
            draw(frame, fade)
        }
        .background(LocalSurfaces.current.lowest.copy(alpha = LocalPanelAlpha.current), shape)
        .border(1.dp, PanelRim, shape)
}

/** Thin light line along the inside top edge of a tile, so it reads as a raised surface. */
fun Modifier.topHighlight(shape: Shape): Modifier =
    innerShadow(shape, Shadow(radius = 1.dp, color = Color.White.copy(alpha = 0.14f), offset = DpOffset(0.dp, 1.dp)))

/** The home screen's left and right edge (Android TV guideline: 48dp): the clock, titles and tiles all start on it. */
val SCREEN_MARGIN = 48.dp
/** Between tiles, in every row. */
val TILE_GAP = 20.dp
/** Between sections: room for the focused app's name, and air before the next title. */
val SECTION_GAP = 46.dp
/** Between rows of apps: just enough for the focused app's name, so many apps still fit on a screen. */
val APP_ROW_GAP = 34.dp

/**
 * A home-screen section: its title and content, straight on the aerial. The
 * dark behind it comes from the home screen's haze, one fade for all rows.
 */
@Composable
fun Section(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        title?.let {
            Text(
                it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 14.dp),
            )
        }
        content()
    }
}

/** Lets a sideways row run to the screen's edges, past the [SCREEN_MARGIN] its section keeps. */
fun Modifier.toScreenEdges(): Modifier = layout { measurable, constraints ->
    val margin = SCREEN_MARGIN.roundToPx()
    val width = constraints.maxWidth + 2 * margin
    val row = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, row.height) { row.place(-margin, 0) }
}

/** A message on the home screen (not the Home app, a crash report) on a translucent panel of its own. */
@Composable
fun SectionPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .panel(RoundedCornerShape(PANEL_RADIUS))
            .padding(vertical = PANEL_PADDING),
    ) {
        title?.let {
            Text(
                it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = PANEL_PADDING + 8.dp, bottom = 8.dp),
            )
        }
        Column(Modifier.padding(horizontal = PANEL_PADDING), content = content)
    }
}
