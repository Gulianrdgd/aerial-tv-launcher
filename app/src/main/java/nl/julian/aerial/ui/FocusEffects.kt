package nl.julian.aerial.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme

/** How much darker artwork is while it doesn't have focus, so the focused tile stands out. */
private const val REST_DIM = 0.22f

/** Darkens a tile's artwork until it's [focused]. Put it last in the tile, or under its text. */
@Composable
fun BoxScope.RestDim(focused: Boolean) {
    val dim by animateFloatAsState(if (focused) 0f else REST_DIM, tween(200), label = "dim")
    Box(Modifier.matchParentSize().drawBehind { if (dim > 0f) drawRect(Color.Black, alpha = dim) })
}

/**
 * What a tile gains around it on focus: a soft [shadow] (16:9 tiles), and its
 * name underneath ([label]). Both are drawn outside the tile's bounds, so
 * nothing on the page moves; the rows leave room for the name.
 */
@Composable
fun Modifier.focusEffects(
    /** How much the tile grows on focus. */
    scale: Float,
    label: String? = null,
    shadow: Boolean = true,
    /** Cut the name off near the tile's own width, so it stays clear of its neighbours. */
    fitLabel: Boolean = true,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val shown = animateFloatAsState(if (focused) 1f else 0f, tween(200), label = "focus")
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge.copy(
        color = Color.White, shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), blurRadius = 6f),
    )
    return onFocusChanged { focused = it.isFocused }.drawBehind {
        val alpha = shown.value
        if (alpha == 0f) return@drawBehind
        if (shadow) {
            val w = size.width * scale
            val h = size.height * scale
            val padX = w * SHADOW_PAD / SHADOW_W
            val padY = h * SHADOW_PAD / SHADOW_H
            drawImage(
                TileShadow, alpha = alpha,
                dstOffset = IntOffset(((size.width - w) / 2 - padX).toInt(), ((size.height - h) / 2 - padY + 6.dp.toPx()).toInt()),
                dstSize = IntSize((w + 2 * padX).toInt(), (h + 2 * padY).toInt()),
            )
        }
        if (label != null) {
            val max = if (fitLabel) (size.width * scale).toInt() else Constraints.Infinity
            val text = measurer.measure(label, style, TextOverflow.Ellipsis, softWrap = false, maxLines = 1, constraints = Constraints(maxWidth = max))
            drawText(
                text, alpha = alpha,
                topLeft = Offset((size.width - text.size.width) / 2, size.height * (1 + scale) / 2 + LABEL_GAP.toPx()),
            )
        }
    }
}

/** Below the focused tile: past its ring, with a little air. */
private val LABEL_GAP = 8.dp

private const val SHADOW_W = 96
private const val SHADOW_H = 54
private const val SHADOW_PAD = 16

/** A 16:9 tile's shadow, blurred once and stretched to each tile: a live blur per focus change is costly on TV GPUs. */
private val TileShadow by lazy {
    val bmp = Bitmap.createBitmap(SHADOW_W + 2 * SHADOW_PAD, SHADOW_H + 2 * SHADOW_PAD, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(190, 0, 0, 0)
        maskFilter = BlurMaskFilter(SHADOW_PAD * 0.6f, BlurMaskFilter.Blur.NORMAL)
    }
    val p = SHADOW_PAD.toFloat()
    Canvas(bmp).drawRoundRect(p, p, p + SHADOW_W, p + SHADOW_H, 10f, 10f, paint)
    bmp.asImageBitmap()
}
