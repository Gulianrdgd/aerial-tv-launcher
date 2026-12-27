package nl.julian.aerial.data

import android.app.ActivityManager
import android.content.Context

/** Whether Aerial holds back on what costs a TV the most, see [forLightMode]. */
enum class LightMode(val label: String) { Auto("Automatic"), On("On"), Off("Off") }

/** TVs sold as 2 GB report a little under it; the next size up is 3 GB. */
private const val SMALL_TV_BYTES = 2_300_000_000L

internal fun isSmallTv(totalBytes: Long, lowRam: Boolean) = lowRam || totalBytes < SMALL_TV_BYTES

/** Asked once: it's a call to the system, and a TV's memory doesn't change. */
@Volatile
private var smallTv: Boolean? = null

private fun smallTv(context: Context): Boolean = smallTv ?: run {
    val manager = context.getSystemService(ActivityManager::class.java)
    val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
    isSmallTv(memory.totalMem, manager.isLowRamDevice)
}.also { smallTv = it }

fun LauncherConfig.isLight(context: Context): Boolean = when (lightMode) {
    LightMode.On -> true
    LightMode.Off -> false
    LightMode.Auto -> struggles || smallTv(context)
}

/**
 * The settings to show the home screen and screensaver with in light mode:
 * no blur, no frosted glass, no snow, and no 4K unless someone chose it.
 * The aerial itself waits until the remote is at rest, see AerialBackground.
 * Never save this.
 */
fun LauncherConfig.forLightMode(): LauncherConfig = copy(
    pictureBlur = PictureBlur.Off,
    glass = Glass.Tinted,
    snow = false,
    videoQuality = if (videoQuality == VideoQuality.Auto) VideoQuality.HD else videoQuality,
)
