package nl.julian.aerial.ui

import android.graphics.BitmapShader
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.graphics.Shader
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import nl.julian.aerial.theme.FluidEasing
import nl.julian.aerial.theme.Frost
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import nl.julian.aerial.theme.LocalSurfaces
import nl.julian.aerial.wallpaper.LastLook
import kotlin.math.roundToInt

/**
 * Fallback backdrop (no aerial yet, or offline): near-black with slow-glowing
 * dusk orbs, the same palette as the app banner. [alpha] is read while drawing.
 *
 * Painted once, small, and stretched: it's nothing but soft gradients, and as
 * four full-screen blends it slowed down every frame until the aerial was in.
 * After a cold start it's the still of the last aerial instead, if there is one.
 */
@Composable
fun AmbientBackdrop(alpha: () -> Float = { 1f }) {
    Spacer(Modifier.fillMaxSize().drawBehind {
        drawImage(LastLook.still ?: Orbs, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = alpha())
    })
}

private val Orbs by lazy {
    val image = ImageBitmap(320, 180)
    val size = Size(320f, 180f)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) {
        fun orb(cx: Float, cy: Float, r: Float, c: Color) = drawCircle(
            Brush.radialGradient(listOf(c, Color.Transparent), Offset(cx, cy), r),
            radius = r, center = Offset(cx, cy),
        )
        drawRect(Color(0xFF07080F))
        orb(size.width * 0.18f, size.height * 0.85f, size.width * 0.55f, Color(0x66E8A36B))
        orb(size.width * 0.82f, size.height * 0.20f, size.width * 0.50f, Color(0x556B4E8C))
        orb(size.width * 0.50f, size.height * 0.05f, size.width * 0.40f, Color(0x442A3A80))
    }
    image
}

/** What the [Haze] follows on the home screen. */
class HazeState(val scroll: ScrollState) {
    /** Height in px of a Top Shelf with nothing on it: the aerial stays clear there. 0 = no shelf, or a full one. */
    var emptyShelf by mutableIntStateOf(0)
}

/** Where the first row starts, with the page scrolled to the top: below the top bar. */
private val ROWS_TOP = 213.dp
/** The dark behind the rows builds up over this distance above them. */
private val FADE_IN = 140.dp

/**
 * Darkens the aerial so what's on it can be read: a light veil at the top, a
 * soft shade behind the clock, and from just above the first row one deep
 * fade that everything below sits on. It moves up with the page, so rows are
 * always on the dark part. [depth] is how dark (Settings > Dimming behind rows).
 *
 * With [frost] the aerial also blurs out behind the rows. All of it is one
 * gradient and the clock's shade: a TV's GPU notices every full-screen blend.
 */
@Composable
fun Haze(state: HazeState, depth: Float, frost: Frost?, modifier: Modifier = Modifier) {
    val shade = animateColorAsState(LocalSurfaces.current.lowest, tween(1600, easing = FluidEasing), label = "tint")
    val shelf = animateFloatAsState(state.emptyShelf.toFloat(), tween(500, easing = FluidEasing), label = "shelf")
    Spacer(modifier.fillMaxSize().drawBehind {
        val tint = shade.value
        val scrolled = state.scroll.value
        val rows = ROWS_TOP.toPx() + shelf.value - scrolled
        val start = rows - FADE_IN.toPx()

        val frame = frost?.current
        if (frame != null) {
            val fade = frost.fade.value
            if (fade < 1f) frost.previous?.let { drawBlurred(it, start, rows, 1f) }
            drawBlurred(frame, start, rows, fade)
        }
        // The blur already calms the picture, so it needs a little less dark on top.
        val deep = if (frame != null) depth + 0.10f else depth + 0.14f
        fun alphaAt(y: Float): Float {
            val top = 0.16f * (1f - y / (size.height * 0.35f)).coerceAtLeast(0f)
            val t = ((y - start) / (rows - start)).coerceIn(0f, 1f)
            val behindRows = deep * t * t * (3 - 2 * t)
            val bottom = 0.45f * ((y - rows) / size.height).coerceIn(0f, 1f)
            return 1f - (1f - 0.06f) * (1f - top) * (1f - behindRows) * (1f - bottom)
        }
        drawRect(Brush.verticalGradient(*Array(STOPS + 1) { i ->
            val at = i / STOPS.toFloat()
            at to tint.copy(alpha = alphaAt(at * size.height))
        }))

        // The clock and date are on the left; the rest of the top stays clear.
        val center = Offset(190.dp.toPx(), 110.dp.toPx() - scrolled)
        val radius = 170.dp.toPx()
        if (center.y + radius > 0) scale(2.4f, 1f, pivot = center) {
            drawCircle(
                Brush.radialGradient(
                    0f to tint.copy(alpha = 0.42f), 0.45f to tint.copy(alpha = 0.34f), 0.7f to tint.copy(alpha = 0.16f),
                    0.88f to tint.copy(alpha = 0.04f), 1f to tint.copy(alpha = 0f), center = center, radius = radius,
                ),
                radius, center,
            )
        }
    })
}

/** Points along the haze's gradient: enough to follow its curve. */
private const val STOPS = 24

/** The blurred frame across the screen, fading in from [start] to [end]. */
private fun DrawScope.drawBlurred(image: ImageBitmap, start: Float, end: Float, alpha: Float) {
    val picture = BitmapShader(image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(Matrix().apply { setScale(size.width / image.width, size.height / image.height) })
    }
    val mask = LinearGradient(0f, start, 0f, end, android.graphics.Color.TRANSPARENT, android.graphics.Color.WHITE, Shader.TileMode.CLAMP)
    drawRect(ShaderBrush(ComposeShader(picture, mask, PorterDuff.Mode.DST_IN)), alpha = alpha)
}
