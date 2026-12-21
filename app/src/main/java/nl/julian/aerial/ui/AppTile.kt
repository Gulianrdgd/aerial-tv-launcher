package nl.julian.aerial.ui

import nl.julian.aerial.data.FocusColor
import kotlinx.coroutines.launch
import com.materialkolor.score.Score
import com.materialkolor.quantize.QuantizerCelebi
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import nl.julian.aerial.ui.Text
import nl.julian.aerial.data.AppEntry

/**
 * 16:9 rounded app tile. [tinted]: a theme-coloured tile with the app's
 * icon and name, so every app sits in the same palette as the aerial.
 * Otherwise the app's own leanback banner (icon + name when it has none).
 */
@Composable
fun AppTile(
    app: AppEntry,
    radius: Dp,
    onLaunch: () -> Unit,
    modifier: Modifier = Modifier,
    tinted: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    /** Lifted with a primary-colour ring while the user is moving it. */
    moving: Boolean = false,
    /** Tilt in degrees toward the direction focus arrived from; 0 = flat. */
    depth: Float = 0f,
    focusColor: FocusColor = FocusColor.White,
    /** The app's name under the tile on focus, when it shows a banner; the rows around it need room for it. */
    nameOnFocus: Boolean = false,
) {
    val showBanner = !tinted && app.banner != null
    // The app's colour takes a colour analysis of its banner: in the background,
    // so a grid of tiles doesn't do one each on the main thread as it builds.
    val appColor by produceState<Color?>(null, focusColor == FocusColor.App, app.banner, app.icon) {
        if (focusColor != FocusColor.App) return@produceState
        value = withContext(Dispatchers.Default) { (app.banner ?: app.icon)?.let(::accentOf) }
    }
    val ring = when (focusColor) {
        FocusColor.White -> null
        FocusColor.Aerial -> MaterialTheme.colorScheme.primary
        FocusColor.App -> appColor
    }
    val scope = rememberCoroutineScope()
    val tilt = remember { Animatable(0f) }
    val tiltX = remember { Animatable(0f) }
    FocusSurface(
        ring = ring,
        onClick = onLaunch,
        shape = RoundedCornerShape(radius),
        focusedScale = TILE_SCALE,
        modifier = modifier
            .aspectRatio(16f / 9f)
            .focusEffects(TILE_SCALE, label = app.label.takeIf { nameOnFocus && showBanner })
            .then(
                if (depth == 0f) Modifier else Modifier
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            // Lean into the move, then spring back flat.
                            scope.launch { tilt.snapTo(FocusMove.dx * depth); tilt.animateTo(0f, spring(0.45f, 120f)) }
                            scope.launch { tiltX.snapTo(-FocusMove.dy * depth); tiltX.animateTo(0f, spring(0.45f, 120f)) }
                        }
                    }
                    .graphicsLayer {
                        rotationY = tilt.value
                        rotationX = tiltX.value
                        cameraDistance = 14 * density
                    }
            ),
        style = if (showBanner) FocusStyle.Ring else FocusStyle.Invert,
        onLongClick = onLongPress,
        highlighted = moving,
    ) { focused ->
        if (showBanner) {
            Image(
                bitmap = app.banner!!,
                contentDescription = app.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            RestDim(focused)
        } else {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                if (app.icon != null) {
                    Image(
                        bitmap = app.icon,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)),
                    )
                }
                Text(
                    app.label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** How much an app tile grows on focus. */
private const val TILE_SCALE = 1.10f

/** Keeps a grid row's columns aligned when the last row is short. */
@Composable
fun EmptyTileSlot(modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Spacer(modifier.aspectRatio(16f / 9f))
}

/** The last D-pad move, set by MainActivity, so a tile can lean into it when it takes focus. */
object FocusMove {
    @Volatile var dx = 0f
    @Volatile var dy = 0f
}

/** The banner's most characteristic colour (Material's quantize + score), for the focus ring. */
private fun accentOf(art: ImageBitmap): Color? = runCatching {
    // Banners are hardware bitmaps (in graphics memory), which can't be read pixel by pixel.
    val source = art.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
    val small = Bitmap.createScaledBitmap(source, 32, 18, true)
    val pixels = IntArray(32 * 18).also { small.getPixels(it, 0, 32, 0, 0, 32, 18) }
    Score.score(QuantizerCelebi.quantize(pixels, 16)).firstOrNull()?.let { Color(it) }
}.getOrNull()
