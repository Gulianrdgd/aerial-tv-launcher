package nl.julian.aerial.ui.menus

import nl.julian.aerial.ui.widgets.startSafely
import android.provider.Settings
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import nl.julian.aerial.data.ConfigStore
import nl.julian.aerial.data.SelfAdb
import nl.julian.aerial.data.SetupStep
import nl.julian.aerial.remote.RemoteButtonsService
import nl.julian.aerial.theme.Symbols

/**
 * Setup without a computer: turn on the TV's network debugging, select Set
 * up, choose Allow on the question the TV asks, and Aerial does what the
 * README's adb commands do. [switchOffStock] starts ticked where the stock
 * home screen keeps taking Home back.
 */
@Composable
fun SelfAdbPanel(onDismiss: () -> Unit, switchOffStock: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    var stock by remember { mutableStateOf(switchOffStock) }
    val remoteOff = remember { !RemoteButtonsService.isEnabled(context) }
    var remote by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var steps by remember { mutableStateOf<List<SetupStep>?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }

    SettingsPage("Set up without a computer", onDismiss, initialFocus = first) {
        MenuRow(
            Symbols.Settings, "1. Developer options",
            value = "Select to open About, then select Build seven times. Some TVs put About under System.",
            onClick = { context.startSafely(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }, focusRequester = first,
        )
        MenuRow(
            Symbols.Computer, "2. Network debugging",
            value = "Select to open Developer options. Turn on Network debugging (on Fire TV: ADB debugging), not Wireless debugging.",
            onClick = { context.startSafely(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) },
        )
        MenuRow(
            Symbols.Home, "Also switch off the stock home screen",
            value = if (stock) "Yes · for TVs where Home keeps opening it" else "No · select if Home keeps opening the TV's own home screen",
            onClick = { stock = !stock },
        )
        if (remoteOff) MenuRow(
            Symbols.Remote, "Also turn on Remote buttons",
            value = if (remote) "Yes · Aerial gets accessibility access" else "No · select for remote shortcuts, the sleep timer and the Input button",
            onClick = { remote = !remote },
        )
        MenuRow(
            Symbols.Play, "3. Set up",
            value = when {
                running -> "Choose Allow on the question the TV shows. Compiling takes a minute"
                steps != null -> "Done · select to run it again"
                else -> "The TV asks \"Allow USB debugging?\" for a computer: that's Aerial. Choose Allow"
            },
            onClick = {
                if (running) return@MenuRow
                running = true
                failure = null
                steps = null
                scope.launch {
                    SelfAdb.setUp(context, stock, remote)
                        .onSuccess {
                            steps = it
                            ConfigStore.get(context).update { c -> c.copy(debuggingReminder = true) }
                        }
                        .onFailure { failure = it.message ?: "Couldn't reach the TV's debugging" }
                    running = false
                }
            },
        )
        failure?.let { MenuRow(Symbols.Info, "That didn't work", value = it, onClick = { failure = null }) }
        steps?.forEach { step ->
            MenuRow(if (step.ok) Symbols.Show else Symbols.Info, step.name, value = if (step.ok) "Done" else step.note ?: "Didn't work", onClick = {})
        }
        if (steps != null) MenuRow(
            Symbols.Computer, "4. Turn off network debugging",
            value = "Select to open Developer options. Aerial doesn't need it any more, and while it's on, devices on your network can ask to control the TV.",
            onClick = { context.startSafely(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) },
        )
        MenuRow(
            Symbols.Shield, "Only these steps",
            value = "Aerial runs nothing else and disconnects. Revoke debugging authorisations takes it back.",
            onClick = {},
        )
    }
}
