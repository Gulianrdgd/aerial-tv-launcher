package nl.julian.aerial.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import nl.julian.aerial.theme.Reveal

/** The look of the launcher, without apps, places or anything personal: what "Share this look" saves. */
@Serializable
data class Look(
    val themeSource: ThemeSource = ThemeSource.Aerial,
    val themeColor: Int = THEME_COLORS[0].first,
    val panelOpacity: Int = 62,
    val topBarStyle: TopBarStyle = TopBarStyle.Editorial,
    val roundness: Int = 100,
    val fontWeight: Int = 0,
    val glass: Glass = Glass.Tinted,
    val reveal: Reveal = Reveal.Rise,
    val tileDepth: TileDepth = TileDepth.Off,
    val focusColor: FocusColor = FocusColor.White,
    val launchAnimation: LaunchAnimation = LaunchAnimation.Off,
    val clockFace: ClockFace = ClockFace.Standard,
    val ambientClockFace: ClockFace = ClockFace.Standard,
    val tintedTiles: Boolean = false,
    val textSize: Int = 100,
    val highContrast: Boolean = false,
    val focusSounds: FocusSounds = FocusSounds.Off,
    val snow: Boolean = false,
    val newYearFrame: Boolean = false,
)

fun LauncherConfig.look() = Look(
    themeSource, themeColor, panelOpacity, topBarStyle, roundness, fontWeight, glass, reveal, tileDepth, focusColor, launchAnimation,
    clockFace, ambientClockFace, tintedTiles, textSize, highContrast, focusSounds, snow, newYearFrame,
)

fun LauncherConfig.withLook(l: Look) = copy(
    themeSource = l.themeSource, themeColor = l.themeColor, panelOpacity = l.panelOpacity, topBarStyle = l.topBarStyle,
    roundness = l.roundness, fontWeight = l.fontWeight, glass = l.glass,
    reveal = l.reveal, tileDepth = l.tileDepth, focusColor = l.focusColor, launchAnimation = l.launchAnimation,
    clockFace = l.clockFace, ambientClockFace = l.ambientClockFace, tintedTiles = l.tintedTiles,
    textSize = l.textSize, highContrast = l.highContrast, focusSounds = l.focusSounds, snow = l.snow,
    newYearFrame = l.newYearFrame,
)

private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

fun Look.encode(): String = json.encodeToString(Look.serializer(), this)

fun decodeLook(text: String): Look? = runCatching { json.decodeFromString(Look.serializer(), text) }.getOrNull()

/** The same look, leaving out what a ready-made look doesn't set: text size and contrast are for reading. */
fun Look.sameAs(ready: Look) = copy(textSize = ready.textSize, highContrast = ready.highContrast) == ready

/** [ready] applied, keeping the text size and contrast someone chose. */
fun LauncherConfig.withReadyLook(ready: Look) = withLook(ready.copy(textSize = textSize, highContrast = highContrast))

/** A look to start from, offered in the setup wizard and in Settings > Looks. */
data class ReadyLook(val name: String, val description: String, val look: Look)

val READY_LOOKS = listOf(
    ReadyLook("Aerial", "Panels tinted by the aerial", Look()),
    ReadyLook(
        "Frosted glass", "See-through panels, tilting tiles",
        Look(glass = Glass.Frosted, panelOpacity = 45, roundness = 140, tileDepth = TileDepth.Subtle, focusColor = FocusColor.App, launchAnimation = LaunchAnimation.Fast),
    ),
    ReadyLook(
        "Cinema", "Dark and square, a thin clock",
        Look(panelOpacity = 80, roundness = 40, fontWeight = -100, clockFace = ClockFace.Thin, ambientClockFace = ClockFace.Thin),
    ),
    ReadyLook(
        "Playful", "Bold tinted tiles, with sound",
        Look(tintedTiles = true, roundness = 140, fontWeight = 100, tileDepth = TileDepth.Strong, focusColor = FocusColor.App, launchAnimation = LaunchAnimation.Slow, focusSounds = FocusSounds.Soft),
    ),
)
