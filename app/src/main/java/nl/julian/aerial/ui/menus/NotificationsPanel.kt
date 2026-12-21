package nl.julian.aerial.ui.menus

import androidx.compose.ui.platform.LocalContext
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import nl.julian.aerial.ui.Text
import nl.julian.aerial.data.NotificationsRepository
import nl.julian.aerial.data.TvNotification
import nl.julian.aerial.theme.LocalSurfaces
import nl.julian.aerial.theme.Symbols

/**
 * Notifications in the side panel. Select one to open it; hold OK to
 * dismiss it or mute its kind. "Clear all" sits on top, muted ones at the end.
 */
@Composable
fun NotificationsPanel(
    items: List<TvNotification>,
    hasAccess: Boolean,
    /** Guest mode: say so, and don't list what's muted. */
    guest: Boolean,
    muted: Map<String, String>,
    onMute: (TvNotification) -> Unit,
    onUnmute: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    val cs = MaterialTheme.colorScheme
    // When a dismissed notification takes the focused row with it, put focus
    // back on the top row, so the panel always has something focused.
    var shown by remember { mutableIntStateOf(items.size) }
    var mutedShown by remember { mutableIntStateOf(muted.size) }
    /** The notification whose choices are open, and the row Back returns to. */
    var chosen by remember { mutableStateOf<TvNotification?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    val returnRow = remember { FocusRequester() }
    LaunchedEffect(items.size, muted.size) {
        if (items.size < shown || muted.size < mutedShown) runCatching { first.requestFocus() }
        shown = items.size
        mutedShown = muted.size
    }
    chosen?.let { n ->
        val dismiss = remember { FocusRequester() }
        SidePanel(n.title, onDismiss = { returnTo = n.key; chosen = null }, initialFocus = dismiss) {
            MenuRow(Symbols.Close, "Dismiss", focusRequester = dismiss, onClick = {
                returnTo = null
                chosen = null
                NotificationsRepository.dismiss(n)
            })
            MenuRow(
                Symbols.Hide, "Don't show these again",
                value = listOfNotNull(n.app, n.channel).joinToString(" · "),
                onClick = {
                    returnTo = null
                    chosen = null
                    onMute(n)
                },
            )
        }
        return
    }
    SidePanel("Alerts", onDismiss, initialFocus = if (items.any { it.key == returnTo }) returnRow else first) {
        if (items.isEmpty()) {
            Text(
                if (guest) "Guest mode is on, so your notifications stay hidden." else if (hasAccess) "You're all caught up." else "Notification access is off. Turn it on in Settings > System > Set up without a computer, or with adb (see README).",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            MenuRow(Symbols.Close, "Close", focusRequester = first, onClick = onDismiss)
            if (!guest) MutedRows(muted, onUnmute)
            return@SidePanel
        }
        MenuRow(Symbols.ClearAll, "Clear all", focusRequester = first, onClick = {
            NotificationsRepository.dismissAll()
            onDismiss()
        })
        val now = System.currentTimeMillis()
        items.forEach { n ->
            ListItem(
                selected = false,
                onClick = {
                    onDismiss()
                    NotificationsRepository.open(context, n)
                },
                onLongClick = { chosen = n },
                modifier = Modifier.fillMaxWidth().then(if (n.key == returnTo) Modifier.focusRequester(returnRow) else Modifier),
                overlineContent = {
                    Text(
                        "${n.app} · ${DateUtils.getRelativeTimeSpanString(n.postTime, now, DateUtils.MINUTE_IN_MILLIS)}",
                        maxLines = 1,
                    )
                },
                headlineContent = { Text(n.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = n.text?.let { { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
                leadingContent = {
                    n.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(36.dp).clip(CircleShape)) }
                },
                shape = ListItemDefaults.shape(shape = RoundedCornerShape(24.dp)),
                colors = ListItemDefaults.colors(
                    containerColor = LocalSurfaces.current.high,
                    contentColor = cs.onSurface,
                    focusedContainerColor = cs.inverseSurface,
                    focusedContentColor = cs.inverseOnSurface,
                ),
                scale = ListItemDefaults.scale(focusedScale = 1.03f),
            )
        }
        MutedRows(muted, onUnmute)
    }
}

/** The kinds of notifications that are muted; select one to show them again. */
@Composable
private fun MutedRows(muted: Map<String, String>, onUnmute: (String) -> Unit) {
    muted.forEach { (key, name) ->
        MenuRow(Symbols.Hide, name, value = "Muted · select to show again", onClick = { onUnmute(key) })
    }
}
