package nl.julian.aerial.dream

import nl.julian.aerial.ui.Translations
import nl.julian.aerial.data.ThemeSource
import nl.julian.aerial.ui.Seasonal
import android.service.dreams.DreamService
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.flow.flowOf
import nl.julian.aerial.data.forGuests
import nl.julian.aerial.data.forLightMode
import nl.julian.aerial.data.isLight
import nl.julian.aerial.data.ConfigStore
import nl.julian.aerial.data.NowPlayingRepository
import nl.julian.aerial.data.PictureBlur
import nl.julian.aerial.data.WeatherRepository
import nl.julian.aerial.theme.AerialTheme
import nl.julian.aerial.ui.Ambient
import nl.julian.aerial.ui.NightDim
import nl.julian.aerial.wallpaper.Aerial
import nl.julian.aerial.wallpaper.AerialBackground
import nl.julian.aerial.wallpaper.LastLook

/**
 * Aerial as the TV's system screensaver, so the aerials also show over
 * other apps. Same clips, settings and overlay as the home screen's own
 * screensaver. Any button wakes the TV (non-interactive dream).
 */
class AerialDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        Translations.loadInBackground(this)
        saved.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        // The video's SurfaceView sits behind the window.
        window.setBackgroundDrawable(null)
        setContentView(ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@AerialDream)
            setViewTreeSavedStateRegistryOwner(this@AerialDream)
            setContent { DreamScreen() }
        })
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onDreamingStopped() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onDreamingStopped()
    }

    override fun onDestroy() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }
}

@Composable
private fun DreamScreen() {
    val context = LocalContext.current.applicationContext
    val config by remember { ConfigStore.get(context).config }.collectAsStateWithLifecycle(null)
    val media by remember { NowPlayingRepository.nowPlaying(context) }.collectAsStateWithLifecycle(null)
    val weather by remember(config?.weather, config?.weatherCity, config?.tempUnit) {
        config?.takeIf { it.weather }?.let { WeatherRepository.weather(it.weatherCity, it.tempUnit) } ?: flowOf(null)
    }.collectAsStateWithLifecycle(null)
    var seed by remember { mutableStateOf<Int?>(null) }
    var clip by remember { mutableStateOf<Aerial?>(null) }

    val light = remember(config?.lightMode, config?.struggles) { config?.isLight(context) == true }
    val cfg = config?.forGuests()?.let { if (light) it.forLightMode() else it } ?: return
    LaunchedEffect(cfg.language) { Translations.load(context, cfg.language) }
    Box(Modifier.fillMaxSize()) {
        AerialBackground(
            // Nothing on the picture to read here, so it isn't blurred.
            config = remember(cfg) { cfg.copy(pictureBlur = PictureBlur.Off) },
            sun = weather?.sun.orEmpty(),
            onSeed = { seed = it },
            onClip = { clip = it },
            light = light,
        )
        Seasonal(cfg)
        AerialTheme(if (cfg.themeSource == ThemeSource.Fixed) cfg.themeColor else seed ?: LastLook.seed, cfg.textSize / 100f, cfg.highContrast, cfg.themeSource == ThemeSource.Mono, cfg.fontWeight) {
            Ambient(clip, weather, media, cfg.clockFormat, visible = true, info = cfg.ambientInfo, showPlaces = cfg.showPlaces, shiftText = cfg.shiftText, face = cfg.ambientClockFace)
        }
        NightDim(cfg, weather?.sun.orEmpty())
    }
}
