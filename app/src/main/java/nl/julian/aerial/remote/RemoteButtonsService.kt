package nl.julian.aerial.remote

import nl.julian.aerial.data.RemoteKey
import nl.julian.aerial.data.AppRepository
import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.julian.aerial.MainActivity
import nl.julian.aerial.data.ConfigStore
import nl.julian.aerial.data.RemoteButtons

/**
 * Optional fix for TVs where the remote's Input (and sometimes Home)
 * button stops working once the stock launcher is disabled: those keys
 * open Aerial instead. Every other key passes through untouched.
 */
class RemoteButtonsService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile
    private var mode = RemoteButtons.Off
    @Volatile
    private var shortcuts: Map<RemoteKey, String> = emptyMap()
    @Volatile
    private var kidsMode = false

    private var sleepJob: Job? = null

    /** "When the TV turns on" lives here while the service is on (see MainActivity.runStartup). */
    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            scope.launch { MainActivity.runStartup(this@RemoteButtonsService) }
        }
    }

    override fun onServiceConnected() {
        registerReceiver(screenOn, IntentFilter(Intent.ACTION_SCREEN_ON))
        // Bound by the system shortly after a boot: start with the chosen app or input.
        if (SystemClock.elapsedRealtime() < 3 * 60_000L) scope.launch { MainActivity.runStartup(this@RemoteButtonsService) }
        val store = ConfigStore.get(this)
        scope.launch {
            store.config.collect {
                mode = it.remoteButtons
                shortcuts = it.shortcuts
                kidsMode = it.kidsMode
            }
        }
        // The sleep timer lives here: only an accessibility service may put the TV to sleep.
        scope.launch {
            store.config.map { it.sleepAt }.distinctUntilChanged().collect { at ->
                sleepJob?.cancel()
                if (at <= 0) return@collect
                sleepJob = launch {
                    delay(at - System.currentTimeMillis())
                    store.update { it.copy(sleepAt = 0) }
                    if (Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                }
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // A colour button with a shortcut on it.
        RemoteKey.entries.firstOrNull { it != RemoteKey.HoldHome && it.keyCode == event.keyCode }?.let { key ->
            val action = shortcuts[key] ?: return@let
            if (event.action == KeyEvent.ACTION_UP) perform(action)
            return true
        }
        // Hold Home: a short press still goes home, a hold runs the shortcut.
        val holdHome = shortcuts[RemoteKey.HoldHome]
        if (event.keyCode == KeyEvent.KEYCODE_HOME && holdHome != null) {
            if (event.action == KeyEvent.ACTION_UP) {
                if (event.eventTime - event.downTime >= HOLD_MS) perform(holdHome)
                else start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
            }
            return true
        }
        val intent = when {
            event.keyCode == KeyEvent.KEYCODE_TV_INPUT && mode != RemoteButtons.Off ->
                Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_INPUTS, true)
            event.keyCode == KeyEvent.KEYCODE_HOME && mode == RemoteButtons.InputHome ->
                Intent(this, MainActivity::class.java).addCategory(Intent.CATEGORY_HOME)
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_UP) {
            runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        return true
    }

    private fun perform(action: String) {
        when {
            action == "inputs" -> start(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_INPUTS, true))
            action == "screensaver" -> start(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREENSAVER, true))
            // The home screen decides: only the kids' apps, within their hours and time.
            action.startsWith("app:") && kidsMode -> start(MainActivity.openInKidsMode(this, action.removePrefix("app:")))
            action.startsWith("app:") -> AppRepository.launchIntent(this, action.removePrefix("app:"))?.let(::start)
        }
    }

    private fun start(intent: Intent) {
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOn) }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val HOLD_MS = 600L

        fun isEnabled(context: Context): Boolean {
            val me = ComponentName(context, RemoteButtonsService::class.java)
            val on = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            return on?.split(':')?.any { ComponentName.unflattenFromString(it) == me } == true
        }
    }
}
