package nl.julian.aerial.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File

/**
 * A still of the last aerial and the colours it gave, so a cold start opens
 * with the picture you left, in its colours, while the video gets going.
 */
object LastLook {
    /** Null until [load] is done, or when there is none. */
    var still by mutableStateOf<ImageBitmap?>(null)
        private set
    var seed by mutableStateOf<Int?>(null)
        private set

    private fun stillFile(context: Context) = File(context.cacheDir, "last-aerial.jpg")
    private fun seedFile(context: Context) = File(context.cacheDir, "last-seed")

    /** Call off the main thread, at start. */
    fun load(context: Context) {
        seed = runCatching { seedFile(context).readText().toInt() }.getOrNull()
        val hardware = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE }
        still = BitmapFactory.decodeFile(stillFile(context).path, hardware)?.asImageBitmap()
    }

    /** The video is up: the still has done its work, and its memory can go. */
    fun clearStill() { still = null }

    /** Light mode: [frame] stays behind the home screen while no video plays. */
    fun show(frame: Bitmap?) { still = frame?.asImageBitmap() }

    /** Keeps [frame] for the next start; null forgets the last one. Call off the main thread. */
    fun saveStill(context: Context, frame: Bitmap?) {
        runCatching {
            if (frame == null) stillFile(context).delete()
            else {
                // Written beside it first: the TV can lose power halfway.
                val part = File(context.cacheDir, "last-aerial.part")
                part.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                part.renameTo(stillFile(context))
            }
        }
    }

    /** Call off the main thread. */
    fun saveSeed(context: Context, colour: Int) {
        runCatching { seedFile(context).writeText(colour.toString()) }
    }
}
