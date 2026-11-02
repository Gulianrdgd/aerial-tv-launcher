package nl.julian.aerial.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Your own artwork for an app's tile, for sideloaded apps without a banner
 * or just to taste. The image is copied into Aerial's storage as a 16:9
 * banner, so it stays when the USB stick it came from is unplugged; which
 * apps have one is in [LauncherConfig.artwork].
 */
object Artwork {
    private const val WIDTH = 640
    private const val HEIGHT = 360

    private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }

    private fun dir(context: Context) = File(context.filesDir, "artwork").apply { mkdirs() }
    private fun file(context: Context, pkg: String) = File(dir(context), pkg.replace('/', '_') + ".png")

    /** The banners for [pkgs] that have a file; call off the main thread. */
    fun load(context: Context, pkgs: Set<String>): Map<String, ImageBitmap> = pkgs.mapNotNull { pkg ->
        val f = file(context, pkg)
        if (!f.exists()) return@mapNotNull null
        BitmapFactory.decodeFile(f.path)?.let { pkg to it.asImageBitmap() }
    }.toMap()

    /** From a picked file or a photo on a USB stick; false if it isn't an image Android can read. */
    suspend fun save(context: Context, pkg: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            store(context, pkg, bytes)
        }.getOrDefault(false)
    }

    /** From a link to an image; a failure carries the reason. */
    suspend fun save(context: Context, pkg: String, url: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = http.newCall(Request.Builder().url(url.trim()).build()).execute().use { r ->
                check(r.isSuccessful) { "The server answered ${r.code}" }
                r.body.bytes()
            }
            check(store(context, pkg, bytes)) { "That link isn't an image" }
        }
    }

    fun remove(context: Context, pkg: String) {
        file(context, pkg).delete()
    }

    private fun store(context: Context, pkg: String, bytes: ByteArray): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        // Decode at no more than twice the banner's size: a phone photo is 50 MB as a bitmap.
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= WIDTH * 2 && bounds.outHeight / (sample * 2) >= HEIGHT * 2) sample *= 2
        val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return false
        val banner = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        Canvas(banner).drawBitmap(source, null, place(source.width, source.height), Paint(Paint.FILTER_BITMAP_FLAG))
        file(context, pkg).outputStream().use { banner.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return true
    }

    /**
     * Where the image goes in the 16:9 banner: a picture close to that shape
     * fills it (cropping the edges), anything squarer or taller, like a logo,
     * fits inside with clear space around it.
     */
    internal fun place(width: Int, height: Int): RectF {
        val ratio = width.toFloat() / height
        val fill = ratio in 1.4f..2.2f
        val scale = if (fill) maxOf(WIDTH.toFloat() / width, HEIGHT.toFloat() / height)
        else minOf(WIDTH * 0.8f / width, HEIGHT * 0.8f / height)
        val w = width * scale
        val h = height * scale
        return RectF((WIDTH - w) / 2, (HEIGHT - h) / 2, (WIDTH + w) / 2, (HEIGHT + h) / 2)
    }
}
