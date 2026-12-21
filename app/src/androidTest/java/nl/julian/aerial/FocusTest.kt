package nl.julian.aerial

import android.content.Intent
import android.graphics.Rect
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import nl.julian.aerial.data.HomeSection
import nl.julian.aerial.data.ConfigStore
import nl.julian.aerial.data.Folder
import nl.julian.aerial.data.LauncherConfig
import nl.julian.aerial.ui.menus.FOLDER_PREFIX
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The paths a remote takes, with real D-pad presses: focus must always be
 * somewhere visible, and Back and Home must put it where you'd expect. On a
 * TV a lost focus is a dead remote.
 *
 * Run with an emulator or TV connected: ./gradlew :app:connectedDebugAndroidTest
 * The TV's own settings are put back afterwards.
 */
@RunWith(AndroidJUnit4::class)
class FocusTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val store = ConfigStore.get(context)
    private lateinit var saved: LauncherConfig

    /** Two apps every Android TV image has, so the dock is the same everywhere. */
    private val youtube = "com.google.android.youtube.tv"
    private val play = "com.android.vending"

    @Before
    fun setUp() {
        // Instrumentation starts in touch mode, where the first D-pad press only leaves it. A TV never is.
        instrumentation.setInTouchMode(false)
        saved = runBlocking { store.config.first() }
        File(context.filesDir, "crash.txt").delete()
    }

    @After
    fun tearDown() {
        runBlocking { store.update { saved } }
        device.pressHome()
    }

    private fun start(config: LauncherConfig) {
        runBlocking {
            store.update {
                config.copy(
                    // No screensaver, warnings or setup in the way, unless a test asks.
                    idleMinutes = 0, homeWarning = false, updateCheck = false,
                )
            }
        }
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        device.wait(Until.hasObject(By.pkg(context.packageName)), 10_000)
        // Settled: the setup wizard, or the home screen down to All apps.
        device.wait(Until.hasObject(By.text(java.util.regex.Pattern.compile("All apps|Welcome to Aerial"))), 10_000)
        device.waitForIdle()
        home()
        // Wait until focus stays put: closing a wizard left over from before also moves it to the dock.
        var last = focused()
        repeat(10) {
            Thread.sleep(500)
            val now = focused()
            if (now == last) return
            last = now
        }
    }

    private fun home() {
        device.pressHome()
        device.waitForIdle()
        Thread.sleep(600)
    }

    private fun press(key: () -> Boolean) {
        key()
        device.waitForIdle()
        Thread.sleep(250)
    }

    /** Where focus is: the focused control's label and place on screen. */
    private data class Focus(val label: String, val bounds: Rect)

    /**
     * The focused control, read in one go: the smallest focused node (the
     * window's root view counts as focused too). Read again if it changes
     * while being read, as it does mid-animation.
     */
    /** OK as one quick press; through UiDevice a busy emulator can stretch it into a hold, which opens the app menu. */
    private fun ok() {
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_CENTER)
        device.waitForIdle()
        Thread.sleep(250)
    }

    private fun focused(): Focus {
        val selector = By.focused(true).pkg(context.packageName)
        repeat(10) {
            // UiAutomator reads a cached accessibility tree, and Compose doesn't send the events
            // that would refresh it when focus moves: without this it reports where focus was.
            if (Build.VERSION.SDK_INT >= 34) instrumentation.uiAutomation.clearCache()
            device.wait(Until.hasObject(selector), 1_000)
            try {
                val node = device.findObjects(selector).minByOrNull { it.visibleBounds.width().toLong() * it.visibleBounds.height() }
                if (node != null) return Focus(node.label(), node.visibleBounds)
            } catch (_: StaleObjectException) { }
            Thread.sleep(200)
        }
        fail("Focus was lost")
        error("unreachable")
    }

    /** What the focused control says: its description or text, or its children's. */
    private fun UiObject2.label(): String =
        contentDescription ?: text ?: children.asSequence().map { it.label() }.firstOrNull { it.isNotEmpty() } ?: ""

    private fun assertOnScreen(focus: Focus) {
        val screen = Rect(0, 0, device.displayWidth, device.displayHeight)
        assertTrue("Focused ${focus.label} is off screen: ${focus.bounds}", !focus.bounds.isEmpty && screen.contains(focus.bounds.centerX(), focus.bounds.centerY()))
    }

    private fun base() = LauncherConfig(setupDone = true, dock = listOf(youtube, play))

    @Test
    fun homeAlwaysLandsOnTheFirstDockTile() {
        start(base())
        assertEquals("YouTube", focused().label)
        // From further down, Home comes back up.
        repeat(3) { press(device::pressDPadDown) }
        home()
        assertEquals("YouTube", focused().label)
    }

    @Test
    fun downThroughEveryRowAndBackUp() {
        start(base())
        val dock = focused()
        val trail = mutableListOf(dock)
        while (trail.size < 15) {
            press(device::pressDPadDown)
            val now = focused()
            assertOnScreen(now)
            // The bottom. Not the place alone: a row further down can scroll into the same spot.
            if (now == trail.last()) break
            trail += now
        }
        assertTrue("Down didn't move at all: $trail", trail.size > 1)
        repeat(trail.size - 1) { press(device::pressDPadUp); assertOnScreen(focused()) }
        assertEquals("Up didn't come back to the dock (went down $trail)", dock.label, focused().label)
    }

    @Test
    fun settingsOpensAndBackReturnsToItsButton() {
        start(base())
        press(device::pressDPadUp)
        repeat(6) { if (!focused().label.contains("Settings")) press(device::pressDPadRight) }
        assertTrue("Didn't reach Settings in the top bar: ${focused()}", focused().label.contains("Settings"))
        ok()
        assertTrue("Settings didn't open", device.wait(Until.hasObject(By.text("Language & region")), 3_000))
        assertOnScreen(focused())
        // Back from the right pane to the categories, then out.
        repeat(3) { if (device.hasObject(By.text("Language & region"))) press(device::pressBack) }
        assertTrue("Settings didn't close", device.wait(Until.gone(By.text("Language & region")), 3_000))
        assertTrue("Focus didn't return to Settings: ${focused()}", focused().label.contains("Settings"))
    }

    @Test
    fun aFolderOpensAndBackReturnsToIt() {
        val folder = Folder("test", "Streaming", apps = listOf(youtube, play))
        start(base().copy(folders = listOf(folder), dock = listOf(FOLDER_PREFIX + folder.id)))
        assertEquals("Streaming", focused().label)
        ok()
        val inside = focused().label
        assertTrue("Focus didn't go into the folder: $inside", inside == "YouTube" || inside == "Google Play Store")
        press(device::pressBack)
        assertEquals("Streaming", focused().label)
    }

    @Test
    fun theSetupWizardGoesBackAndForthAndSkips() {
        start(base().copy(setupDone = false))
        assertTrue(device.wait(Until.hasObject(By.text("Welcome to Aerial")), 5_000))
        assertTrue(focused().label.contains("Start"))
        ok()
        assertTrue(device.wait(Until.hasObject(By.text("2 of 8")), 3_000))
        press(device::pressBack)
        assertTrue(device.wait(Until.hasObject(By.text("1 of 8")), 3_000))
        press(device::pressDPadLeft)
        assertTrue(focused().label.contains("Skip"))
        ok()
        assertTrue(device.wait(Until.gone(By.text("Welcome to Aerial")), 3_000))
        home()
        assertEquals("YouTube", focused().label)
    }

    @Test
    fun mutingANotificationHidesItsKindUntilUnmuted() {
        fun post() = device.executeShellCommand("cmd notification post -t Nagging aerial-test Again")
        fun waitGone(text: String) = assertTrue("$text is still there", device.wait(Until.gone(By.text(text)), 3_000))
        fun waitFor(text: String) = assertTrue("$text isn't there", device.wait(Until.hasObject(By.text(text)), 3_000))
        device.executeShellCommand("cmd notification allow_listener ${context.packageName}/nl.julian.aerial.media.LauncherListenerService")
        post()
        start(base())
        press(device::pressDPadUp)
        // Alerts is left of Settings; with a badge on it, its own label starts with the count.
        repeat(6) { if (!focused().label.contains("Settings")) press(device::pressDPadRight) }
        press(device::pressDPadLeft)
        ok()
        waitFor("Nagging")
        repeat(8) { if (!device.hasObject(By.focused(true).hasDescendant(By.text("Nagging")))) press(device::pressDPadDown) }
        val hold = { device.executeShellCommand("input keyevent --longpress KEYCODE_DPAD_CENTER"); true }
        press(hold)
        // The hold's own release must not choose anything.
        waitFor("Don't show these again")
        assertEquals("Dismiss", focused().label)
        press(device::pressBack)
        waitFor("Clear all")
        assertTrue("Back didn't return to the notification", device.hasObject(By.focused(true).hasDescendant(By.text("Nagging"))))
        press(hold)
        press(device::pressDPadDown)
        ok()
        waitGone("Nagging")
        assertOnScreen(focused())
        // Posted again, it stays away.
        post()
        Thread.sleep(1_000)
        assertTrue("A muted notification came back", !device.hasObject(By.text("Nagging")))
        waitFor("Muted · select to show again")
        repeat(8) { press(device::pressDPadDown) }
        ok()
        waitFor("Nagging")
        assertOnScreen(focused())
    }

    private fun holdOk() = press { device.executeShellCommand("input keyevent --longpress KEYCODE_DPAD_CENTER"); true }

    @Test
    fun everyRowOfTheAppMenuCanBeSeen() {
        start(base())
        holdOk()
        assertTrue("The menu didn't open", device.wait(Until.hasObject(By.text("Rename")), 3_000))
        repeat(12) {
            press(device::pressDPadDown)
            val now = focused()
            assertTrue("${now.label} is cut off: ${now.bounds}", now.bounds.height() > device.displayHeight / 14)
        }
        assertTrue("App info can't be seen", device.hasObject(By.text("App info")))
    }

    @Test
    fun theForecastKeepsTheRemoteToItself() {
        start(base().copy(barShowsWeather = true))
        // The weather comes from the network; without it there's no tile to select.
        assumeTrue(device.wait(Until.hasObject(By.textContains("°")), 10_000))
        press(device::pressDPadUp)
        repeat(6) { if (!focused().label.contains("°") && !device.hasObject(By.focused(true).hasDescendant(By.textContains("°")))) press(device::pressDPadLeft) }
        ok()
        assertTrue("The forecast didn't open", device.wait(Until.hasObject(By.text("Next days")), 3_000))
        repeat(6) { press(device::pressDPadDown) }
        ok()
        assertTrue("OK reached the home screen behind the forecast", device.hasObject(By.text("Next days")))
        press(device::pressBack)
        assertTrue("The forecast didn't close", device.wait(Until.gone(By.text("Next days")), 3_000))
        focused() // Refreshes the cached tree.
        assertTrue("Focus didn't return to the weather", device.hasObject(By.focused(true).hasDescendant(By.textContains("°"))))
    }

    private fun kids() = base().copy(kidsMode = true, kidsPin = "1234", kidsApps = listOf(youtube))

    private fun inFront(pkg: String) = device.wait(Until.hasObject(By.pkg(pkg).depth(0)), 8_000) == true

    @Test
    fun aShortcutInKidsModeOpensOnlyWhatsAllowed() {
        start(kids())
        context.startActivity(MainActivity.openInKidsMode(context, play))
        Thread.sleep(3_000)
        assertTrue("An app that isn't allowed opened", device.hasObject(By.pkg(context.packageName).depth(0)))
        context.startActivity(MainActivity.openInKidsMode(context, youtube))
        assertTrue("The allowed app didn't open", inFront(youtube))
        // Time's up: the same shortcut stays home.
        home()
        runBlocking { store.update { it.copy(kidsDailyMinutes = 30, kidsUsedOn = java.time.LocalDate.now().toString(), kidsUsedMinutes = 30) } }
        context.startActivity(MainActivity.openInKidsMode(context, youtube))
        assertTrue("The shortcut ignored the time limit", device.wait(Until.hasObject(By.text("Time's up")), 5_000))
    }

    @Test
    fun fiveWrongPinsMeanAWait() {
        start(kids())
        press(device::pressDPadUp)
        repeat(6) { if (!focused().label.contains("Settings")) press(device::pressDPadRight) }
        ok()
        assertTrue(device.wait(Until.hasObject(By.text("Enter the PIN")), 3_000))
        fun enter(pin: String) {
            repeat(4) { device.executeShellCommand("input keyevent KEYCODE_DEL") }
            device.executeShellCommand("input text $pin")
            device.executeShellCommand("input keyevent KEYCODE_ENTER")
            Thread.sleep(500)
        }
        enter("1111")
        assertTrue("A wrong PIN wasn't refused", device.wait(Until.hasObject(By.text("That's not the PIN")), 3_000))
        repeat(4) { enter("1111") }
        assertTrue("No wait after five", device.wait(Until.hasObject(By.textStartsWith("Too many wrong PINs")), 3_000))
        enter("1234")
        assertTrue("The PIN was taken during the wait", device.hasObject(By.text("Enter the PIN")))
        runBlocking { store.update { it.copy(kidsLockedUntil = 0) } }
        enter("1234")
        assertTrue("The right PIN was refused after the wait", device.wait(Until.hasObject(By.text("Language & region")), 3_000))
    }

    @Test
    fun guestModeHidesWhatsPersonal() {
        start(base().copy(guestMode = true, hiddenSections = setOf(HomeSection.WatchNext), recent = listOf("com.android.tv.settings")))
        assertTrue("Recent apps are still there", !device.hasObject(By.text("Recent")))
        // Its tile is the way out: past All apps, last in the second row of quick settings.
        repeat(3) { press(device::pressDPadDown) }
        repeat(3) { press(device::pressDPadRight) }
        assertTrue("Didn't reach Guest mode: ${focused()}", focused().label.contains("Guest mode"))
        ok()
        Thread.sleep(1_500)
        assertTrue("Focus left the tile: ${focused()}", focused().label.contains("Guest mode"))
        home()
        assertTrue("Recent apps didn't come back", device.wait(Until.hasObject(By.text("Recent")), 5_000))
    }
}
