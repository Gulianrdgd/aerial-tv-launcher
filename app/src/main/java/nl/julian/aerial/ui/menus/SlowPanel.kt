package nl.julian.aerial.ui.menus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.julian.aerial.data.SlowKind
import nl.julian.aerial.data.SlowLog
import nl.julian.aerial.data.SlowMoment
import nl.julian.aerial.theme.Symbols

/** What [SlowLog] kept, newest first, and whether Android compiled this version. */
@Composable
fun SlowPanel(onFix: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val state by produceState<Pair<Boolean?, List<SlowMoment>>?>(null) {
        value = withContext(Dispatchers.IO) { SlowLog.compiled(context) to SlowLog.read(context) }
    }
    val first = remember { FocusRequester() }
    val format = remember { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(ZoneId.systemDefault()) }
    SettingsPage("Slow moments", onDismiss, initialFocus = first) {
        MenuRow(
            Symbols.Info, "What's in this list",
            value = "Slow starts, freezes, and when Android closed Aerial. It stays on the TV",
            onClick = onDismiss, focusRequester = first,
        )
        val (compiled, moments) = state ?: return@SettingsPage
        if (compiled != null) MenuRow(
            Symbols.Speed, "Compiled for this TV",
            value = if (compiled) "Yes, Aerial runs at full speed" else "No, so Aerial is slower than it should be · select to fix",
            onClick = { if (!compiled) onFix() },
        )
        if (moments.isEmpty()) MenuRow(Symbols.Show, "Nothing yet", onClick = onDismiss)
        moments.forEach { MenuRow(Symbols.Timer, it.text(), value = format.format(Instant.ofEpochMilli(it.at)), onClick = {}) }
    }
}

private fun SlowMoment.text(): String {
    val seconds = (ms / 1000f).roundToInt()
    return when (kind) {
        SlowKind.Start -> "Took $seconds s to start"
        SlowKind.Freeze -> "Froze for $seconds s"
        SlowKind.NoMemory -> "Closed behind another app, the TV needed the memory"
        SlowKind.NoMemoryOnScreen -> "Closed while on screen, the TV needed the memory"
        SlowKind.NotResponding -> "Closed because it didn't respond"
        SlowKind.Crash -> "Crashed"
    }
}
