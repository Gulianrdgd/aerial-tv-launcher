package nl.julian.aerial.ui.widgets

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import nl.julian.aerial.theme.panel
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import nl.julian.aerial.ui.Text
import nl.julian.aerial.ui.tr
import coil3.compose.AsyncImage
import nl.julian.aerial.data.NowPlaying
import nl.julian.aerial.theme.LocalSurfaces
import nl.julian.aerial.theme.Symbols
import nl.julian.aerial.theme.topHighlight
import nl.julian.aerial.ui.FocusSurface
import kotlin.math.PI
import kotlin.math.sin

/** Media card on one line: album art, title and wavy progress, then transport buttons. */
@Composable
fun NowPlayingCard(
    media: NowPlaying,
    radius: Dp,
    modifier: Modifier = Modifier,
    /** On the same translucent panel as the dock (editorial bar), instead of a tile inside the classic bar. */
    onPanel: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val inset = 10.dp
    Row(
        modifier
            .then(
                if (onPanel) Modifier.panel(RoundedCornerShape(radius))
                else Modifier.background(tileColor(), RoundedCornerShape(radius)).topHighlight(RoundedCornerShape(radius))
            )
            .padding(inset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // As tall as the card allows, and square: the top bar sets the card's height.
        Box(Modifier.heightIn(max = 84.dp).fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape((radius - inset).coerceAtLeast(0.dp))).background(cs.secondaryContainer)) {
            if (media.art != null) {
                Image(media.art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else if (media.artUri != null) {
                AsyncImage(media.artUri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        // Title and artist, then the buttons and the progress on one line. Stacked
        // under each other they need more height than the top bar gives the
        // card, and the buttons got squeezed into flat slivers.
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(
                    media.title, style = MaterialTheme.typography.titleSmall, color = cs.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                media.artist?.let {
                    Text(
                        it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkipButton(Symbols.SkipPrevious, "Previous") { media.previous() }
                PlayPauseButton(media.playing) { media.playPause() }
                SkipButton(Symbols.SkipNext, "Next") { media.next() }
                WavyProgress(media, Modifier.padding(start = 6.dp).weight(1f).height(10.dp))
            }
        }
    }
}

/**
 * M3 Expressive wavy progress: the elapsed part is a travelling wave (flat
 * when paused), then a gap, the remaining track, and a stop dot at the end.
 * Position is read at draw time, so it advances without recomposition.
 */
@Composable
private fun WavyProgress(media: NowPlaying, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val phase = if (media.playing) {
        val t = rememberInfiniteTransition(label = "wave")
        t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "phase").value
    } else 0f
    val path = remember { Path() }
    Canvas(modifier) {
        val stroke = 4.dp.toPx()
        val gap = 4.dp.toPx()
        val amp = if (media.playing) 2.5.dp.toPx() else 0f
        val wavelength = 20.dp.toPx()
        val mid = size.height / 2
        val fraction = if (media.duration > 0) (media.positionNow().toFloat() / media.duration).coerceIn(0f, 1f) else 0f
        val split = size.width * fraction

        path.reset()
        path.moveTo(stroke / 2, mid)
        // The wave eases to flat over half a wavelength at both ends, so its start
        // and its tip stay on the line instead of bobbing (and seeming to skip).
        val ramp = wavelength / 2
        var x = stroke / 2
        while (x < split) {
            val ease = minOf(1f, (x - stroke / 2) / ramp, (split - x) / ramp).coerceAtLeast(0f)
            path.lineTo(x, mid + ease * amp * sin(2 * PI * (x / wavelength - phase)).toFloat())
            x += 2f
        }
        if (split > stroke / 2) path.lineTo(split, mid)
        drawPath(path, cs.primary, style = Stroke(stroke, cap = StrokeCap.Round))
        val trackStart = split + gap + stroke
        if (trackStart < size.width - stroke) {
            drawLine(cs.secondaryContainer, Offset(trackStart, mid), Offset(size.width - stroke / 2, mid), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        drawCircle(cs.primary, radius = stroke / 2, center = Offset(size.width - stroke / 2, mid))
    }
}

/** Filled primary button that morphs from a pill (paused) to a rounded square (playing). */
@Composable
private fun PlayPauseButton(playing: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val corner by animateDpAsState(if (playing) 12.dp else 18.dp, spring(dampingRatio = 0.6f), label = "morph")
    FocusSurface(
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        container = cs.primary,
        modifier = Modifier.width(44.dp).height(BUTTON),
        focusedScale = 1.1f,
    ) { focused ->
        Icon(
            painterResource(if (playing) Symbols.Pause else Symbols.Play),
            contentDescription = tr(if (playing) "Pause" else "Play"),
            tint = if (focused) cs.inverseOnSurface else cs.onPrimary,
            modifier = Modifier.align(Alignment.Center).size(20.dp),
        )
    }
}

@Composable
private fun SkipButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        shape = CircleShape,
        container = LocalSurfaces.current.highest,
        modifier = Modifier.size(BUTTON),
        focusedScale = 1.12f,
    ) {
        Icon(painterResource(icon), contentDescription = tr(label), modifier = Modifier.align(Alignment.Center).size(16.dp))
    }
}

/** Height of the player's buttons: with the title and artist, it fits the top bar's card without squeezing. */
private val BUTTON = 28.dp
