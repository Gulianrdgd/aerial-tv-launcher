package nl.julian.aerial.ui.menus

import android.app.SearchManager
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import kotlinx.coroutines.flow.emptyFlow
import nl.julian.aerial.data.AppEntry
import nl.julian.aerial.data.InputsRepository
import nl.julian.aerial.data.LiveTvRepository
import nl.julian.aerial.data.Search
import nl.julian.aerial.data.TvInput
import nl.julian.aerial.data.WatchNextRepository
import nl.julian.aerial.theme.LocalSurfaces
import nl.julian.aerial.theme.Symbols
import nl.julian.aerial.ui.widgets.startSafely
import nl.julian.aerial.ui.widgets.startSearch

/** Results per kind; more than this and the list is longer than the screen. */
private const val PER_KIND = 6

/**
 * Search everything on the home screen as you type: apps and folders, inputs,
 * live channels and Continue Watching. The keyboard's microphone works too.
 * The last row hands the words to the TV's own search (the Assistant).
 */
@Composable
fun SearchPanel(
    /** Apps and folders as on the home screen (only the allowed ones in kids mode). */
    apps: List<AppEntry>,
    inputs: List<TvInput>,
    liveTv: Boolean,
    /** Search Continue Watching too (not for guests or kids). */
    watching: Boolean,
    onApp: (AppEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext
    val cs = MaterialTheme.colorScheme
    val field = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val shows by remember(watching) { if (watching && WatchNextRepository.hasAccess(app)) WatchNextRepository.items(app) else emptyFlow() }
        .collectAsStateWithLifecycle(emptyList())
    val channels by remember(liveTv) { if (liveTv) LiveTvRepository.channels(app) else emptyFlow() }
        .collectAsStateWithLifecycle(emptyList())

    fun open(intent: Intent?) {
        onDismiss()
        intent?.let(context::startSafely)
    }
    fun assistant() {
        onDismiss()
        val search = Intent(SearchManager.INTENT_ACTION_GLOBAL_SEARCH).putExtra(SearchManager.QUERY, query.trim())
        if (runCatching { context.startActivity(search.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) context.startSearch()
    }

    SidePanel("Search", onDismiss, initialFocus = field) {
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleLarge.copy(color = cs.onSurface),
            cursorBrush = SolidColor(cs.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                // Enter opens the best match, as on a phone's app drawer.
                Search.rank(apps, query) { it.label }.firstOrNull()?.let { onDismiss(); onApp(it) } ?: assistant()
            }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .focusRequester(field)
                .onFocusChanged { focused = it.isFocused }
                .background(LocalSurfaces.current.highest, CircleShape)
                .border(2.dp, if (focused) cs.primary else cs.borderVariant, CircleShape)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        )
        if (query.isBlank()) {
            MenuRow(Symbols.Info, "Type a name", value = "Apps, inputs, live channels and shows. The keyboard's microphone works too.", onClick = { runCatching { field.requestFocus() } })
            return@SidePanel
        }
        Search.rank(apps, query) { it.label }.take(PER_KIND).forEach { a ->
            MenuRow(if (a.pkg.startsWith(FOLDER_PREFIX)) Symbols.Folder else Symbols.Play, a.label, onClick = { onDismiss(); onApp(a) })
        }
        Search.rank(inputs, query) { it.label }.take(PER_KIND).forEach { input ->
            MenuRow(Symbols.Input, input.label, value = "Input", onClick = { open(InputsRepository.switchIntent(input)) })
        }
        Search.rank(channels, query) { "${it.name} ${it.program.orEmpty()}" }.take(PER_KIND).forEach { ch ->
            MenuRow(
                Symbols.MediaPlayer, ch.name, value = listOfNotNull(ch.number, ch.program).joinToString(" · ").ifEmpty { null },
                onClick = { open(LiveTvRepository.launchIntent(ch)) },
            )
        }
        Search.rank(shows, query) { it.title }.take(PER_KIND).forEach { show ->
            MenuRow(Symbols.Play, show.title, value = show.subtitle ?: "Continue watching", onClick = { open(WatchNextRepository.launchIntent(app, show)) })
        }
        MenuRow(Symbols.Search, "Search for \"${query.trim()}\"", value = "With the TV's own search", onClick = ::assistant)
    }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
}
