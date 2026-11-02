package nl.julian.aerial.ui.menus

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import nl.julian.aerial.data.ClockFace
import nl.julian.aerial.data.FocusColor
import nl.julian.aerial.data.Glass
import nl.julian.aerial.data.Look
import nl.julian.aerial.data.ReadyLook
import nl.julian.aerial.data.sameAs
import nl.julian.aerial.theme.LocalSurfaces
import nl.julian.aerial.ui.FocusStyle
import nl.julian.aerial.ui.FocusSurface
import nl.julian.aerial.ui.Text

/** The ready-made looks side by side, each with a little home screen drawn in that look, so they compare at a glance. */
@Composable
fun LookCards(looks: List<ReadyLook>, current: Look, onPick: (ReadyLook) -> Unit) {
    // Room above and below for the focused card to grow without being clipped.
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        looks.forEach { ready ->
            LookCard(ready, chosen = current.sameAs(ready.look), onClick = { onPick(ready) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun LookCard(ready: ReadyLook, chosen: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    FocusSurface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        container = if (chosen) cs.primaryContainer.copy(alpha = 0.5f) else LocalSurfaces.current.high,
        style = FocusStyle.Ring,
        focusedScale = 1.04f,
        // TalkBack: which look is in use, not only the word "Chosen".
        modifier = modifier.semantics { selected = chosen },
    ) {
        Column(Modifier.padding(8.dp)) {
            LookPreview(ready.look, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(12.dp)))
            Text(ready.name, style = MaterialTheme.typography.titleSmall, color = cs.onSurface, maxLines = 1, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            // Two lines, always: the cards stay the same height.
            Text(
                if (chosen) "Chosen" else ready.description, maxLines = 2, minLines = 2,
                style = MaterialTheme.typography.bodySmall,
                color = if (chosen) cs.primary else cs.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
            )
        }
    }
}

/**
 * A home screen in miniature: a dusk sky for the aerial, the clock, and the
 * dock on its panel. Drawn from the look itself and the TV's own colours, so
 * it shows what the look does, not a picture of it.
 */
@Composable
private fun LookPreview(look: Look, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val round = look.roundness / 100f
    val sky = Brush.verticalGradient(listOf(Color(0xFF26304F), Color(0xFF6B4E71), Color(0xFFD08A62)))
    Box(modifier.background(sky)) {
        // A dark hill line, so frosted and tinted panels have something to sit on.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp).background(Color(0xFF1A1622)))
        // The clock, top left.
        Box(Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 8.dp)) {
            when (look.clockFace) {
                ClockFace.Thin -> Text("16:20", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight(200))
                else -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf(Triple(cs.primaryContainer, cs.onPrimaryContainer, "16"), Triple(cs.tertiaryContainer, cs.onTertiaryContainer, "20")).forEach { (c, on, t) ->
                        Box(Modifier.background(c, RoundedCornerShape(4.dp * round + 1.dp)).padding(horizontal = 3.dp)) {
                            Text(t, color = on, fontSize = 10.sp, fontWeight = FontWeight(600 + look.fontWeight))
                        }
                    }
                }
            }
        }
        // The dock on its panel.
        val panel = when (look.glass) {
            Glass.Tinted -> Color.Black.copy(alpha = look.panelOpacity / 100f * 0.85f)
            else -> Color.White.copy(alpha = 0.16f)
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 8.dp).fillMaxWidth()
                .background(panel, RoundedCornerShape(10.dp * round + 1.dp)).padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val banners = listOf(Color.White, Color(0xFFE50914), Color(0xFF1A98FF), Color(0xFF113CCF))
            banners.forEachIndexed { i, banner ->
                val focused = i == 0
                val ring = when (look.focusColor) {
                    FocusColor.White -> Color.White
                    else -> cs.primary
                }
                Box(
                    Modifier.weight(1f).aspectRatio(16f / 9f)
                        .graphicsLayer { if (focused) rotationY = -look.tileDepth.degrees * 1.5f }
                        .then(if (focused) Modifier.border(1.5.dp, ring, RoundedCornerShape(5.dp * round + 1.dp)) else Modifier)
                        .padding(if (focused) 2.dp else 0.dp)
                        .background(if (look.tintedTiles) cs.primaryContainer else banner, RoundedCornerShape(4.dp * round + 1.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    // A tinted tile carries the app's icon; a banner its logo, here a plain mark.
                    Box(Modifier.size(width = 10.dp, height = 3.dp).background(if (look.tintedTiles) cs.onPrimaryContainer else Color.Black.copy(alpha = 0.35f), RoundedCornerShape(2.dp)))
                }
            }
        }
    }
}
