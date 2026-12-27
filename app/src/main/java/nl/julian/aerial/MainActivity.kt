package nl.julian.aerial

import nl.julian.aerial.ui.Translations
import android.app.ActivityManager
import nl.julian.aerial.data.AppRepository
import kotlinx.coroutines.flow.first
import android.content.IntentFilter
import android.content.Context
import android.content.BroadcastReceiver
import android.media.AudioManager
import nl.julian.aerial.ui.FocusMove
import android.content.Intent
import android.os.Bundle
import android.os.Process
import coil3.SingletonImageLoader
import android.os.SystemClock
import android.view.Choreographer
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import nl.julian.aerial.wallpaper.Aerials
import nl.julian.aerial.wallpaper.LastLook
import kotlinx.coroutines.launch
import nl.julian.aerial.data.ConfigStore
import nl.julian.aerial.data.SlowKind
import nl.julian.aerial.data.SlowLog
import nl.julian.aerial.theme.warmFonts
import nl.julian.aerial.ui.HomeScreen
import nl.julian.aerial.remote.RemoteButtonsService

class MainActivity : ComponentActivity() {
    /** Bumped on every Home press while we're already home: scroll up + replay entry. */
    private val homeTick = mutableIntStateOf(0)
    private val idle = mutableStateOf(false)
    /** No remote input for this long → the UI fades away and the aerial plays full screen; 0 = never. */
    @Volatile
    private var idleAfterMs = 2 * 60_000L
    private var lastInput = SystemClock.uptimeMillis()
    /** The key that woke us from idle: its repeats and key-up are swallowed too. */
    private var wakeKey: Int? = null
    /** OK went down during the screensaver: a short press wakes, a long one opens the clip panel. */
    private var okHeld = false
    private val clipMenuTick = mutableIntStateOf(0)
    /** Bumped when the remote's Input button is sent here (see RemoteButtonsService). */
    private val inputsTick = mutableIntStateOf(0)
    /** An app a shortcut or the start-up setting asked for in kids mode, until the home screen has dealt with it. */
    private val kidsApp = mutableStateOf<String?>(null)
    private val pictureOff = mutableStateOf(false)
    /** The screensaver shortcut opened us: start in the screensaver instead of ending it. */
    private var screensaverOnResume = false
    @Volatile
    private var soundVolume = 0f
    private var hiddenFromRecents: Boolean? = null
    private var keptInMemory: Boolean? = null
    /** A D-pad move hasn't been drawn yet (see dispatchKeyEvent). */
    private var moveDrawPending = false
    /** Presses that came in meanwhile, one played per drawn frame. */
    private val waitingMoves = ArrayDeque<KeyEvent>()
    /** The remote hasn't been touched for [AT_REST_MS]: in light mode the aerial plays only then. */
    private val atRest = mutableStateOf(false)

    /** When this start began (SystemClock.uptimeMillis); 0 once it's on screen. */
    private var startedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // From when Android started the process, unless that was for something else, long before.
        val now = SystemClock.uptimeMillis()
        startedAt = Process.getStartUptimeMillis().takeIf { now - it < 15_000 } ?: now
        Translations.loadInBackground(this)
        // What the first rows need, read while Android sets up the window: the
        // home screen only asks once it's composed, and shows nothing until then.
        lifecycleScope.launch(Dispatchers.IO) { ConfigStore.get(applicationContext).config.first() }
        lifecycleScope.launch(Dispatchers.IO) { AppRepository.saved(applicationContext) }
        lifecycleScope.launch(Dispatchers.IO) { warmFonts(applicationContext) }
        // 289 clips of JSON: parsed in the background while the settings load, not
        // on the main thread when the home screen first asks for them.
        lifecycleScope.launch(Dispatchers.IO) { Aerials.load(applicationContext) }
        if (savedInstanceState == null) lifecycleScope.launch(Dispatchers.IO) { LastLook.load(applicationContext) }
        // Today's settings into the history (Settings > System > Earlier settings), once a day and per version.
        lifecycleScope.launch(Dispatchers.IO) { ConfigStore.get(applicationContext).snapshot() }
        lifecycleScope.launch(Dispatchers.IO) {
            delay(10_000) // Nothing the home screen waits for.
            SlowLog.collectExits(applicationContext)
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_INPUTS, false)) inputsTick.intValue++
        if (savedInstanceState == null) kidsApp.value = intent.getStringExtra(EXTRA_KIDS_APP)
        // The aerial SurfaceView sits behind the window; an opaque window
        // background would cover it.
        window.setBackgroundDrawable(null)
        // A launcher must never be "backed out of": swallow Back on the home
        // screen. Registered first, so panels' own Back handlers take priority.
        onBackPressedDispatcher.addCallback(this) { }
        setContent {
            HomeScreen(
                homeTick.intValue, idle.value, clipMenuTick.intValue, inputsTick.intValue, pictureOff.value,
                onStartScreensaver = { idle.value = true },
                onPictureOff = { pictureOff.value = true },
                kidsApp = kidsApp.value,
                onKidsApp = { kidsApp.value = null },
                atRest = { atRest.value },
            )
        }

        // Start with an app or input: after a boot, and whenever the screen comes back on.
        if (savedInstanceState == null && SystemClock.elapsedRealtime() < 3 * 60_000L) runStartup()
        registerReceiver(screenOn, IntentFilter(Intent.ACTION_SCREEN_ON))

        lifecycleScope.launch {
            ConfigStore.get(this@MainActivity).config.collect {
                Translations.load(this@MainActivity, it.language)
                idleAfterMs = it.idleMinutes * 60_000L
                soundVolume = it.focusSounds.volume
                // Every app launch saves the config (recent apps); these are binder calls, so only on a change.
                if (it.keepInMemory != keptInMemory) {
                    keptInMemory = it.keepInMemory
                    KeepInMemoryService.apply(this@MainActivity, it.keepInMemory)
                }
                if (it.hideFromRecents != hiddenFromRecents) {
                    hiddenFromRecents = it.hideFromRecents
                    getSystemService(ActivityManager::class.java)?.appTasks?.forEach { task ->
                        runCatching { task.setExcludeFromRecents(it.hideFromRecents) }
                    }
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                // Coming back ends the screensaver, unless coming back was asking for it.
                idle.value = screensaverOnResume
                screensaverOnResume = false
                lastInput = SystemClock.uptimeMillis()
                while (true) {
                    atRest.value = SystemClock.uptimeMillis() - lastInput >= AT_REST_MS
                    if (idleAfterMs <= 0) {
                        tick(1_000)
                        continue
                    }
                    val remaining = lastInput + idleAfterMs - SystemClock.uptimeMillis()
                    if (remaining > 0) tick(minOf(remaining, 1_000)) else {
                        idle.value = true
                        tick(1_000)
                    }
                }
            }
        }
    }

    /** Waits [ms]. Much later than that, and the main thread was stuck: a freeze, for the list of slow moments. */
    private suspend fun tick(ms: Long) {
        val due = SystemClock.uptimeMillis() + ms
        delay(ms)
        val late = SystemClock.uptimeMillis() - due
        // Every TV stutters while it's still starting up.
        if (late < SlowLog.FREEZE_MS || SystemClock.elapsedRealtime() < 3 * 60_000L) return
        lifecycleScope.launch(Dispatchers.IO) { SlowLog.note(applicationContext, SlowKind.Freeze, late) }
    }

    /** Called when the home screen first shows something to use (ReportDrawnWhen in HomeScreen). */
    override fun reportFullyDrawn() {
        super.reportFullyDrawn()
        val took = SystemClock.uptimeMillis() - startedAt
        if (startedAt > 0 && took >= SlowLog.SLOW_START_MS) {
            lifecycleScope.launch(Dispatchers.IO) { SlowLog.note(applicationContext, SlowKind.Start, took) }
        }
        startedAt = 0
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        lastInput = SystemClock.uptimeMillis()
        atRest.value = false
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode in DPAD_KEYS) {
            // On a slow TV, presses and held-key repeats come in faster than it
            // can draw: they queue up and then all land at once, and focus
            // skips ahead. So one move per drawn frame. Repeats in between are
            // dropped, but a press was meant: a few of those wait their turn.
            if (moveDrawPending) {
                if (event.repeatCount == 0 && waitingMoves.size < MAX_WAITING_MOVES) waitingMoves.add(KeyEvent(event))
                return true
            }
            moveDrawPending = true
            Choreographer.getInstance().postFrameCallback {
                moveDrawPending = false
                waitingMoves.removeFirstOrNull()?.let(::dispatchKeyEvent)
            }
        } else if (event.action == KeyEvent.ACTION_DOWN) {
            // OK (or Back) is for where those presses lead, so they go first.
            while (waitingMoves.isNotEmpty()) {
                val move = waitingMoves.removeFirst()
                moveDrawPending = false
                dispatchKeyEvent(move)
            }
        }
        if (soundVolume > 0f && !idle.value && !pictureOff.value && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val effect = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> AudioManager.FX_FOCUS_NAVIGATION_LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> AudioManager.FX_FOCUS_NAVIGATION_RIGHT
                KeyEvent.KEYCODE_DPAD_UP -> AudioManager.FX_FOCUS_NAVIGATION_UP
                KeyEvent.KEYCODE_DPAD_DOWN -> AudioManager.FX_FOCUS_NAVIGATION_DOWN
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> AudioManager.FX_KEY_CLICK
                else -> null
            }
            effect?.let { getSystemService(AudioManager::class.java)?.playSoundEffect(it, soundVolume) }
        }
        if (event.action == KeyEvent.ACTION_DOWN) when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { FocusMove.dx = -1f; FocusMove.dy = 0f }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { FocusMove.dx = 1f; FocusMove.dy = 0f }
            KeyEvent.KEYCODE_DPAD_UP -> { FocusMove.dx = 0f; FocusMove.dy = -1f }
            KeyEvent.KEYCODE_DPAD_DOWN -> { FocusMove.dx = 0f; FocusMove.dy = 1f }
        }
        if (pictureOff.value) {
            // Any key brings the picture back, and does nothing else.
            if (event.action == KeyEvent.ACTION_DOWN) {
                pictureOff.value = false
                wakeKey = event.keyCode
            }
            return true
        }
        if (idle.value && (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER)) {
            when {
                event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 -> okHeld = true
                event.action == KeyEvent.ACTION_DOWN && event.isLongPress && okHeld -> {
                    okHeld = false
                    idle.value = false
                    wakeKey = event.keyCode
                    clipMenuTick.intValue++
                }
                event.action == KeyEvent.ACTION_UP && okHeld -> {
                    okHeld = false
                    idle.value = false
                }
            }
            return true
        }
        if (idle.value) {
            // Waking is all this press does; it must not also launch something.
            if (event.action == KeyEvent.ACTION_DOWN) {
                idle.value = false
                wakeKey = event.keyCode
            }
            return true
        }
        if (event.keyCode == wakeKey) {
            if (event.action == KeyEvent.ACTION_UP) wakeKey = null
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = runStartup()
    }

    private fun runStartup() {
        // With the remote buttons service on, it does this instead: it outlives
        // the home screen in standby and may open apps from the background.
        if (RemoteButtonsService.isEnabled(this)) return
        lifecycleScope.launch { runStartup(this@MainActivity) }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Behind another app, give back what reloads cheaply: a launcher using
        // less memory is less likely to be killed, and Home then opens at once.
        if (level >= TRIM_MEMORY_UI_HIDDEN) SingletonImageLoader.get(this).memoryCache?.clear()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOn) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home never reaches dispatchKeyEvent, so it turns the picture back on here.
        pictureOff.value = false
        if (intent.getBooleanExtra(EXTRA_OPEN_INPUTS, false)) {
            idle.value = false
            inputsTick.intValue++
            return
        }
        intent.getStringExtra(EXTRA_KIDS_APP)?.let {
            idle.value = false
            kidsApp.value = it
            return
        }
        if (intent.getBooleanExtra(EXTRA_SCREENSAVER, false)) {
            // Applied once we're resumed: resuming would otherwise end it straight away.
            screensaverOnResume = true
            idle.value = true
            return
        }
        if (!intent.hasCategory(Intent.CATEGORY_HOME)) return
        lastInput = SystemClock.uptimeMillis()
        if (idle.value) idle.value = false else homeTick.intValue++
    }

    override fun onPause() {
        waitingMoves.clear()
        super.onPause()
    }

    companion object {
        private const val AT_REST_MS = 15_000L
        private const val MAX_WAITING_MOVES = 3
        const val EXTRA_OPEN_INPUTS = "nl.julian.aerial.OPEN_INPUTS"
        private const val EXTRA_KIDS_APP = "nl.julian.aerial.KIDS_APP"
        const val EXTRA_SCREENSAVER = "nl.julian.aerial.SCREENSAVER"
        private val DPAD_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        )

        /** Opens [pkg] through the home screen, which holds it to kids mode's apps, hours and daily time. */
        fun openInKidsMode(context: Context, pkg: String): Intent =
            Intent(context, MainActivity::class.java).putExtra(EXTRA_KIDS_APP, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Opens the app or input chosen under "When the TV turns on", if any. */
        suspend fun runStartup(context: Context) {
            val config = ConfigStore.get(context).config.first()
            val target = config.startup ?: return
            val pkg = if (target.startsWith("app:")) target.removePrefix("app:") else target
            if (config.kidsMode) {
                runCatching { context.startActivity(openInKidsMode(context, pkg)) }
                return
            }
            AppRepository.launchIntent(context, pkg)?.let { runCatching { context.startActivity(it) } }
        }
    }
}
