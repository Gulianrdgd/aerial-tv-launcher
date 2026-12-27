package nl.julian.aerial.ui.menus

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import nl.julian.aerial.data.LauncherConfig
import nl.julian.aerial.data.NowPlayingRepository
import nl.julian.aerial.data.OwnMedia
import nl.julian.aerial.data.SelfAdb
import nl.julian.aerial.data.WatchNextRepository
import nl.julian.aerial.media.LauncherListenerService
import nl.julian.aerial.remote.RemoteButtonsService
import nl.julian.aerial.theme.Symbols
import nl.julian.aerial.ui.widgets.startSafely
import nl.julian.aerial.wallpaper.LocalMedia

/** What the TV lets Aerial see or do, whether it's on, and where to turn it off. */
@Composable
fun PrivacyAccessPanel(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    // Read again on return from the TV's settings.
    var checks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        checks++
        onPauseOrDispose { }
    }
    val notifications = remember(checks) { NowPlayingRepository.hasAccess(context) }
    val watching = remember(checks) { WatchNextRepository.hasAccess(context) }
    val photos = remember(checks) { LocalMedia.hasAccess(context) }
    val remote = remember(checks) { RemoteButtonsService.isEnabled(context) }
    val debugging by produceState(false, checks) { value = SelfAdb.debuggingOn() }

    // Most TVs have no screen for notification access: then the row says how to turn it off instead.
    val listeners = remember {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).takeIf { it.resolveActivity(context.packageManager) != null }
    }
    var adbShown by remember { mutableStateOf(false) }
    val command = "adb shell cmd notification disallow_listener ${context.packageName}/${LauncherListenerService::class.java.name}"

    SettingsPage("What Aerial can access", onDismiss, initialFocus = first) {
        MenuRow(
            Symbols.Notifications, "Notifications and what's playing", focusRequester = first,
            value = if (adbShown) command else state(notifications, "for Alerts and Now Playing"),
            onClick = { if (listeners != null) context.startSafely(listeners) else if (notifications) adbShown = !adbShown },
        )
        MenuRow(
            Symbols.Play, "What you're watching", value = state(watching, "for Continue Watching, Top Shelf and Live TV"),
            onClick = { context.startSafely(appInfo(context)) },
        )
        MenuRow(
            Symbols.Photos, "Photos and videos", value = state(photos, "for your own backgrounds"),
            onClick = { context.startSafely(appInfo(context)) },
        )
        MenuRow(
            Symbols.Remote, "The remote's buttons", value = state(remote, "for Remote buttons, shortcuts and the sleep timer"),
            onClick = { context.startSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
        )
        MenuRow(
            Symbols.Computer, "Network debugging",
            value = if (debugging) "On · Aerial only needs it for Set up without a computer. Select to turn it off"
            else "Off · some TVs also have Wireless debugging, which Aerial can't check",
            onClick = { context.startSafely(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) },
        )
        MenuRow(Symbols.Grid, "Installed apps", value = "Always · a home screen has to list them", onClick = {})
    }
}

private fun state(on: Boolean, use: String) = if (on) "On · $use" else "Off · $use"

private fun appInfo(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

/** Every server Aerial talks to, what for, and how to stop it. */
@Composable
fun ConnectionsPanel(config: LauncherConfig, update: ((LauncherConfig) -> LauncherConfig) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    fun host(server: String) = server.substringAfter("://").substringBefore('/')
    fun connected(server: String) = "Connected to ${host(server)} · select to sign out"
    SettingsPage("Where Aerial connects", onDismiss, initialFocus = first) {
        MenuRow(
            Symbols.PartlyCloudy, "Weather", focusRequester = first,
            value = if (config.weather) "On · open-meteo.com gets the name and location of your city. Select to turn off"
            else "Off · night mode and the aerials go by the clock",
            onClick = { update { it.copy(weather = !it.weather) } },
        )
        MenuRow(
            Symbols.Info, "Updates",
            value = if (config.updateCheck) "On · asks api.github.com for the newest version once a day and when Settings opens. Select to turn off" else "Off",
            onClick = { update { it.copy(updateCheck = !it.updateCheck) } },
        )
        MenuRow(
            Symbols.Landscape, "Aerials",
            value = if (config.ownMedia == OwnMedia.Only) "Off while your own photos and videos play instead"
            else "Videos from Apple, Amazon and GitHub. To stop, play your own photos and videos instead (Settings > Aerials)",
            onClick = {},
        )
        MenuRow(
            Symbols.Photos, "Show artwork", value = "From wherever your streaming apps keep it. To stop, hide Continue Watching and Top Shelf",
            onClick = {},
        )
        config.immich?.let { MenuRow(Symbols.Photos, "Immich", value = connected(it.server), onClick = { update { c -> c.copy(immich = null) } }) }
        config.homeAssistant?.let { MenuRow(Symbols.Home, "Home Assistant", value = connected(it.server), onClick = { update { c -> c.copy(homeAssistant = null) } }) }
        config.plex?.let { MenuRow(Symbols.MediaPlayer, "Plex", value = connected(it.server), onClick = { update { c -> c.copy(plex = null) } }) }
        config.jellyfin?.let { MenuRow(Symbols.MediaPlayer, "Jellyfin", value = connected(it.server), onClick = { update { c -> c.copy(jellyfin = null) } }) }
        if (config.links.isNotEmpty()) MenuRow(
            Symbols.Disc, "Video and photo links", value = "${config.links.map(::host).distinct().joinToString()} · remove them in Settings > Aerials", onClick = {},
        )
        MenuRow(
            Symbols.Shield, "Nothing else", value = "No account, no ads and no analytics. Signing in to Plex goes through plex.tv, and every server above sees your IP address",
            onClick = {},
        )
    }
}
