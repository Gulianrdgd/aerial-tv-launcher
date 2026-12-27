package nl.julian.aerial.data

import java.time.LocalDate
import nl.julian.aerial.theme.Reveal
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.io.File

/** What the aerials show, matching the `k` tag in aerials.json. */
enum class Scenery(val label: String, val kind: String?) {
    All("Everything", null),
    City("Cities", "city"),
    Nature("Nature", "nature"),
    Underwater("Underwater", "water"),
    Space("From space", "space"),
}

/** When day and night clips play, matching the `d` tag in aerials.json. */
enum class AerialTime(val label: String) { Any("Any time"), Sun("Follow the sun"), Day("Day only"), Night("Night only") }

/** Which version of Apple's clips plays. [Auto] picks the best one the TV can show. */
enum class VideoQuality(val label: String) { HD("1080p"), UHD("4K"), Hdr("4K HDR"), Auto("Best this TV can show") }

/** Photos and videos from a USB stick or SD card, besides or instead of the aerials. */
enum class OwnMedia(val label: String) { Off("Off"), Mix("Mixed with the aerials"), Only("Instead of the aerials") }

/** The picture's colour: as filmed, softer, or black and white. */
enum class PictureColour(val label: String) { Full("As filmed"), Soft("Softer"), Mono("Black and white") }

/** A blur over the picture, so the panels stand out. */
enum class PictureBlur(val label: String) { Off("Off"), Soft("Soft"), Strong("Strong") }

/** What selecting the weather tile shows. [Off] leaves the tile display-only. */
enum class WeatherDetails(val label: String) { Both("Next hours and days"), Hourly("Next hours"), Daily("Next days"), Off("Off") }

/** When the screen dims for the evening. */
enum class NightMode(val label: String) { Off("Off"), Sun("After sunset"), Late("22:00 to 07:00") }

/** How All apps is ordered. */
enum class AppOrder(val label: String) { Manual("Your order"), MostUsed("Most used first") }

/** The panels: tinted (a dark see-through fill) or frosted (the video blurred behind them). */
enum class Glass(val label: String, val sampleWidth: Int) { Tinted("Tinted", 0), Frosted("Frosted", 64), Heavy("Frosted, more blur", 32) }

/** Opening an app: the tile grows to fill the screen first, taking [ms]. */
enum class LaunchAnimation(val label: String, val ms: Int) { Off("Off", 0), Fast("Fast", 220), Slow("Slow", 420) }

/** A focused tile tilts toward the direction focus moved by [degrees], then settles. */
enum class TileDepth(val label: String, val degrees: Float) { Off("Off", 0f), Subtle("Subtle", 5f), Strong("Strong", 10f) }

/** The ring around a focused app banner. */
enum class FocusColor(val label: String) { White("White"), App("The app's colour"), Aerial("The aerial's colour") }

/** Quiet clicks when moving focus or opening something, at [volume]. */
enum class FocusSounds(val label: String, val volume: Float) { Off("Off", 0f), Soft("Soft", 0.25f), Normal("Normal", 0.6f) }

/** Where the colours come from: the aerial on screen, one colour you pick, or black and white. */
enum class ThemeSource(val label: String) { Aerial("From the aerial"), Fixed("One colour"), Mono("Black and white") }

/** The colours "One colour" cycles through. */
val THEME_COLORS = listOf(
    0xFF4A5BA8.toInt() to "Blue", 0xFF2E7D6B.toInt() to "Green", 0xFFB3541E.toInt() to "Orange",
    0xFFB0305C.toInt() to "Pink", 0xFF6B4FA8.toInt() to "Purple", 0xFF8A7A2E.toInt() to "Gold",
)

/** The home screen's sections below the top bar, in the order the user chose. */
enum class HomeSection(val label: String) {
    Dock("Dock"), WatchNext("Continue watching"), Jellyfin("Jellyfin"), Plex("Plex"), LiveTv("Live TV"), Home("Home Assistant"), Recent("Recent"), Apps("All apps"), Quick("Quick settings"),
}

/** The quick settings tiles. */
enum class QuickTileKind(val label: String) {
    Network("Network"), Bluetooth("Bluetooth"), Display("Display"), Scenery("Scenery"),
    Screensaver("Screensaver"), Sleep("Sleep timer"), PictureOff("Picture off"), Guest("Guest mode"),
}

/** Remote buttons a shortcut can be put on (through the Remote buttons accessibility service). */
enum class RemoteKey(val label: String, val keyCode: Int) {
    HoldHome("Hold Home", android.view.KeyEvent.KEYCODE_HOME),
    Red("Red button", android.view.KeyEvent.KEYCODE_PROG_RED),
    Green("Green button", android.view.KeyEvent.KEYCODE_PROG_GREEN),
    Yellow("Yellow button", android.view.KeyEvent.KEYCODE_PROG_YELLOW),
    Blue("Blue button", android.view.KeyEvent.KEYCODE_PROG_BLUE),
}

/** When apps may be opened in kids mode. */
enum class KidsHours(val label: String, val from: Int, val until: Int) {
    Any("Any time", 0, 24), Day("07:00 to 19:00", 7, 19), Long("07:00 to 20:00", 7, 20),
}

/** How favourite clips are played. */
enum class FavouriteMode(val label: String) { Normal("Like any other clip"), More("More often"), Only("Only favourites") }

/** Which remote buttons the accessibility service sends to Aerial. */
enum class RemoteButtons(val label: String) { Off("Off"), Input("Input button"), InputHome("Input and Home buttons") }

/** What the screensaver shows over the aerial. */
enum class AmbientInfo(val label: String) { All("Clock, weather, clip and music"), Clock("Clock only"), None("Nothing") }

/** How the time is drawn: [Standard] is the colour pills in the top bar and plain digits on the screensaver. */
enum class ClockFace(val label: String) { Standard("Standard"), Thin("Large and thin"), Analog("Analog"), Words("In words") }

enum class ClockFormat(val label: String) { System("Same as the TV"), H24("24-hour"), H12("12-hour") }

enum class TempUnit(val label: String) { Auto("Automatic"), Celsius("Celsius (°C)"), Fahrenheit("Fahrenheit (°F)") }

/** A folder tile on the home screen: [apps] (packages) are shown inside it instead of in All apps. */
@Serializable
data class Folder(val id: String, val name: String, val color: Int = THEME_COLORS[0].first, val apps: List<String> = emptyList())

@Immutable
@Serializable
data class LauncherConfig(
    /** Dock packages in order; null until the user changes it (defaults apply). */
    val dock: List<String>? = null,
    /** Manual order of the app grid; apps not listed follow alphabetically. */
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    /** Names the user gave apps, by package. */
    val names: Map<String, String> = emptyMap(),
    /** Apps with your own artwork (see Artwork), shown instead of their banner. */
    val artwork: Set<String> = emptySet(),
    /** Apps shown with their icon and name instead of their banner. */
    val iconOnly: Set<String> = emptySet(),
    /** Package of the icon pack to use, or null for the apps' own icons. */
    val iconPack: String? = null,
    val folders: List<Folder> = emptyList(),
    /** The Top Shelf: the focused dock app's own rows, above the dock. */
    val topShelf: Boolean = false,
    /** A Live TV row: channels from the tuner and live TV apps, with what's on now. */
    val liveTv: Boolean = false,
    /** Apps left out of Continue Watching. */
    val watchNextHidden: Set<String> = emptySet(),
    val scenery: Scenery = Scenery.All,
    val aerialTime: AerialTime = AerialTime.Any,
    val ambientInfo: AmbientInfo = AmbientInfo.All,
    /** Clip URIs marked as favourite, and clips never to play again. */
    val favourites: Set<String> = emptySet(),
    val skipped: Set<String> = emptySet(),
    val favouriteMode: FavouriteMode = FavouriteMode.Normal,
    val videoQuality: VideoQuality = VideoQuality.HD,
    /** Screensaver: Apple's caption of where the camera is, in place of the scenery. */
    val showPlaces: Boolean = false,
    /** Screensaver: move the text a little every few minutes, so it can't burn into an OLED panel. */
    val shiftText: Boolean = false,
    val ownMedia: OwnMedia = OwnMedia.Off,
    /** The picture behind everything: brightness in percent, colour and blur. */
    val pictureBrightness: Int = 100,
    val pictureColour: PictureColour = PictureColour.Full,
    val pictureBlur: PictureBlur = PictureBlur.Off,
    /** How long each of your own photos stays on screen. */
    val photoSeconds: Int = 15,
    /** Web links to videos, live streams or photos, played with your own media. */
    val links: List<String> = emptyList(),
    /** Photos from an Immich server, played as your own media; null = not connected. */
    val immich: ImmichConfig? = null,
    val nightMode: NightMode = NightMode.Off,
    val appOrder: AppOrder = AppOrder.Manual,
    /** Section order; sections missing here (added in a later version) follow in their default order. */
    val sectionOrder: List<HomeSection> = HomeSection.entries,
    /** The dock can't be hidden: Home brings focus back to it. */
    val hiddenSections: Set<HomeSection> = setOf(HomeSection.Recent),
    /** A section to put first in the morning (06–12) and in the evening (18–24); null = the usual order. */
    val morningFirst: HomeSection? = null,
    val eveningFirst: HomeSection? = null,
    /** Quick settings tile order, and the ones turned off. */
    val quickOrder: List<QuickTileKind> = QuickTileKind.entries,
    val quickHidden: Set<QuickTileKind> = emptySet(),
    /** Times each app was opened from Aerial, and the last few opened (newest first). */
    val launches: Map<String, Int> = emptyMap(),
    val recent: List<String> = emptyList(),
    /** Sleep timer: when the TV goes to standby (System.currentTimeMillis), 0 = off. */
    val sleepAt: Long = 0,
    /** Asks GitHub for a newer release, daily and when Settings opens (sideloaded builds only). */
    val updateCheck: Boolean = true,
    /** Also offers test versions (GitHub pre-releases). */
    val betaUpdates: Boolean = false,
    /** The daily check: when it last got an answer, the newest release then, and the one whose alert was dismissed. */
    val updateAskedAt: Long = 0,
    val updateFound: String? = null,
    val updateDismissed: String? = null,
    /** Warn on the home screen when Aerial is no longer the default Home app. */
    val homeWarning: Boolean = true,
    /** The language Aerial shows (a translations file, e.g. "nl"); null = the TV's language. */
    val language: String? = null,
    /** The first-run setup was finished or skipped; false shows it (again). */
    val setupDone: Boolean = false,
    /** Keep Aerial out of the recent apps screen. */
    val hideFromRecents: Boolean = false,
    /** A foreground service, so the TV doesn't kill the launcher behind other apps (see KeepInMemoryService). */
    val keepInMemory: Boolean = false,
    /** Holds back on what costs the TV the most (see [forLightMode]); automatic on TVs with 2 GB of memory or less. */
    val lightMode: LightMode = LightMode.Auto,
    /** Set by [SlowLog] when Aerial kept freezing on this TV: automatic light mode is on, and whether to still tell so. */
    val struggles: Boolean = false,
    val strugglesNotice: Boolean = false,
    /** The version whose "runs slower than it should" was dismissed. */
    val uncompiledHidden: String? = null,
    /** Font size multiplier, in percent. */
    val textSize: Int = 100,
    val highContrast: Boolean = false,
    /** How much night mode darkens the screen, in percent. */
    val nightDim: Int = 40,
    val remoteButtons: RemoteButtons = RemoteButtons.Off,
    /** What each remote key does: "inputs", "screensaver" or "app:<package>". */
    val shortcuts: Map<RemoteKey, String> = emptyMap(),
    /** Notifications not to show: [TvNotification.muteKey] and what it's called in the list of muted ones. */
    val mutedNotifications: Map<String, String> = emptyMap(),
    /** Fetch the weather from Open-Meteo at all; off, night mode and the aerials go by the clock. */
    val weather: Boolean = true,
    /** Guest mode: your shows, recent apps, notifications and photos stay out of sight (see [forGuests]). */
    val guestMode: Boolean = false,
    /** Guest mode's tile in quick settings; [quickHidden] can't say this, as it's off until turned on. */
    val guestTile: Boolean = false,
    /** Set by "Set up without a computer": remind to turn network debugging off while it's still on. */
    val debuggingReminder: Boolean = false,
    /** When the TV turns on: null = the home screen, "app:<package>" or "input:<id>". */
    val startup: String? = null,
    /** Signed-in Jellyfin server for the Jellyfin row; null = not connected. */
    val jellyfin: JellyfinLogin? = null,
    /** Signed-in Plex server for the Plex row; null = not connected. */
    val plex: PlexLogin? = null,
    /** Kids mode: only [kidsApps], only during [kidsHours]; the PIN unlocks the top bar buttons. */
    /** Home Assistant: buttons in a row, and the doorbell camera; null = not connected. */
    val homeAssistant: HaConfig? = null,
    val kidsMode: Boolean = false,
    val kidsPin: String = "",
    val kidsApps: List<String> = emptyList(),
    val kidsHours: KidsHours = KidsHours.Any,
    /** Kids mode: minutes of apps per day, 0 = no limit; and how much of it [kidsUsedOn] has used. */
    val kidsDailyMinutes: Int = 0,
    val kidsUsedOn: String = "",
    val kidsUsedMinutes: Int = 0,
    /** Wrong PINs since the last right one or wait, and until when (System.currentTimeMillis) no PIN is taken. */
    val kidsWrongPins: Int = 0,
    val kidsLockedUntil: Long = 0,
    /** Minutes without input before the screensaver; 0 = never. */
    val idleMinutes: Int = 2,
    /** App tiles in the theme colour with the app's icon, instead of each app's own banner. */
    val tintedTiles: Boolean = false,
    /** Tiles per row in the dock and the app rows: fewer means bigger tiles. */
    val tilesPerRow: Int = COLUMNS,
    val glass: Glass = Glass.Tinted,
    val themeSource: ThemeSource = ThemeSource.Aerial,
    /** With [ThemeSource.Fixed]: one of [THEME_COLORS]. */
    val themeColor: Int = THEME_COLORS[0].first,
    /** Panel opacity, in percent. */
    val panelOpacity: Int = 62,
    /** Corner radius, in percent of the default. */
    val roundness: Int = 100,
    /** Added to every font weight: -100 lighter, 0, or 100 bolder. */
    val fontWeight: Int = 0,
    val launchAnimation: LaunchAnimation = LaunchAnimation.Off,
    val tileDepth: TileDepth = TileDepth.Off,
    val reveal: Reveal = Reveal.Rise,
    /** Light snow over the aerial in December. */
    val snow: Boolean = false,
    val focusSounds: FocusSounds = FocusSounds.Off,
    /** A gold frame around the screen on 31 December and 1 January. */
    val newYearFrame: Boolean = false,
    val focusColor: FocusColor = FocusColor.White,
    /** Top bar: show the weather. */
    val barShowsWeather: Boolean = true,
    val weatherDetails: WeatherDetails = WeatherDetails.Both,
    /** Top bar: show the aerial's name. */
    val barShowsAerial: Boolean = false,
    /** Top bar: show what's playing, with controls, while music plays. */
    val barShowsMusic: Boolean = false,
    /** Top bar: a search button that opens the Assistant. */
    val barShowsSearch: Boolean = false,
    /** Top bar: small status icons next to the date. */
    val statusNetwork: Boolean = false,
    val statusBluetooth: Boolean = false,
    /** Only shows when the TV is running low on storage. */
    val statusStorage: Boolean = false,
    /** Top bar: a lock while a VPN is up, and how fast the TV is downloading. */
    val statusVpn: Boolean = false,
    val statusSpeed: Boolean = false,
    /** Top bar: inputs, alerts and settings as a narrow column of icons. */
    val compactButtons: Boolean = false,
    val clockFormat: ClockFormat = ClockFormat.System,
    val clockFace: ClockFace = ClockFace.Standard,
    val ambientClockFace: ClockFace = ClockFace.Standard,
    val tempUnit: TempUnit = TempUnit.Auto,
    /** City for the weather; empty = derived from the TV's timezone. */
    val weatherCity: String = "",
)

/** The light outside, matching the `d` tags in aerials.json. */
enum class SunPhase(val tag: String) { Dawn("dawn"), Day("day"), Dusk("dusk"), Night("night") }

private const val MINUTE = 60_000L

/**
 * The light at [now] from the sunrise and sunset times in [sun]: dawn from
 * half an hour before sunrise to an hour after, dusk from an hour before
 * sunset to half an hour after (about when it's dark). Without sun times,
 * the clock guesses from [hour].
 */
fun sunPhase(now: Long, sun: List<SunDay>, hour: Int): SunPhase {
    // The first day whose dusk hasn't ended yet: today, or tomorrow late in the evening.
    val day = sun.firstOrNull { now < it.set + 30 * MINUTE } ?: return when (hour) {
        6 -> SunPhase.Dawn
        in 7..16 -> SunPhase.Day
        17 -> SunPhase.Dusk
        else -> SunPhase.Night
    }
    return when {
        now < day.rise - 30 * MINUTE -> SunPhase.Night
        now < day.rise + 60 * MINUTE -> SunPhase.Dawn
        now < day.set - 60 * MINUTE -> SunPhase.Day
        else -> SunPhase.Dusk
    }
}

/**
 * Which clips fit [AerialTime] now: sets of `d` tags, the best first, the
 * next used where the scenery has none of the first. Null for any time.
 * "Day only" includes sunrises and "Night only" sunsets, as before dusk and
 * dawn had tags of their own.
 */
fun LauncherConfig.aerialTimes(phase: SunPhase): List<Set<String>>? = when (aerialTime) {
    AerialTime.Any -> null
    AerialTime.Day -> listOf(setOf("day", "dawn"))
    AerialTime.Night -> listOf(setOf("night", "dusk"))
    AerialTime.Sun -> when (phase) {
        SunPhase.Dawn -> listOf(setOf("dawn"), setOf("day"))
        SunPhase.Day -> listOf(setOf("day"))
        SunPhase.Dusk -> listOf(setOf("dusk"), setOf("night"))
        SunPhase.Night -> listOf(setOf("night"))
    }
}

/**
 * True while [NightMode] should dim the screen at [now]. "After sunset" waits
 * until it's dark (the same night as the aerials, from [sun]: half an hour
 * after sunset to half an hour before sunrise).
 */
fun LauncherConfig.isNight(now: Long, sun: List<SunDay>, hour: Int): Boolean = when (nightMode) {
    NightMode.Off -> false
    NightMode.Sun -> sunPhase(now, sun, hour) == SunPhase.Night
    NightMode.Late -> hour >= 22 || hour < 7
}

/** The sections to show, in order. */
val LauncherConfig.sections: List<HomeSection>
    get() = (sectionOrder + HomeSection.entries).distinct().filter { it == HomeSection.Dock || it !in hiddenSections }

/** [sections] at [hour]: the morning or evening section moves to the top (and shows even if hidden). */
fun LauncherConfig.sectionsAt(hour: Int): List<HomeSection> {
    val first = when (hour) {
        in 6..11 -> morningFirst
        in 18..23 -> eveningFirst
        else -> null
    } ?: return sections
    return (listOf(first) + sections).distinct()
}

/** In kids mode, whether apps may be opened at [hour]. */
fun LauncherConfig.kidsAllowedAt(hour: Int) = !kidsMode || hour in kidsHours.from until kidsHours.until

/** In kids mode, minutes of apps used today. */
fun LauncherConfig.kidsUsedToday() = if (kidsUsedOn == LocalDate.now().toString()) kidsUsedMinutes else 0

/** In kids mode, whether today's app time is used up. */
fun LauncherConfig.kidsOutOfTime() = kidsMode && kidsDailyMinutes > 0 && kidsUsedToday() >= kidsDailyMinutes

private const val PIN_TRIES = 5
private const val PIN_WAIT_MINUTES = 5

/** Minutes until a PIN can be tried again; 0 = now. */
fun LauncherConfig.pinWaitMinutes(now: Long): Int {
    val left = (kidsLockedUntil - now + MINUTE - 1) / MINUTE
    // Longer than a wait can be: the TV's clock was set back. Don't lock the parents out until it catches up.
    return if (left in 1..PIN_WAIT_MINUTES) left.toInt() else 0
}

/** After a wrong PIN: every [PIN_TRIES] of them, a wait. */
fun LauncherConfig.wrongPin(now: Long): LauncherConfig =
    if (kidsWrongPins + 1 < PIN_TRIES) copy(kidsWrongPins = kidsWrongPins + 1)
    else copy(kidsWrongPins = 0, kidsLockedUntil = now + PIN_WAIT_MINUTES * MINUTE)

private val PERSONAL_SECTIONS = setOf(HomeSection.WatchNext, HomeSection.Jellyfin, HomeSection.Plex, HomeSection.Recent)

/** The settings to show the home screen and screensaver with: in guest mode, without what's personal. Never save this. */
fun LauncherConfig.forGuests(): LauncherConfig = if (!guestMode) this else copy(
    hiddenSections = hiddenSections + PERSONAL_SECTIONS,
    morningFirst = morningFirst.takeIf { it !in PERSONAL_SECTIONS },
    eveningFirst = eveningFirst.takeIf { it !in PERSONAL_SECTIONS },
    topShelf = false,
    ownMedia = OwnMedia.Off, links = emptyList(), immich = null,
)

/** Guest mode on or off. Its tile stays once used, or it would vanish from under focus when pressed. */
fun LauncherConfig.toggleGuestMode(): LauncherConfig = copy(guestMode = !guestMode, guestTile = true)

/** The quick settings tiles to show, in order. In guest mode its tile always shows: it's the way out. */
val LauncherConfig.quickTiles: List<QuickTileKind>
    get() = (quickOrder + QuickTileKind.entries).distinct().filter { if (it == QuickTileKind.Guest) guestTile || guestMode else it !in quickHidden }

/** Copies of earlier settings kept on the TV. */
private const val HISTORY_SIZE = 10

private val Context.dataStore by preferencesDataStore("launcher")

/** All launcher settings, stored as one JSON document (see [ConfigCodec] for why it can't be wiped). */
class ConfigStore(context: Context) {
    private val app = context.applicationContext
    private val store = app.dataStore
    private val key = stringPreferencesKey("config")
    private val json = ConfigCodec.json

    val config: Flow<LauncherConfig> = store.data.map { prefs ->
        (prefs[key]?.let(ConfigCodec::decode) ?: LauncherConfig()).also { latest = it }
    }

    /** The settings as last read, for the first frame; null until they have been. */
    @Volatile
    var latest: LauncherConfig? = null
        private set

    suspend fun update(change: (LauncherConfig) -> LauncherConfig) = write(change)

    /** Applies [change]; settings from other versions in the stored file are kept. */
    private suspend fun write(change: (LauncherConfig) -> LauncherConfig, carry: JsonObject? = null) {
        store.edit { prefs ->
            val raw = prefs[key]
            val previous = raw?.let(ConfigCodec::parse)
            // Damaged beyond reading: keep a copy before it's written over, it may still be fixed by hand.
            if (raw != null && previous == null) keep("unreadable ${System.currentTimeMillis()}", raw)
            val current = previous?.let(ConfigCodec::decode) ?: LauncherConfig()
            prefs[key] = ConfigCodec.encode(change(current), carry ?: previous)
        }
    }

    /** All settings as JSON, for a backup; without the server tokens and keys, as Downloads is readable by other apps. */
    suspend fun export(): String = json.encodeToString(LauncherConfig.serializer(), config.first().copy(jellyfin = null, plex = null, homeAssistant = null, immich = null))

    /** Replaces all settings with a backup (also one from another version); false if [text] isn't one. */
    suspend fun import(text: String): Boolean {
        val obj = ConfigCodec.parse(text) ?: return false
        val restored = ConfigCodec.decode(obj)
        write({ restored.copy(sleepAt = 0) }, carry = obj)
        return true
    }

    private val history get() = File(app.filesDir, "settings-history")

    /**
     * Keeps a copy of today's settings, once a day and once per version of
     * Aerial (an update is when settings are most at risk); the last
     * [HISTORY_SIZE] are kept. Call off the main thread, at start.
     */
    suspend fun snapshot() {
        val raw = store.data.first()[key] ?: return
        val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"
        keep("${LocalDate.now()} $version", raw)
        history.listFiles()?.sortedByDescending { it.lastModified() }?.drop(HISTORY_SIZE)?.forEach { it.delete() }
    }

    /** Earlier settings, newest first: (date, Aerial version, file). */
    fun snapshots(): List<Triple<LocalDate, String, File>> =
        history.listFiles().orEmpty().mapNotNull { f ->
            val (date, version) = f.nameWithoutExtension.split(' ', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            runCatching { Triple(LocalDate.parse(date), version, f) }.getOrNull()
        }.sortedByDescending { it.third.lastModified() }

    suspend fun restore(snapshot: File): Boolean = import(snapshot.readText())

    private fun keep(name: String, text: String) {
        runCatching {
            history.mkdirs()
            File(history, "$name.json").takeIf { !it.exists() }?.writeText(text)
        }
    }

    companion object {
        @Volatile
        private var instance: ConfigStore? = null

        fun get(context: Context): ConfigStore =
            instance ?: synchronized(this) { instance ?: ConfigStore(context).also { instance = it } }
    }
}
