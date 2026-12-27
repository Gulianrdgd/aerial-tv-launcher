@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package nl.julian.aerial.ui

import nl.julian.aerial.theme.toScreenEdges
import nl.julian.aerial.theme.TILE_GAP
import nl.julian.aerial.theme.SCREEN_MARGIN
import nl.julian.aerial.theme.Section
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
import androidx.compose.foundation.layout.Spacer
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
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import android.util.Log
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
import nl.julian.aerial.theme.Symbols
import nl.julian.aerial.ui.widgets.startSafely

internal const val VISIBLE_CARDS = 4
private const val TITLE = "Continue watching"
/** How much a card grows on focus: less than an app tile, as it's larger. */
private const val CARD_SCALE = 1.08f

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
    // Null until the list has been read.
    val all by itemsFlow.collectAsStateWithLifecycle(null)
    val items = remember(all, hiddenApps) { all?.filter { it.pkg !in hiddenApps } }

    when {
        !hasAccess -> Section(modifier, title = TITLE) {
            AccessPill(onClick = { askAccess.launch(WatchNextRepository.PERMISSION) }, modifier = Modifier)
        }
        // Not read yet: keep the row's place, so the rows below don't jump when it comes in.
        items == null -> Section(modifier, title = TITLE) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height((maxWidth - TILE_GAP * (VISIBLE_CARDS - 1)) / VISIBLE_CARDS * 9 / 16))
            }
        }
        // Empty: say why, so the row doesn't look broken.
        items.isEmpty() -> Section(modifier, title = TITLE) {
            Text(
                "Nothing yet. Shows appear here when a streaming app adds them to Android TV's \"Watch next\" list, " +
                    "and not every app does. Hold OK on a show to leave its app out.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        else -> Section(modifier, title = TITLE) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = (maxWidth - TILE_GAP * (VISIBLE_CARDS - 1)) / VISIBLE_CARDS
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
            // Scroll so the cards stay in their grid, on the screen's margins.
            CompositionLocalProvider(LocalBringIntoViewSpec provides rememberMinimalScroll(SCREEN_MARGIN)) {
                LazyRow(
                    Modifier.toScreenEdges().focusRestorer(),
                    state = rowState,
                    contentPadding = PaddingValues(horizontal = SCREEN_MARGIN),
                    horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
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

/** Waits before artwork that failed is tried again; after the last one it stays empty. */
private val ARTWORK_RETRY_MS = listOf(5_000L, 30_000L, 120_000L)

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
        modifier = modifier.aspectRatio(16f / 9f).focusEffects(CARD_SCALE),
        style = FocusStyle.Ring,
        focusedScale = CARD_SCALE,
        onLongClick = onLongClick,
    ) { focused ->
        // On the Top Shelf the title shows only until the artwork is in: apps paint it into their posters.
        var loaded by remember(item.imageUri) { mutableStateOf(false) }
        // Not artwork that comes through another app (content:): each try starts that app again.
        var attempt by remember(item.imageUri) { mutableIntStateOf(0) }
        var failed by remember(item.imageUri) { mutableStateOf(false) }
        LaunchedEffect(failed) {
            if (!failed || attempt >= ARTWORK_RETRY_MS.size) return@LaunchedEffect
            delay(ARTWORK_RETRY_MS[attempt])
            attempt++
            failed = false
        }
        key(attempt) { AsyncImage(
            model = item.imageUri,
            // The title is read from the text below; only artwork without text carries it (the Top Shelf).
            contentDescription = if (plain && loaded) item.title else null,
            onSuccess = { if (plain) loaded = true },
            onError = {
                // Without the address: it can hold a server's token.
                if (item.imageUri != null) Log.w("Aerial", "artwork of ${item.pkg}: ${it.result.throwable.javaClass.simpleName}")
                failed = item.imageUri?.startsWith("content:") == false
            },
            contentScale = if (logo) ContentScale.Fit else ContentScale.Crop,
            // A logo is a badge in the corner, above the title, like in a channel guide.
            alignment = if (logo) Alignment.CenterStart else Alignment.Center,
            modifier = if (logo) Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 12.dp).height(32.dp).widthIn(max = 96.dp)
            else Modifier.fillMaxSize(),
        ) }
        RestDim(focused)
        if (plain && loaded) return@FocusSurface
        // Bottom shade, dark enough from the title down that it reads on white artwork too.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.1f to Color.Transparent,
                    0.4f to Color.Black.copy(alpha = 0.6f),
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
