package nl.julian.aerial.ui

import nl.julian.aerial.theme.TILE_GAP
import nl.julian.aerial.theme.APP_ROW_GAP
import nl.julian.aerial.theme.SECTION_GAP
import nl.julian.aerial.theme.SCREEN_MARGIN
import nl.julian.aerial.theme.Section
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import nl.julian.aerial.data.SelfAdb
import nl.julian.aerial.data.forGuests
import nl.julian.aerial.data.pinWaitMinutes
import nl.julian.aerial.data.wrongPin
import nl.julian.aerial.data.quickTiles
import nl.julian.aerial.data.toggleGuestMode
import nl.julian.aerial.ui.menus.SetupWizard
import nl.julian.aerial.ui.menus.SelfAdbPanel
import nl.julian.aerial.data.ShelfRepository
import nl.julian.aerial.data.WatchNextRepository
import nl.julian.aerial.ui.menus.SearchPanel
import nl.julian.aerial.ui.menus.ArtworkPanel
import nl.julian.aerial.data.Artwork
import nl.julian.aerial.data.Crash
import nl.julian.aerial.data.CrashLog
import nl.julian.aerial.data.kidsUsedToday
import nl.julian.aerial.data.kidsOutOfTime
import java.time.LocalDate
import nl.julian.aerial.ui.menus.TimesUp
import nl.julian.aerial.data.kidsAllowedAt
import nl.julian.aerial.data.HomeApps
import androidx.compose.ui.graphics.asImageBitmap
import nl.julian.aerial.data.IconPacks
import nl.julian.aerial.theme.LocalRoundness
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalTime
import nl.julian.aerial.data.QuickTileKind
import nl.julian.aerial.ui.menus.entry
import nl.julian.aerial.ui.menus.FolderPanel
import nl.julian.aerial.ui.menus.FolderChooser
import nl.julian.aerial.ui.menus.FOLDER_PREFIX
import nl.julian.aerial.data.THEME_COLORS
import nl.julian.aerial.data.Folder
import nl.julian.aerial.ui.menus.RenameDialog
import nl.julian.aerial.data.sectionsAt
import nl.julian.aerial.data.HomeSection
import nl.julian.aerial.theme.LocalPanelAlpha
import nl.julian.aerial.data.ThemeSource
import nl.julian.aerial.data.ClockFace
import nl.julian.aerial.theme.LocalReveal
import kotlinx.coroutines.delay
import nl.julian.aerial.data.LaunchAnimation
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Rect
import nl.julian.aerial.data.Glass
import nl.julian.aerial.theme.LocalFrost
import nl.julian.aerial.theme.Frost
import androidx.compose.ui.graphics.ImageBitmap
import nl.julian.aerial.remote.RemoteButtonsService
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.julian.aerial.data.AmbientInfo
import nl.julian.aerial.data.AppEntry
import nl.julian.aerial.data.AppRepository
import nl.julian.aerial.data.COLUMNS
import nl.julian.aerial.data.ClockFormat
import nl.julian.aerial.data.ConfigStore
import nl.julian.aerial.data.LauncherConfig
import nl.julian.aerial.data.InputsRepository
import nl.julian.aerial.data.forLightMode
import nl.julian.aerial.data.isLight
import nl.julian.aerial.data.LightMode
import nl.julian.aerial.data.SlowLog
import nl.julian.aerial.data.NotificationsRepository
import nl.julian.aerial.data.NowPlaying
import nl.julian.aerial.data.NowPlayingRepository
import nl.julian.aerial.data.UpdateCheck
import nl.julian.aerial.data.Weather
import nl.julian.aerial.data.WeatherDetails
import nl.julian.aerial.data.WatchNextItem
import nl.julian.aerial.data.Scenery
import nl.julian.aerial.data.WeatherRepository
import nl.julian.aerial.data.arrange
import nl.julian.aerial.data.moved
import nl.julian.aerial.data.pinned
import nl.julian.aerial.theme.AerialTheme
import nl.julian.aerial.theme.FluidEasing
import nl.julian.aerial.theme.SECTION_TILE_RADIUS
import nl.julian.aerial.theme.reveal
import nl.julian.aerial.ui.menus.AppAction
import nl.julian.aerial.ui.menus.AppMenu
import nl.julian.aerial.ui.menus.ClipPanel
import nl.julian.aerial.ui.menus.InputsPanel
import nl.julian.aerial.ui.menus.WeatherPanel
import nl.julian.aerial.ui.menus.dockEntry
import nl.julian.aerial.ui.menus.dockKey
import nl.julian.aerial.ui.menus.NotificationsPanel
import nl.julian.aerial.ui.menus.SettingsPanel
import nl.julian.aerial.ui.widgets.RailFocus
import nl.julian.aerial.ui.widgets.StatusIcons
import nl.julian.aerial.ui.widgets.WidgetBand
import nl.julian.aerial.ui.widgets.startSafely
import nl.julian.aerial.wallpaper.Aerial
import nl.julian.aerial.wallpaper.AerialBackground
import nl.julian.aerial.wallpaper.LastLook


@Composable
fun HomeScreen(
    homeTick: Int,
    idle: Boolean,
    clipMenuTick: Int,
    inputsTick: Int,
    /** Black screen while sound keeps playing; any key turns the picture back on (MainActivity). */
    pictureOff: Boolean,
    onStartScreensaver: () -> Unit,
    onPictureOff: () -> Unit,
    /** Kids mode: an app a remote shortcut or the start-up setting asked for; [onKidsApp] once it's dealt with. */
    kidsApp: String?,
    onKidsApp: () -> Unit,
    /** Whether the remote hasn't been touched for a moment; a function, so a change only reaches the aerial. */
    atRest: () -> Boolean,
) {
    val context = LocalContext.current
    var rescanTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        AppRepository.packageChanges(context.applicationContext).collect { rescanTick++ }
    }
    val apps by produceState(AppRepository.memoryCache, rescanTick) {
        // Cold start: the grid from the last scan first, then the scan checks it.
        if (value == null) {
            value = AppRepository.saved(context.applicationContext)
            // It asks the package manager about every app: not while the home screen comes in.
            if (value != null) delay(SCAN_DELAY_MS)
        }
        value = withContext(Dispatchers.Default) { AppRepository.scan(context.applicationContext) }
    }
    val store = remember { ConfigStore.get(context) }
    val saved by store.config.collectAsStateWithLifecycle(store.latest)
    val light = remember(saved?.lightMode, saved?.struggles) { saved?.isLight(context) == true }
    val config = remember(saved, light) { if (light) saved?.forLightMode() else saved }
    // "Fully drawn" in Android's log: how long a start takes until there is something to use.
    ReportDrawnWhen { apps != null && config != null }

    val media by remember { NowPlayingRepository.nowPlaying(context.applicationContext) }.collectAsStateWithLifecycle(null)
    val weather by remember(config?.weather, config?.weatherCity, config?.tempUnit) {
        config?.takeIf { it.weather }?.let { WeatherRepository.weather(it.weatherCity, it.tempUnit) } ?: flowOf(null)
    }.collectAsStateWithLifecycle(null)

    var seed by remember { mutableStateOf<Int?>(null) }
    var clip by remember { mutableStateOf<Aerial?>(null) }
    val themeSeed = if (config?.themeSource == ThemeSource.Fixed) config?.themeColor else seed ?: LastLook.seed
    val frost = remember { Frost() }
    val frostScope = rememberCoroutineScope()
    val haze = rememberScrollState().let { remember { HazeState(it) } }
    // The staggered entrance plays on cold start and when waking from the
    // screensaver, not on every Home press.
    var revealTick by remember { mutableIntStateOf(0) }
    var wasIdle by remember { mutableStateOf(false) }
    LaunchedEffect(idle) {
        if (wasIdle && !idle) revealTick++
        wasIdle = idle
    }
    // Idle: everything but the aerial fades away (slowly out, quickly back).
    val uiAlpha by animateFloatAsState(
        if (idle) 0f else 1f,
        tween(if (idle) 1600 else 500, easing = FluidEasing),
        label = "ui",
    )
    Box(Modifier.fillMaxSize()) {
        // Wait for the saved settings, or the first clip ignores the chosen scenery.
        config?.let { cfg ->
        AerialBackground(
            config = remember(cfg) { cfg.forGuests() },
            sun = weather?.sun.orEmpty(),
            onSeed = { seed = it },
            onClip = { clip = it },
            onFrame = { frostScope.launch { frost.show(it) } },
            sharp = idle,
            light = light,
            atRest = { idle || atRest() },
            mayDownload = idle || cfg.idleMinutes <= 0,
        )
        } ?: AmbientBackdrop()
        config?.let { Seasonal(it) }
        AerialTheme(themeSeed, (config?.textSize ?: 100) / 100f, config?.highContrast == true, config?.themeSource == ThemeSource.Mono, config?.fontWeight ?: 0) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = uiAlpha }) {
                Haze(haze, (config?.panelOpacity ?: 62) / 100f, frost.takeIf { config != null && config?.glass != Glass.Tinted })
                val a = apps
                val c = config
                val stored = saved
                if (a != null && c != null && stored != null) CompositionLocalProvider(LocalFrost provides frost.takeIf { c.glass != Glass.Tinted }, LocalReveal provides c.reveal, LocalPanelAlpha provides c.panelOpacity / 100f, LocalRoundness provides c.roundness / 100f) {
                    HomeContent(a, stored, store, homeTick, revealTick, clipMenuTick, inputsTick, { clip }, media, weather, onStartScreensaver, onPictureOff, kidsApp, onKidsApp, haze)
                }
            }
        }
        AerialTheme(themeSeed, (config?.textSize ?: 100) / 100f, config?.highContrast == true, config?.themeSource == ThemeSource.Mono, config?.fontWeight ?: 0) {
            Ambient(
                clip = clip,
                weather = weather,
                media = media,
                clockFormat = config?.clockFormat ?: ClockFormat.System,
                visible = idle,
                info = config?.ambientInfo ?: AmbientInfo.All,
                showPlaces = config?.showPlaces == true,
                shiftText = config?.shiftText == true,
                face = config?.ambientClockFace ?: ClockFace.Standard,
            )
        }
        config?.let { NightDim(it, weather?.sun.orEmpty()) }
        config?.homeAssistant?.let { DoorbellWatcher(it) }
        if (pictureOff) Box(Modifier.fillMaxSize().background(Color.Black))
    }
}

private const val UPDATE_CHECK_AFTER_MS = 10_000L

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeContent(
    apps: List<AppEntry>,
    /** As saved, for Settings; the home screen itself shows [forGuests]. */
    stored: LauncherConfig,
    store: ConfigStore,
    homeTick: Int,
    revealTick: Int,
    /** Bumped when OK is held during the screensaver: open the panel for the clip on screen. */
    clipMenuTick: Int,
    /** Bumped when the remote's Input button opens the inputs panel. */
    inputsTick: Int,
    /** Read only where it's needed: a new clip doesn't recompose the home screen. */
    clip: () -> Aerial?,
    media: NowPlaying?,
    weather: Weather?,
    onStartScreensaver: () -> Unit,
    onPictureOff: () -> Unit,
    kidsApp: String?,
    onKidsApp: () -> Unit,
    haze: HazeState,
) {
    val config = remember(stored) { stored.forGuests() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = haze.scroll
    val dockFocus = remember { FocusRequester() }
    val inputModes = LocalInputModeManager.current
    // One requester per app, so focus can follow a tile while it's being moved.
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requester(pkg: String) = requesters.getOrPut(pkg) { FocusRequester() }

    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    var moving by remember { mutableStateOf<String?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var inputsOpen by remember { mutableStateOf(false) }
    var notificationsOpen by remember { mutableStateOf(false) }
    var clipOpen by remember { mutableStateOf(false) }
    var weatherOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var selfAdbOpen by remember { mutableStateOf(false) }
    /** The dock app the Top Shelf shows: the one focused last in the dock. */
    var shelfPkg by remember { mutableStateOf<String?>(null) }
    // Re-checked each time the home screen comes back: access is often granted in a dialog over it.
    var listingsAccess by remember { mutableStateOf(WatchNextRepository.hasAccess(context)) }
    LifecycleResumeEffect(Unit) {
        listingsAccess = WatchNextRepository.hasAccess(context)
        onPauseOrDispose { }
    }
    val shelf by remember(config.topShelf, listingsAccess) {
        if (config.topShelf && listingsAccess) ShelfRepository.programs(context.applicationContext) else emptyFlow()
    }.collectAsStateWithLifecycle(emptyMap())
    LaunchedEffect(clipMenuTick) { if (clipMenuTick > 0 && clip() != null) clipOpen = true }
    val railFocus = remember { RailFocus() }
    /** Where focus goes back to when the open panel closes. */
    var returnFocus by remember { mutableStateOf<FocusRequester?>(null) }
    LaunchedEffect(settingsOpen, inputsOpen, notificationsOpen, clipOpen, weatherOpen) {
        if (!settingsOpen && !inputsOpen && !notificationsOpen && !clipOpen && !weatherOpen) {
            returnFocus?.let {
                withFrameNanos { }
                runCatching { it.requestFocus() }
            }
            returnFocus = null
        }
    }

    val app = context.applicationContext
    val inputs by remember { InputsRepository.inputs(app) }.collectAsStateWithLifecycle(emptyList())
    val allNotifications by NotificationsRepository.items.collectAsStateWithLifecycle()
    val newVersion = remember(config) { UpdateCheck.installed(app)?.let { UpdateCheck.notice(config, it) } }
    val updateAlert = remember(newVersion, config.updateAskedAt) {
        newVersion?.let { NotificationsRepository.update(app, it, config.updateAskedAt) }
    }
    val notifications = remember(allNotifications, updateAlert, config.mutedNotifications, config.guestMode) {
        if (config.guestMode) emptyList()
        else (listOfNotNull(updateAlert) + allNotifications).filter { it.muteKey !in config.mutedNotifications }
    }
    /** Set when the focused tile disappears (hidden/unpinned), so focus lands on the dock, not anywhere. */
    var refocusDock by remember { mutableStateOf(false) }

    // Inputs pinned to the dock join the apps as tiles of their own.
    // The user's own names, and icon-and-name tiles where they turned the banner off.
    val packIcons by produceState(emptyMap<String, ImageBitmap>(), config.iconPack) {
        value = config.iconPack?.let { pack -> IconPacks.load(context, pack).mapValues { it.value.asImageBitmap() } }.orEmpty()
    }
    // Your own artwork wins over the app's banner, and over "icon and name".
    val custom by produceState(emptyMap<String, ImageBitmap>(), config.artwork) {
        value = withContext(Dispatchers.IO) { Artwork.load(context, config.artwork) }
    }
    val named = remember(apps, config.names, config.iconOnly, packIcons, custom) {
        apps.map { a ->
            if (a.pkg !in config.names && a.pkg !in config.iconOnly && a.pkg !in packIcons && a.pkg !in custom) a
            else a.copy(
                label = config.names[a.pkg] ?: a.label,
                banner = custom[a.pkg] ?: if (a.pkg in config.iconOnly) null else a.banner,
                icon = packIcons[a.pkg] ?: a.icon,
            )
        }
    }
    var artworkFor by remember { mutableStateOf<AppEntry?>(null) }
    var renaming by remember { mutableStateOf<AppEntry?>(null) }
    // Checked each time the home screen comes back, e.g. after a system update.
    var isHome by remember { mutableStateOf(true) }
    var resumes by remember { mutableIntStateOf(0) }
    /** Network debugging still on after "Set up without a computer". */
    var debuggingOn by remember { mutableStateOf(false) }
    LaunchedEffect(config.debuggingReminder, resumes) {
        if (config.debuggingReminder) debuggingOn = SelfAdb.debuggingOn()
    }
    /** Android didn't compile this version, and has had a day to do it by itself. */
    var uncompiled by remember { mutableStateOf(false) }
    LaunchedEffect(resumes) {
        uncompiled = withContext(Dispatchers.IO) {
            System.currentTimeMillis() - SlowLog.updatedAt(app) > 24 * 60 * 60_000L && SlowLog.compiled(app) == false
        }
    }
    LaunchedEffect(config.updateCheck, resumes) {
        // Not during the start, when the network is often not up yet either. Offline, the next return tries again.
        delay(UPDATE_CHECK_AFTER_MS)
        if (UpdateCheck.due(config, System.currentTimeMillis())) UpdateCheck.latest(app, config.betaUpdates)?.let { latest ->
            store.update { it.copy(updateAskedAt = System.currentTimeMillis(), updateFound = latest) }
        }
    }
    var awaySince by remember { mutableStateOf(0L) }
    // A crash last time: offer to report it (not in kids mode, it's for whoever looks after the TV).
    var crash by remember { mutableStateOf<Crash?>(null) }
    LaunchedEffect(Unit) { crash = withContext(Dispatchers.IO) { CrashLog.pending(app) } }
    LifecycleResumeEffect(Unit) {
        // A package-manager call, on every return to the home screen: off the main thread.
        resumes++
        scope.launch { isHome = withContext(Dispatchers.IO) { isDefaultHome(context) } }
        // Kids mode: the time away in an app counts toward today's total.
        if (awaySince > 0) {
            val minutes = ((System.currentTimeMillis() - awaySince) / 60_000).toInt()
            awaySince = 0
            if (minutes > 0) scope.launch {
                store.update { it.copy(kidsUsedOn = LocalDate.now().toString(), kidsUsedMinutes = it.kidsUsedToday() + minutes) }
            }
        }
        onPauseOrDispose { }
    }
    // For morning and evening layouts; checked every few minutes.
    val hour by produceState(LocalTime.now().hour) {
        while (true) {
            delay(300_000)
            value = LocalTime.now().hour
        }
    }
    var openFolder by remember { mutableStateOf<String?>(null) }
    // A closed folder hands focus back to its tile, not to wherever the panel leaves it.
    var lastFolder by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(openFolder) {
        val closed = lastFolder
        lastFolder = openFolder
        if (openFolder == null && closed != null) {
            withFrameNanos { }
            runCatching { requester(FOLDER_PREFIX + closed).requestFocus() }
        }
    }
    var folderFor by remember { mutableStateOf<AppEntry?>(null) }
    /** Naming a folder: an existing one (rename), or a new one holding [Pair.second]. */
    var namingFolder by remember { mutableStateOf<Pair<Folder?, String?>?>(null) }
    fun folderOf(pkg: String) = config.folders.firstOrNull { FOLDER_PREFIX + it.id == pkg }
    // Apps in a folder leave All apps and the dock; each folder is a tile of its own.
    val withInputs = remember(named, inputs, config.dock, config.folders) {
        val inFolders = config.folders.flatMap { it.apps }.toSet()
        named.filter { it.pkg !in inFolders } + config.folders.map { it.entry(app) } + inputs.filter { config.dock.orEmpty().contains(it.dockKey) }.map { it.dockEntry(app) }
    }
    // Kids mode: only the allowed apps, in the order they were picked.
    val home = remember(withInputs, config) {
        if (!config.kidsMode) arrange(withInputs, config)
        else {
            val allowed = config.kidsApps.mapNotNull { pkg -> withInputs.firstOrNull { it.pkg == pkg } }
            HomeApps(allowed.take(config.tilesPerRow), allowed.drop(config.tilesPerRow))
        }
    }
    var pinFor by remember { mutableStateOf<(() -> Unit)?>(null) }
    var timesUp by remember { mutableStateOf(false) }
    /** In kids mode the top bar buttons ask for the PIN first. */
    fun guarded(action: () -> Unit) = { if (config.kidsMode) pinFor = action else action() }
    LaunchedEffect(inputsTick) { if (inputsTick > 0) guarded { returnFocus = railFocus.inputs; inputsOpen = true }() }
    val perRow = config.tilesPerRow
    val gridRows = remember(home, perRow) { home.grid.chunked(perRow) }
    fun update(change: (LauncherConfig) -> LauncherConfig) = scope.launch { store.update(change) }
    /** Where each tile is on screen, for the opening animation. Not state: nothing redraws when it changes. */
    val tileBounds = remember { mutableMapOf<String, Rect>() }
    var opening by remember { mutableStateOf<Pair<AppEntry, Rect>?>(null) }
    val launch: (AppEntry) -> Unit = launch@{ app ->
        if (!config.kidsAllowedAt(LocalTime.now().hour) || config.kidsOutOfTime()) {
            timesUp = true
            return@launch
        }
        if (config.kidsMode) awaySince = System.currentTimeMillis()
        if (app.pkg.startsWith(FOLDER_PREFIX)) {
            openFolder = app.pkg.removePrefix(FOLDER_PREFIX)
            return@launch
        }
        val from = tileBounds[app.pkg]
        if (config.launchAnimation != LaunchAnimation.Off && from != null) opening = app to from
        else AppRepository.launchIntent(context, app.pkg)?.let { context.startSafely(it) }
        // What guests open isn't yours.
        if (!config.guestMode) update {
            it.copy(
                launches = it.launches + (app.pkg to (it.launches[app.pkg] ?: 0) + 1),
                recent = (listOf(app.pkg) + it.recent - app.pkg).take(COLUMNS * 2),
            )
        }
    }

    val currentLaunch by rememberUpdatedState(launch)
    val currentHome by rememberUpdatedState(home)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(kidsApp) {
        val pkg = kidsApp ?: return@LaunchedEffect
        // In front first, so the time in the app before this one is counted and saved.
        lifecycle.withResumed { }
        delay(300)
        if (config.kidsMode) (currentHome.dock + currentHome.grid).firstOrNull { it.pkg == pkg }?.let { currentLaunch(it) }
        onKidsApp()
    }

    /** Moves [pkg] within its list; computed from the latest stored config so fast presses don't race. */
    fun move(pkg: String, delta: Int) = update { cfg ->
        val now = arrange(withInputs, cfg)
        val dock = now.dock.map { it.pkg }
        if (pkg in dock) cfg.copy(dock = moved(dock, pkg, delta))
        else cfg.copy(order = moved(now.grid.map { it.pkg }, pkg, delta))
    }

    fun act(app: AppEntry, action: AppAction) {
        menuFor = null
        val pkg = app.pkg
        when (action) {
            AppAction.Open -> launch(app)
            AppAction.Move -> moving = pkg
            AppAction.Pin -> update { cfg -> cfg.copy(dock = pinned(arrange(withInputs, cfg).dock.map { it.pkg }, pkg, cfg.tilesPerRow)) }
            AppAction.Unpin -> {
                refocusDock = true
                update { cfg -> cfg.copy(dock = arrange(withInputs, cfg).dock.map { it.pkg } - pkg) }
            }
            AppAction.Rename -> folderOf(pkg)?.let { namingFolder = it to null } ?: run { renaming = app }
            AppAction.AddToFolder -> folderFor = app
            AppAction.Artwork -> artworkFor = app
            AppAction.Colour -> update { cfg ->
                cfg.copy(folders = cfg.folders.map { f ->
                    if (FOLDER_PREFIX + f.id != pkg) f
                    else f.copy(color = THEME_COLORS[(THEME_COLORS.indexOfFirst { it.first == f.color } + 1) % THEME_COLORS.size].first)
                })
            }
            AppAction.DeleteFolder -> {
                refocusDock = true
                update { cfg -> cfg.copy(folders = cfg.folders.filter { FOLDER_PREFIX + it.id != pkg }, dock = cfg.dock?.minus(pkg)) }
            }
            AppAction.Look -> update {
                it.copy(iconOnly = if (pkg in it.iconOnly) it.iconOnly - pkg else it.iconOnly + pkg)
            }
            AppAction.Hide -> {
                refocusDock = true
                update { cfg -> cfg.copy(hidden = cfg.hidden + pkg, dock = cfg.dock?.minus(pkg)) }
            }
            AppAction.Info -> context.startSafely(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
            )
            AppAction.Uninstall -> context.startSafely(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
        }
    }

    // First show and every Home press: back to the top, focus on the dock.
    LaunchedEffect(homeTick) {
        moving = null
        listState.scrollTo(0)
        // Wait one frame so the dock's tiles are laid out and focusable.
        withFrameNanos { }
        // A TV is never in touch mode, but the window can start out in it,
        // which makes clickable tiles unfocusable until the first key press.
        inputModes.requestInputMode(InputMode.Keyboard)
        runCatching { dockFocus.requestFocus() }
    }
    // When the setup wizard closes, focus goes to the dock as on Home, not to
    // whatever the overlay leaves it on (the weather tile, for one).
    var wizardShown by remember { mutableStateOf(false) }
    LaunchedEffect(config.setupDone) {
        if (!config.setupDone) wizardShown = true
        else if (wizardShown) {
            wizardShown = false
            withFrameNanos { }
            runCatching { dockFocus.requestFocus() }
        }
    }
    // A moved tile may land in another row (a new composable): keep focus on it.
    LaunchedEffect(home) {
        if (refocusDock) {
            refocusDock = false
            withFrameNanos { }
            runCatching { dockFocus.requestFocus() }
            listState.animateScrollTo(0)
        }
        val pkg = moving ?: return@LaunchedEffect
        withFrameNanos { }
        runCatching { requester(pkg).requestFocus() }
    }

    val tile: @Composable (AppEntry, Modifier, Boolean) -> Unit = { app, modifier, inDock ->
        val isMoving = moving == app.pkg
        AppTile(
            app,
            radius = SECTION_TILE_RADIUS,
            onLaunch = { launch(app) },
            tinted = config.tintedTiles,
            onLongPress = { if (!config.kidsMode) menuFor = app },
            moving = isMoving,
            depth = config.tileDepth.degrees,
            focusColor = config.focusColor,
            nameOnFocus = true,
            modifier = modifier
                .onGloballyPositioned { tileBounds[app.pkg] = it.boundsInRoot() }
                .then(if (inDock) Modifier.onFocusChanged { if (it.isFocused && config.topShelf) shelfPkg = app.pkg } else Modifier)
                .focusRequester(requester(app.pkg))
                .then(if (isMoving) Modifier.moveKeys(inDock, perRow, onMove = { move(app.pkg, it) }, onDone = { moving = null }) else Modifier),
        )
    }

    // Compose's TV default pivots the focused row to ~30% from the top, which
    // pushes the widget band off-screen as soon as the dock is focused.
    // Only scroll when the focused item (plus its name) would be cut off.
    val minimalScroll = rememberMinimalScroll(margin = 44.dp)
    val scrollTopOnFocus = Modifier.onFocusChanged {
        if (it.hasFocus && listState.value > 0) {
            scope.launch { listState.animateScrollTo(0) }
        }
    }
    // A plain scrolling column, not a lazy one: a lazy list throws away the
    // All apps grid whenever it scrolls out of view and rebuilds every tile
    // (and replays its entrance) on the way back down. The home screen is
    // short enough to keep composed.
    CompositionLocalProvider(LocalBringIntoViewSpec provides minimalScroll) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(listState)
            .padding(start = SCREEN_MARGIN, end = SCREEN_MARGIN, top = 27.dp, bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
    ) {
        // The bar and the dock sit at the very top. When focus moves into
        // either, scroll all the way up so the bar and the open aerial gap
        // above the dock are in view, not just the focused tile.
        key("widgets") {
            WidgetBand(
                clockFormat = config.clockFormat,
                clockFace = config.clockFace,
                media = media,
                clip = clip,
                weather = weather,
                showWeather = config.barShowsWeather,
                showAerial = config.barShowsAerial,
                showMusic = config.barShowsMusic,
                compactButtons = config.compactButtons,
                notificationCount = notifications.size,
                onOpenInputs = guarded { returnFocus = railFocus.inputs; inputsOpen = true },
                onOpenNotifications = guarded { returnFocus = railFocus.notifications; notificationsOpen = true },
                onOpenSettings = guarded { returnFocus = railFocus.settings; settingsOpen = true },
                modifier = Modifier.reveal(0, revealTick).then(scrollTopOnFocus),
                onSearch = if (config.barShowsSearch) guarded { searchOpen = true } else null,
                status = StatusIcons(config.statusNetwork, config.statusBluetooth, config.statusStorage, config.statusVpn, config.statusSpeed),
                onWeather = if (config.weatherDetails != WeatherDetails.Off) { { returnFocus = railFocus.weather; weatherOpen = true } } else null,
                railFocus = railFocus,
            )
        }
        // The sections sit straight on the aerial, on the dark of the [Haze].
        // Open space above the dock keeps the aerial the main thing on screen.
        crash?.takeIf { !config.kidsMode }?.let { c ->
            key("crash") {
                CrashNotice(c, onDismiss = { crash = null; scope.launch(Dispatchers.IO) { CrashLog.clear(app) } })
            }
        }
        if (config.homeWarning && !isHome) key("not-home") {
            HomeNotice(onHide = { update { it.copy(homeWarning = false) } }, onFix = guarded { selfAdbOpen = true })
        }
        if (config.debuggingReminder && debuggingOn && !config.kidsMode) key("debugging") {
            DebuggingNotice(onHide = { update { it.copy(debuggingReminder = false) } })
        }
        // Before a notice goes, or focus lands anywhere.
        fun toDock() { runCatching { dockFocus.requestFocus() } }
        if (config.strugglesNotice && !config.kidsMode) key("struggles") {
            LightModeNotice(
                onOk = { toDock(); update { it.copy(strugglesNotice = false) } },
                onOff = { toDock(); update { it.copy(strugglesNotice = false, struggles = false, lightMode = LightMode.Off) } },
            )
        }
        val version = remember { UpdateCheck.installed(app) }
        if (uncompiled && config.uncompiledHidden != version && !config.kidsMode) key("uncompiled") {
            UncompiledNotice(onHide = { toDock(); update { it.copy(uncompiledHidden = version) } }, onFix = guarded { selfAdbOpen = true })
        }
        val shown = if (config.kidsMode) listOf(HomeSection.Dock, HomeSection.Apps) else config.sectionsAt(hour)
        // Keyed, so a section coming or going above the focused one doesn't rebuild it and lose focus.
        shown.forEachIndexed { index, section -> key(section) { when (section) {
        HomeSection.Dock -> key("dock") {
            if (config.topShelf && !config.kidsMode) DockShelf(
                home.dock, { shelfPkg }, { shelf }, haze, atTop = index == 0,
                Modifier.then(scrollTopOnFocus).reveal(index + 1, revealTick),
            )
            Section(Modifier.then(scrollTopOnFocus).reveal(index + 1, revealTick)) {
                TileRow(home.dock, perRow, firstFocus = dockFocus, wrap = moving == null) { app, m -> tile(app, m, true) }
            }
        }
        HomeSection.WatchNext -> key("watch-next") {
            WatchNextRow(
                radius = SECTION_TILE_RADIUS, modifier = Modifier.reveal(index + 1, revealTick),
                hiddenApps = config.watchNextHidden,
                onHideApp = { pkg -> update { it.copy(watchNextHidden = it.watchNextHidden + pkg) } },
            )
        }
        HomeSection.Jellyfin -> config.jellyfin?.let { login ->
            key("jellyfin") {
                JellyfinRow(login, SECTION_TILE_RADIUS, Modifier.reveal(index + 1, revealTick))
            }
        }
        HomeSection.Plex -> config.plex?.let { login ->
            key("plex") { PlexRow(login, SECTION_TILE_RADIUS, Modifier.reveal(index + 1, revealTick)) }
        }
        HomeSection.LiveTv -> if (config.liveTv) key("live-tv") {
            LiveTvRow(SECTION_TILE_RADIUS, Modifier.reveal(index + 1, revealTick))
        }
        HomeSection.Home -> config.homeAssistant?.let { ha ->
            key("home-assistant") { HomeAssistantRow(ha, Modifier.reveal(index + 1, revealTick)) }
        }
        HomeSection.Recent -> {
            val byPkg = withInputs.associateBy { it.pkg }
            val recent = config.recent.filter { pkg -> home.dock.none { it.pkg == pkg } && pkg !in config.hidden }
                .mapNotNull { byPkg[it] }.take(perRow)
            if (recent.isNotEmpty()) key("recent") {
                Section(Modifier.reveal(index + 1, revealTick), title = "Recent") {
                    TileRow(recent, perRow) { app, m ->
                        AppTile(
                            app, radius = SECTION_TILE_RADIUS, onLaunch = { launch(app) }, tinted = config.tintedTiles,
                            onLongPress = { if (!config.kidsMode) menuFor = app }, moving = false,
                            depth = config.tileDepth.degrees, focusColor = config.focusColor, nameOnFocus = true,
                            modifier = m.onGloballyPositioned { tileBounds[app.pkg] = it.boundsInRoot() },
                        )
                    }
                }
            }
        }
        HomeSection.Apps -> if (gridRows.isNotEmpty()) {
            key("apps") {
                Section(Modifier.reveal(index + 1, revealTick), title = "All apps") {
                    Column(verticalArrangement = Arrangement.spacedBy(APP_ROW_GAP)) {
                        gridRows.forEach { row -> TileRow(row, perRow, restoreFocus = false, wrap = moving == null) { app, m -> tile(app, m, false) } }
                    }
                }
            }
        }
        HomeSection.Quick -> key("quick") {
            QuickSettings(
                scenery = config.scenery,
                onCycleScenery = {
                    update {
                        val all = Scenery.entries
                        it.copy(scenery = all[(all.indexOf(it.scenery) + 1) % all.size])
                    }
                },
                onStartScreensaver = onStartScreensaver,
                sleepAt = config.sleepAt,
                onCycleSleep = {
                    if (!RemoteButtonsService.isEnabled(context)) {
                        context.startSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    } else update {
                        val left = ((it.sleepAt - System.currentTimeMillis()) / 60_000).coerceAtLeast(0)
                        val next = SLEEP_STEPS.firstOrNull { m -> m > left + 1 } ?: 0
                        it.copy(sleepAt = if (next == 0) 0 else System.currentTimeMillis() + next * 60_000L)
                    }
                },
                onPictureOff = onPictureOff,
                guestMode = config.guestMode,
                onToggleGuest = { update { it.toggleGuestMode() } },
                tiles = config.quickTiles,
                modifier = Modifier.reveal(index + 1, revealTick),
            )
        }
        } } }
    }

    }

    menuFor?.let { app ->
        AppMenu(
            app = app,
            inDock = home.dock.any { it.pkg == app.pkg },
            onAction = { act(app, it) },
            onDismiss = { menuFor = null },
            folder = app.pkg.startsWith(FOLDER_PREFIX),
            iconOnly = when {
                app.pkg in config.iconOnly -> true
                apps.firstOrNull { it.pkg == app.pkg }?.banner != null -> false
                else -> null
            },
        )
    }
    openFolder?.let { id ->
        config.folders.firstOrNull { it.id == id }?.let { folder ->
            val byPkg = named.associateBy { it.pkg }
            FolderPanel(
                folder, folder.apps.mapNotNull { byPkg[it] }, config.tintedTiles,
                onLaunch = { openFolder = null; launch(it) },
                onRemove = { a -> update { cfg -> cfg.copy(folders = cfg.folders.map { f -> if (f.id == id) f.copy(apps = f.apps - a.pkg) else f }) } },
                onDismiss = { openFolder = null },
            )
        } ?: run { openFolder = null }
    }
    folderFor?.let { a ->
        FolderChooser(
            config.folders,
            onPick = { f ->
                folderFor = null
                if (f == null) namingFolder = null to a.pkg
                else update { cfg ->
                    cfg.copy(
                        folders = cfg.folders.map { if (it.id == f.id) it.copy(apps = (it.apps + a.pkg).distinct()) else it },
                        dock = cfg.dock?.minus(a.pkg),
                    )
                }
                refocusDock = true
            },
            onDismiss = { folderFor = null },
        )
    }
    namingFolder?.let { (existing, pkg) ->
        RenameDialog(
            title = if (existing != null) "Rename folder" else "New folder", current = existing?.name ?: "", resetLabel = null,
            onSave = { name ->
                namingFolder = null
                if (name.isNotEmpty()) update { cfg ->
                    if (existing != null) cfg.copy(folders = cfg.folders.map { if (it.id == existing.id) it.copy(name = name) else it })
                    else cfg.copy(
                        folders = cfg.folders + Folder(System.currentTimeMillis().toString(), name, apps = listOfNotNull(pkg)),
                        dock = pkg?.let { p -> cfg.dock?.minus(p) } ?: cfg.dock,
                    )
                }
            },
            onDismiss = { namingFolder = null },
        )
    }
    pinFor?.let { action ->
        var wrong by remember { mutableStateOf(false) }
        var wait by remember { mutableIntStateOf(config.pinWaitMinutes(System.currentTimeMillis())) }
        RenameDialog(
            "Enter the PIN", current = "", resetLabel = null, password = true,
            note = when {
                wait > 0 -> "Too many wrong PINs. Try again in $wait min"
                wrong -> "That's not the PIN"
                else -> "Kids mode is on"
            },
            onSave = { pin ->
                val now = System.currentTimeMillis()
                wait = config.pinWaitMinutes(now)
                when {
                    wait > 0 -> Unit
                    pin == config.kidsPin -> {
                        update { it.copy(kidsWrongPins = 0) }
                        pinFor = null
                        action()
                    }
                    else -> {
                        wrong = true
                        wait = config.wrongPin(now).pinWaitMinutes(now)
                        update { it.wrongPin(now) }
                    }
                }
            },
            onDismiss = { pinFor = null },
        )
    }
    if (timesUp) TimesUp(
        if (config.kidsOutOfTime()) "Today's ${config.kidsDailyMinutes} minutes are used up. See you tomorrow."
        else "Apps can be opened again from %02d:00.".format(config.kidsHours.from),
        onDismiss = { timesUp = false },
    )
    artworkFor?.let { a -> ArtworkPanel(a, config, { change -> update(change) }, onDismiss = { artworkFor = null }) }
    renaming?.let { app ->
        val original = apps.firstOrNull { it.pkg == app.pkg }?.label ?: app.label
        RenameDialog(
            title = "Rename $original", current = config.names[app.pkg] ?: original, resetLabel = "Original name",
            onSave = { name ->
                update { it.copy(names = if (name.isEmpty() || name == original) it.names - app.pkg else it.names + (app.pkg to name)) }
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }
    if (settingsOpen) SettingsPanel(stored, onDismiss = { settingsOpen = false })
    // Kids mode keeps the setup out of reach; it's for whoever set the TV up.
    if (!config.setupDone && !config.kidsMode) SetupWizard(stored, { change -> update(change) }, onDone = { update { it.copy(setupDone = true) } })
    // From the "not your Home app" notice: switching off the stock home screen is what fixes that.
    if (selfAdbOpen) SelfAdbPanel(onDismiss = { selfAdbOpen = false }, switchOffStock = true)
    if (searchOpen) SearchPanel(
        // In kids mode, only what the home screen shows them.
        apps = if (config.kidsMode) home.dock + home.grid else named.filter { a -> config.folders.none { a.pkg in it.apps } } + config.folders.map { it.entry(app) },
        inputs = if (config.kidsMode) emptyList() else inputs,
        liveTv = config.liveTv && !config.kidsMode,
        watching = !config.guestMode && !config.kidsMode,
        onApp = { launch(it) },
        onDismiss = { searchOpen = false },
    )
    if (weatherOpen) weather?.let { WeatherPanel(it, config.weatherDetails, onDismiss = { weatherOpen = false }) }
    if (clipOpen) clip()?.let { shown ->
        ClipPanel(
            shown,
            favourite = shown.uri in config.favourites,
            onFavourite = {
                update { it.copy(favourites = if (shown.uri in it.favourites) it.favourites - shown.uri else it.favourites + shown.uri) }
                clipOpen = false
            },
            onSkip = {
                update { it.copy(skipped = it.skipped + shown.uri, favourites = it.favourites - shown.uri) }
                clipOpen = false
            },
            onDismiss = { clipOpen = false },
        )
    }
    opening?.let { (app, from) ->
        LaunchZoom(app, from, config.launchAnimation.ms) {
            AppRepository.launchIntent(context, app.pkg)?.let { context.startSafely(it) }
            scope.launch {
                // Keep covering the home screen until the app is in front.
                delay(800)
                opening = null
            }
        }
    }
    if (inputsOpen) InputsPanel(
        inputs,
        docked = home.dock.map { it.pkg }.toSet(),
        onTogglePin = { input ->
            update { cfg ->
                val dock = arrange(withInputs, cfg).dock.map { it.pkg }
                cfg.copy(dock = if (input.dockKey in dock) dock - input.dockKey else pinned(dock, input.dockKey, cfg.tilesPerRow))
            }
        },
        onDismiss = { inputsOpen = false },
    )
    if (notificationsOpen) {
        NotificationsPanel(
            notifications,
            hasAccess = remember { NowPlayingRepository.hasAccess(context) },
            guest = config.guestMode,
            muted = config.mutedNotifications,
            // Aerial's own alert isn't a notification of Android's: it opens Settings, and is remembered as dismissed.
            onOpen = { n -> if (n.key == NotificationsRepository.UPDATE_KEY) settingsOpen = true else NotificationsRepository.open(context, n) },
            onClear = { n ->
                if (n.key == NotificationsRepository.UPDATE_KEY) update { it.copy(updateDismissed = it.updateFound) }
                else NotificationsRepository.dismiss(n)
            },
            onClearAll = {
                NotificationsRepository.dismissAll()
                if (updateAlert != null) update { it.copy(updateDismissed = it.updateFound) }
            },
            onMute = { n ->
                val name = listOfNotNull(n.app, n.channel).joinToString(" · ")
                update { it.copy(mutedNotifications = it.mutedNotifications + (n.muteKey to name)) }
            },
            onUnmute = { key -> update { it.copy(mutedNotifications = it.mutedNotifications - key) } },
            onDismiss = { notificationsOpen = false },
        )
    }
}

/**
 * The Top Shelf for the app focused last in the dock. On its own, so a step
 * along the dock recomposes the shelf and not the whole home screen.
 */
@Composable
private fun DockShelf(
    dock: List<AppEntry>, focused: () -> String?, programs: () -> Map<String, List<WatchNextItem>>,
    haze: HazeState, atTop: Boolean, modifier: Modifier,
) {
    val app = dock.firstOrNull { it.pkg == focused() } ?: dock.firstOrNull() ?: return
    val picks = programs()[app.pkg].orEmpty()
    var height by remember { mutableIntStateOf(0) }
    // Only with the shelf at the top is there open aerial to leave clear.
    val open = if (picks.isEmpty() && atTop) height else 0
    SideEffect { haze.emptyShelf = open }
    DisposableEffect(Unit) { onDispose { haze.emptyShelf = 0 } }
    TopShelf(app.label, picks, SECTION_TILE_RADIUS, modifier.onSizeChanged { height = it.height })
}

/** Scrolls only as far as needed to show the focused item with [margin] around it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberMinimalScroll(margin: Dp): BringIntoViewSpec {
    val px = with(LocalDensity.current) { margin.toPx() }
    return remember(px) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val start = offset - px
                val end = offset + size + px
                return when {
                    start >= 0f && end <= containerSize -> 0f
                    start < 0f || size + 2 * px > containerSize -> start
                    else -> end - containerSize
                }
            }
        }
    }
}

/**
 * While a tile is being moved the D-pad moves it instead of focus: left/right
 * by one, up/down by a row (grid only). OK or Back drops it.
 */
private fun Modifier.moveKeys(inDock: Boolean, columns: Int, onMove: (Int) -> Unit, onDone: () -> Unit) =
    onPreviewKeyEvent { e ->
        val delta = when (e.key) {
            Key.DirectionLeft -> -1
            Key.DirectionRight -> 1
            Key.DirectionUp -> if (inDock) 0 else -columns
            Key.DirectionDown -> if (inDock) 0 else columns
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Back -> {
                if (e.type == KeyEventType.KeyDown) onDone()
                return@onPreviewKeyEvent true
            }
            else -> return@onPreviewKeyEvent false
        }
        if (e.type == KeyEventType.KeyDown && delta != 0) onMove(delta)
        true
    }

@Composable
private fun TileRow(
    apps: List<AppEntry>,
    columns: Int,
    modifier: Modifier = Modifier,
    firstFocus: FocusRequester? = null,
    /** Right on the last tile jumps back to the first, Left on the first to the last. */
    wrap: Boolean = true,
    /**
     * Re-entering the row returns to the tile focused last. Right for the
     * dock (coming back from the top bar), wrong between rows of a grid:
     * there Down must go straight down, not back to an earlier column.
     */
    restoreFocus: Boolean = true,
    tile: @Composable (AppEntry, Modifier) -> Unit,
) {
    val first = firstFocus ?: remember { FocusRequester() }
    val last = remember { FocusRequester() }
    Row(
        modifier.fillMaxWidth().then(if (restoreFocus) Modifier.focusRestorer() else Modifier).focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
    ) {
        apps.forEachIndexed { i, app ->
            // Keyed by package so a moved tile keeps its composable (and focus).
            key(app.pkg) {
                tile(app, Modifier.wrapFocus(i, apps.size, first, last, enabled = wrap).weight(1f))
            }
        }
        repeat(columns - apps.size) { EmptyTileSlot(Modifier.weight(1f)) }
    }
}

/** After a cold start with a saved app list, how long the check for changed apps waits. */
private const val SCAN_DELAY_MS = 3_000L

/** Sleep timer steps, in minutes. */
private val SLEEP_STEPS = listOf(30, 60, 90)
