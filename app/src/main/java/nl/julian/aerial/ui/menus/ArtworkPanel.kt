package nl.julian.aerial.ui.menus

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.julian.aerial.data.AppEntry
import nl.julian.aerial.data.Artwork
import nl.julian.aerial.data.LauncherConfig
import nl.julian.aerial.theme.Symbols
import nl.julian.aerial.wallpaper.LocalMedia

/**
 * Your own artwork for [app]: from a link (the one way that works on every
 * TV), a photo on a USB stick or SD card, or a file where the TV has a picker.
 */
@Composable
fun ArtworkPanel(
    app: AppEntry,
    config: LauncherConfig,
    update: ((LauncherConfig) -> LauncherConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    var note by remember { mutableStateOf<String?>(null) }
    var linkDialog by remember { mutableStateOf(false) }
    var showUsb by remember { mutableStateOf(false) }
    var mediaAccess by remember { mutableStateOf(LocalMedia.hasAccess(context)) }
    val askMedia = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        mediaAccess = it.values.all { granted -> granted }
        showUsb = mediaAccess
    }
    val photos by produceState(emptyList<Pair<String, Uri>>(), showUsb, mediaAccess) {
        if (showUsb && mediaAccess) value = withContext(Dispatchers.IO) {
            LocalMedia.load(context).filter { it.photo }.map { it.title to Uri.parse(it.uri) }
        }
    }

    fun done() {
        update { it.copy(artwork = it.artwork + app.pkg) }
        onDismiss()
    }
    fun use(uri: Uri) = scope.launch {
        if (Artwork.save(context, app.pkg, uri)) done() else note = "That file isn't an image this TV can read"
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) use(uri) }

    SettingsPage("Artwork for ${app.label}", onDismiss, initialFocus = first) {
        // The reason in the second line, which wraps; a title is one line.
        note?.let { MenuRow(Symbols.Info, "That didn't work", value = it, onClick = { note = null }) }
        MenuRow(Symbols.Language, "From a link", value = "The address of an image on the web", focusRequester = first, onClick = { linkDialog = true })
        MenuRow(
            Symbols.Disc, "From a USB stick or SD card",
            value = if (mediaAccess) "Photos on removable storage" else "Select to allow access",
            onClick = { if (mediaAccess) showUsb = !showUsb else askMedia.launch(LocalMedia.permissions) },
        )
        if (showUsb) {
            if (photos.isEmpty()) MenuRow(Symbols.Info, "No photos found", value = "Plug in a USB stick or SD card with images", onClick = { showUsb = false })
            photos.forEach { (name, uri) -> MenuRow(Symbols.Photos, name, onClick = { use(uri) }) }
        }
        MenuRow(Symbols.Storage, "Choose a file", value = "Where this TV has a file picker", onClick = {
            if (runCatching { pickFile.launch(arrayOf("image/*")) }.isFailure) note = "This TV has no file picker. Use a link or a USB stick."
        })
        if (app.pkg in config.artwork) MenuRow(Symbols.Delete, "Original artwork", onClick = {
            Artwork.remove(context, app.pkg)
            update { it.copy(artwork = it.artwork - app.pkg) }
            onDismiss()
        })
    }
    if (linkDialog) RenameDialog(
        "Link to an image", current = "https://", resetLabel = null,
        note = "A PNG or JPG; a wide image fills the tile, a logo sits in the middle. Typing it with the Google TV app on your phone is easiest.",
        onSave = { url ->
            linkDialog = false
            if (url.startsWith("http")) scope.launch {
                Artwork.save(context, app.pkg, url).onSuccess { done() }.onFailure { note = "Couldn't use that link: ${it.message}" }
            }
        },
        onDismiss = { linkDialog = false },
    )
}
