@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package nl.julian.aerial.ui

import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import nl.julian.aerial.ui.Text
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.emptyFlow
import nl.julian.aerial.data.WatchNextItem
import nl.julian.aerial.data.WatchNextRepository
import nl.julian.aerial.theme.PANEL_PADDING
import nl.julian.aerial.theme.SectionPanel
import nl.julian.aerial.theme.Symbols
import nl.julian.aerial.ui.widgets.startSafely

internal const val VISIBLE_CARDS = 4
private const val TITLE = "Continue watching"
internal val GAP = 20.dp

/**
 * Monet's big top row: what you were watching, newest first. Without
 * TV-listings access it collapses to one pill that asks for it.
 */
@Composable
fun WatchNextRow(
    radius: Dp,
    modifier: Modifier = Modifier,
    /** Apps whose items the user took out of the row. */
    hiddenApps: Set<String> = emptySet(),
    /** Hold OK on a card: leave that app out of the row. */
    onHideApp: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Re-checked on every resume: access can be granted in Settings or via adb.
    var hasAccess by remember { mutableStateOf(WatchNextRepository.hasAccess(context)) }
    LaunchedEffect(lifecycle) {
        lifecycle.currentStateFlow.collect {
            if (it == Lifecycle.State.RESUMED) hasAccess = WatchNextRepository.hasAccess(context)
        }
    }
    val askAccess = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasAccess = it
    }

    val itemsFlow = remember(hasAccess) {
        if (hasAccess) WatchNextRepository.items(context.applicationContext) else emptyFlow()
    }
    val all by itemsFlow.collectAsStateWithLifecycle(emptyList())
    val items = all.filter { it.pkg !in hiddenApps }

    when {
        !hasAccess -> SectionPanel(modifier, title = TITLE) {
            AccessPill(onClick = { askAccess.launch(WatchNextRepository.PERMISSION) }, modifier = Modifier)
        }
        // The row handles its own edge padding (horizontalPadding = 0), so
        // cards scroll right up to the panel's sides; the vertical padding
        // leaves room for the focused card's ring.
        // Empty: say why, so the row doesn't look broken.
        items.isEmpty() -> SectionPanel(modifier, title = TITLE) {
            Text(
                "Nothing yet. Shows appear here when a streaming app adds them to Android TV's \"Watch next\" list, " +
                    "and not every app does. Hold OK on a show to leave its app out.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        else -> SectionPanel(modifier, title = TITLE, horizontalPadding = 0.dp) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = (maxWidth - PANEL_PADDING * 2 - GAP * (VISIBLE_CARDS - 1)) / VISIBLE_CARDS
            val rowState = rememberLazyListState()
            val scope = rememberCoroutineScope()
            val first = remember { FocusRequester() }
            val last = remember { FocusRequester() }
            // Round robin: scroll the far end into view first, so it's there to take focus.
            val jump = { target: FocusRequester, index: Int ->
                scope.launch {
                    rowState.scrollToItem(index)
                    withFrameNanos { }
                    runCatching { target.requestFocus() }
                }
                Unit
            }
            // Scroll so the cards stay in their grid, flush with the panel's padding on both sides.
            CompositionLocalProvider(LocalBringIntoViewSpec provides rememberMinimalScroll(PANEL_PADDING)) {
                LazyRow(
                    Modifier.focusRestorer(),
                    state = rowState,
                    contentPadding = PaddingValues(horizontal = PANEL_PADDING, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(GAP),
                ) {
                    itemsIndexed(items, key = { _, it -> it.id }) { i, item ->
                        WatchNextCard(
                            item, radius, Modifier.wrapFocus(i, items.size, first, last, jump = jump).width(cardWidth),
                            onClick = { WatchNextRepository.launchIntent(context, item)?.let(context::startSafely) },
                            onLongClick = item.pkg?.let { pkg -> { onHideApp(pkg) } },
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
internal fun WatchNextCard(
    item: WatchNextItem, radius: Dp, modifier: Modifier, onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
    /** The image is a logo: a small badge above the title, not the card's picture. */
    logo: Boolean = false,
    /** Artwork only once it has loaded, as on the Top Shelf: apps paint the title into their posters there. */
    plain: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    FocusSurface(
        onClick = onClick,
        shape = RoundedCornerShape(radius),
        focusedShape = RoundedCornerShape(radius + 6.dp),
        modifier = modifier.aspectRatio(16f / 9f),
        style = FocusStyle.Ring,
        focusedScale = 1.06f,
        onLongClick = onLongClick,
    ) {
        // On the Top Shelf the title shows only until the artwork is in: apps paint it into their posters.
        var loaded by remember(item.imageUri) { mutableStateOf(false) }
        AsyncImage(
            model = item.imageUri,
            // The title is read from the text below; only artwork without text carries it (the Top Shelf).
            contentDescription = if (plain && loaded) item.title else null,
            onSuccess = { loaded = true },
            contentScale = if (logo) ContentScale.Fit else ContentScale.Crop,
            // A logo is a badge in the corner, above the title, like in a channel guide.
            alignment = if (logo) Alignment.CenterStart else Alignment.Center,
            modifier = if (logo) Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 12.dp).height(32.dp).widthIn(max = 96.dp)
            else Modifier.fillMaxSize(),
        )
        if (plain && loaded) return@FocusSurface
        // Bottom shade so the title reads on any artwork.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.2f to Color.Transparent,
                    0.55f to Color.Black.copy(alpha = 0.55f),
                    1f to Color.Black.copy(alpha = 0.85f),
                )
            )
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            item.subtitle?.let {
                Text(
                    it, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            item.progress?.let { p ->
                // M3 linear progress: primary indicator, gap, track.
                Row(Modifier.padding(top = 10.dp).fillMaxWidth().height(4.dp)) {
                    Box(Modifier.weight(p.coerceAtLeast(0.01f)).fillMaxHeight().background(cs.primary, CircleShape))
                    if (p < 0.99f) {
                        Box(Modifier.padding(start = 4.dp).weight(1f - p).fillMaxHeight().background(Color.White.copy(alpha = 0.28f), CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessPill(onClick: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth()) {
        FocusSurface(onClick = onClick, shape = CircleShape, modifier = Modifier.height(56.dp), focusedScale = 1.05f) { focused ->
            Row(
                Modifier.fillMaxHeight().padding(start = 8.dp, end = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).background(if (focused) cs.primary else cs.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(Symbols.Play), null,
                        tint = if (focused) cs.onPrimary else cs.onPrimaryContainer, modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.padding(start = 14.dp)) {
                    Text("Show Continue Watching", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Allow access to what your apps are playing",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalContentColor.current.copy(alpha = 0.72f),
                    )
                }
            }
        }
    }
}
