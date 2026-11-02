@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package nl.julian.aerial.ui

import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import nl.julian.aerial.ui.Text
import androidx.tv.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import nl.julian.aerial.data.WatchNextRepository
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.height
import nl.julian.aerial.data.WatchNextItem
import nl.julian.aerial.data.PlexRepository
import nl.julian.aerial.data.PlexLogin
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nl.julian.aerial.data.AppRepository
import nl.julian.aerial.data.JellyfinLogin
import nl.julian.aerial.data.JellyfinRepository
import nl.julian.aerial.data.LiveTvRepository
import nl.julian.aerial.theme.PANEL_PADDING
import nl.julian.aerial.theme.SectionPanel
import nl.julian.aerial.ui.widgets.startSafely

/**
 * What to watch next on your Jellyfin server. Jellyfin's TV app has no
 * documented link to one show, so a card opens the app.
 */
@Composable
fun JellyfinRow(login: JellyfinLogin, radius: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val items by remember(login) { JellyfinRepository.items(context.applicationContext, login) }.collectAsStateWithLifecycle(emptyList())
    ServerRow("Jellyfin", items, radius, modifier) { AppRepository.launchIntent(context, JellyfinRepository.APP)?.let(context::startSafely) }
}

/** Plex's On Deck; a card opens the Plex app. */
@Composable
fun PlexRow(login: PlexLogin, radius: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val items by remember(login) { PlexRepository.items(context.applicationContext, login) }.collectAsStateWithLifecycle(emptyList())
    ServerRow("Plex", items, radius, modifier) { AppRepository.launchIntent(context, PlexRepository.APP)?.let(context::startSafely) }
}

/** A row of 16:9 cards, as for a media server or live TV; [onClick] opens a card. */
@Composable
internal fun ServerRow(
    title: String, items: List<WatchNextItem>, radius: Dp, modifier: Modifier,
    /** Images that are logos, not pictures: fitted in the card, not cropped to fill it. */
    logos: Set<Long> = emptySet(),
    onClick: (WatchNextItem) -> Unit,
) {
    if (items.isEmpty()) return
    SectionPanel(modifier, title = title, horizontalPadding = 0.dp) {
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
                            onClick = { onClick(item) },
                            logo = item.id in logos,
                        )
                    }
                }
            }
        }
    }
}

/** Live channels with what's on now; a card tunes to its channel. */
@Composable
fun LiveTvRow(radius: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val channels by remember { LiveTvRepository.channels(context.applicationContext) }.collectAsStateWithLifecycle(emptyList())
    val items = remember(channels) {
        channels.map { ch ->
            val where = listOfNotNull(ch.number, ch.name).joinToString(" · ")
            WatchNextItem(
                id = ch.id, pkg = null, title = ch.program ?: ch.name, subtitle = if (ch.program != null) where else ch.number,
                imageUri = ch.imageUri, intentUri = null, progress = ch.progress,
            )
        }
    }
    val logos = remember(channels) { channels.filter { it.imageIsLogo }.map { it.id }.toSet() }
    ServerRow("Live TV", items, radius, modifier, logos) { item ->
        channels.firstOrNull { it.id == item.id }?.let { context.startSafely(LiveTvRepository.launchIntent(it)) }
    }
}

/** Cards across the Top Shelf, as many as fit at once. */
private const val SHELF_CARDS = 5

/**
 * The Top Shelf, as on an Apple TV: what the app focused in the dock offers
 * (its own rows on the Android TV home screen), on a panel above the dock
 * like every other section. It keeps its height when an app offers nothing,
 * so the dock doesn't jump while you move along it.
 */
@Composable
fun TopShelf(app: String, items: List<WatchNextItem>, radius: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    SectionPanel(modifier, title = app, horizontalPadding = 0.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = (maxWidth - PANEL_PADDING * 2 - GAP * (SHELF_CARDS - 1)) / SHELF_CARDS
            val height = cardWidth * 9 / 16 + 20.dp
            if (items.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(height).padding(start = PANEL_PADDING + 8.dp, end = PANEL_PADDING), contentAlignment = Alignment.CenterStart) {
                    Text(
                        "Nothing from $app to show here", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@BoxWithConstraints
            }
            val rowState = rememberLazyListState()
            // A new app's row starts at its beginning.
            LaunchedEffect(items.firstOrNull()?.pkg) { rowState.scrollToItem(0) }
            // Scroll so the cards stay in their grid, flush with the panel's padding on both sides.
            CompositionLocalProvider(LocalBringIntoViewSpec provides rememberMinimalScroll(PANEL_PADDING)) {
                LazyRow(
                    Modifier.fillMaxWidth().height(height).focusRestorer(),
                    state = rowState,
                    contentPadding = PaddingValues(horizontal = PANEL_PADDING, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(GAP),
                ) {
                    itemsIndexed(items, key = { _, it -> it.id }) { _, item ->
                        WatchNextCard(
                            item, radius, Modifier.width(cardWidth),
                            onClick = { WatchNextRepository.launchIntent(context, item)?.let(context::startSafely) },
                            plain = true,
                        )
                    }
                }
            }
        }
    }
}
