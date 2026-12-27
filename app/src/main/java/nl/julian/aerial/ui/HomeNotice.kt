package nl.julian.aerial.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import nl.julian.aerial.ui.Text
import nl.julian.aerial.theme.SectionPanel
import nl.julian.aerial.ui.menus.DialogButton
import nl.julian.aerial.ui.widgets.startSafely
import nl.julian.aerial.ui.menus.qrBitmap
import nl.julian.aerial.data.Crash
import nl.julian.aerial.data.CrashLog
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow

/** True when the Home button opens Aerial (no other launcher is the default). */
fun isDefaultHome(context: Context): Boolean {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName == context.packageName
}

/**
 * Shown above the dock when Home no longer opens Aerial: firmware updates
 * and reboots often hand it back to the stock launcher.
 */
@Composable
fun HomeNotice(onHide: () -> Unit, onFix: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    SectionPanel(modifier, title = "Aerial isn't your Home app any more") {
        Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "The Home button opens another launcher, often after a system update. Choose Aerial in the settings. " +
                    "If the TV doesn't offer it, switch the stock launcher off from a computer:",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
            Text(
                "adb shell pm disable-user --user 0 com.google.android.tvlauncher",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = cs.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DialogButton("Open settings", primary = true) { context.startSafely(Intent(Settings.ACTION_HOME_SETTINGS)) }
                DialogButton("Fix it on this TV", primary = false, onClick = onFix)
                DialogButton("Don't show again", primary = false, onClick = onHide)
            }
        }
    }
}

/** Shown above the dock while the network debugging that "Set up without a computer" needed is still on. */
@Composable
fun DebuggingNotice(onHide: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    SectionPanel(modifier, title = "Network debugging is still on") {
        Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Aerial's setup is done and doesn't need it any more. While it's on, devices on your network can ask to control the TV. Turn it off in Developer options.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DialogButton("Open settings", primary = true) { context.startSafely(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                DialogButton("Don't show again", primary = false, onClick = onHide)
            }
        }
    }
}

/** Shown once above the dock when light mode turned itself on (see SlowLog). */
@Composable
fun LightModeNotice(onOk: () -> Unit, onOff: () -> Unit, modifier: Modifier = Modifier) {
    SectionPanel(modifier, title = "Aerial switched to light mode") {
        Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Aerial kept freezing on this TV. The aerial now plays once you put the remote down, without blur, frosted glass or snow.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DialogButton("Keep it on", primary = true, onClick = onOk)
                DialogButton("Turn it off", primary = false, onClick = onOff)
            }
        }
    }
}

/** Shown above the dock while Aerial runs uncompiled, a day or more after an update. */
@Composable
fun UncompiledNotice(onHide: () -> Unit, onFix: () -> Unit, modifier: Modifier = Modifier) {
    SectionPanel(modifier, title = "Aerial is slower than it should be") {
        Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "The TV hasn't compiled the last update, so everything takes longer. Aerial can have it done on this TV.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DialogButton("Fix it on this TV", primary = true, onClick = onFix)
                DialogButton("Don't show again", primary = false, onClick = onHide)
            }
        }
    }
}

/**
 * Shown above the dock after Aerial crashed: what the report says, and a
 * code that opens it as a GitHub issue on a phone. Nothing is sent from the TV.
 */
@Composable
fun CrashNotice(crash: Crash, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val url = remember(crash) { CrashLog.issueUrl(crash) }
    val qr = remember(url) { qrBitmap(url, 480).asImageBitmap() }
    SectionPanel(modifier, title = "Aerial stopped unexpectedly last time") {
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Image(
                qr, contentDescription = tr("QR code for the report"),
                modifier = Modifier.size(180.dp).background(Color.White, RoundedCornerShape(16.dp)).padding(12.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Scan the code with your phone to report it on GitHub, so it can be fixed. Nothing is sent from the TV. The report says:",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
                Text(
                    "Aerial ${crash.version}, Android ${crash.android}, ${crash.device}\n" + CrashLog.summary(crash, 0),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = cs.onSurface,
                    maxLines = 7, overflow = TextOverflow.Ellipsis,
                )
                DialogButton("Done", primary = true, onClick = onDismiss)
            }
        }
    }
}
