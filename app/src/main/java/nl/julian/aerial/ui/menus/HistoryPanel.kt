package nl.julian.aerial.ui.menus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.julian.aerial.data.ConfigStore
import nl.julian.aerial.theme.Symbols

/** Earlier settings Aerial kept on the TV, one a day and one per version; selecting one restores it. */
@Composable
fun HistoryPanel(onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val store = remember { ConfigStore.get(context) }
    val scope = rememberCoroutineScope()
    val snapshots by produceState(emptyList<Triple<java.time.LocalDate, String, java.io.File>>()) {
        value = withContext(Dispatchers.IO) { store.snapshots() }
    }
    val first = remember { FocusRequester() }
    val format = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL) }
    SettingsPage("Earlier settings", onDismiss, initialFocus = first) {
        if (snapshots.isEmpty()) MenuRow(Symbols.Info, "None yet", value = "Aerial keeps a copy each day", onClick = onDismiss, focusRequester = first)
        snapshots.forEachIndexed { i, (date, version, file) ->
            MenuRow(
                Symbols.Storage, date.format(format), value = "Aerial $version · select to go back to these",
                focusRequester = if (i == 0) first else null,
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { store.restore(file) }
                        onDismiss()
                    }
                },
            )
        }
    }
}
