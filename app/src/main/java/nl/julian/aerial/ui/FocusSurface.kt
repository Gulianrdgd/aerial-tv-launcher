package nl.julian.aerial.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.os.SystemClock
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import nl.julian.aerial.theme.LocalSurfaces
import nl.julian.aerial.theme.topHighlight

/** How a focusable surface changes when it takes focus. */
enum class FocusStyle {
    /** Material TV pill/button: the container inverts to a light tone. */
    Invert,
    /** Artwork (banners, posters): stays as is, lifted with a light ring. */
    Ring,
}

/**
 * The one focusable building block, a tv-material [Surface] with Material's
 * TV focus behaviour: it scales up, and either inverts its container or
 * gains a ring. [highlighted] (e.g. while being moved) swaps the ring for
 * the primary colour.
 */
@Composable
fun FocusSurface(
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    container: Color = LocalSurfaces.current.high,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    style: FocusStyle = FocusStyle.Invert,
    focusedScale: Float = 1.06f,
    onLongClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    /** Colour of the focus ring (Ring style); null = the usual light ring. */
    ring: Color? = null,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val invert = style == FocusStyle.Invert && !highlighted
    val ringColor = if (highlighted) cs.primary else ring ?: cs.onSurface

    Surface(
        onClick = onClick,
        modifier = modifier.then(if (onLongClick != null) Modifier.okPressAndHold(onClick, onLongClick) else Modifier),
        interactionSource = interaction,
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            contentColor = contentColor,
            focusedContainerColor = if (invert) cs.inverseSurface else container,
            focusedContentColor = if (invert) cs.inverseOnSurface else contentColor,
            pressedContainerColor = if (invert) cs.inverseSurface else container,
            pressedContentColor = if (invert) cs.inverseOnSurface else contentColor,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (highlighted) focusedScale + 0.04f else focusedScale),
        border = ClickableSurfaceDefaults.border(
            border = if (highlighted) Border(BorderStroke(3.dp, ringColor), shape = shape) else Border.None,
            // The ring sits a few dp outside the tile: on a white banner
            // (YouTube, Netflix) a ring on the edge itself disappears.
            focusedBorder = if (invert) Border.None
            else Border(BorderStroke(3.dp, ringColor), inset = RING_GAP, shape = RingShape(shape)),
        ),
        // No glow: a blurred shadow per focus change is costly on TV GPUs,
        // and the scale + ring/inversion already mark focus clearly.
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow.None),
    ) {
        // Container tiles get the raised top edge; artwork tiles and transparent
        // segments (which sit on a tile that has its own) stay clean.
        if (style == FocusStyle.Invert && container.alpha > 0f) Box(Modifier.matchParentSize().topHighlight(shape))
        content(focused)
    }
}

/**
 * Round robin along a row: Left on the first item goes to the last, Right on
 * the last to the first. Put it on every item; it tags the first and last with
 * [first] and [last]. [jump] moves focus, e.g. after scrolling a lazy row so
 * the target is composed.
 */
fun Modifier.wrapFocus(
    index: Int,
    count: Int,
    first: FocusRequester,
    last: FocusRequester,
    enabled: Boolean = true,
    jump: (FocusRequester, Int) -> Unit = { target, _ -> runCatching { target.requestFocus() } },
): Modifier {
    val isFirst = index == 0
    val isLast = index == count - 1
    return this
        .then(if (isFirst) Modifier.focusRequester(first) else Modifier)
        .then(if (isLast) Modifier.focusRequester(last) else Modifier)
        .then(
            if (!enabled || count < 2 || (!isFirst && !isLast)) Modifier
            else Modifier.onPreviewKeyEvent { e ->
                val (target, to) = when {
                    isFirst && e.key == Key.DirectionLeft -> last to count - 1
                    isLast && e.key == Key.DirectionRight -> first to 0
                    else -> return@onPreviewKeyEvent false
                }
                if (e.type == KeyEventType.KeyDown) jump(target, to)
                true
            }
        )
}

/** Space between a focused tile and its ring. */
private val RING_GAP = 4.dp

/**
 * The outline [RING_GAP] outside [tile]: its corners are that much rounder,
 * so the ring keeps the same distance all the way around, whatever the
 * tile's shape or the Corners setting.
 */
private data class RingShape(val tile: Shape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (tile !is CornerBasedShape) return tile.createOutline(size, layoutDirection, density)
        val gap = with(density) { RING_GAP.toPx() }
        val inner = Size(size.width - 2 * gap, size.height - 2 * gap)
        // A tile's corners never go past a half circle, however large the radius asked for.
        fun around(corner: CornerSize) = CornerSize(corner.toPx(inner, density).coerceAtMost(inner.minDimension / 2) + gap)
        return tile.copy(around(tile.topStart), around(tile.topEnd), around(tile.bottomEnd), around(tile.bottomStart))
            .createOutline(size, layoutDirection, density)
    }
}

/** Holding OK this long opens the long-press action instead of clicking. */
private const val LONG_PRESS_MS = 500L

/**
 * OK handled here instead of by the Surface, because TV remotes report a
 * hold differently: some send key repeats, some only a late release. A
 * short press clicks on release; a hold fires [onLongClick] once and its
 * release never clicks.
 */
internal fun Modifier.okPressAndHold(onClick: () -> Unit, onLongClick: () -> Unit): Modifier = composed {
    var downAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    onPreviewKeyEvent { e ->
        val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
        if (!ok) return@onPreviewKeyEvent false
        val now = SystemClock.uptimeMillis()
        when (e.type) {
            KeyEventType.KeyDown -> {
                if (e.nativeKeyEvent.repeatCount == 0) {
                    downAt = now
                    held = false
                } else if (!held && downAt != 0L && (e.nativeKeyEvent.isLongPress || now - downAt >= LONG_PRESS_MS)) {
                    held = true
                    onLongClick()
                }
            }
            KeyEventType.KeyUp -> {
                if (downAt != 0L && !held) {
                    // Remotes without key repeats: judge the hold by its length.
                    if (now - downAt >= LONG_PRESS_MS) onLongClick() else onClick()
                }
                downAt = 0L
            }
        }
        true
    }
}
