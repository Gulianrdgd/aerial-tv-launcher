package nl.julian.aerial.data

import android.content.Context
import android.net.Uri
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest

/**
 * Covers that come through another app (content:) are kept on disk. Reading
 * one starts that whole app, which a small TV has no memory for, so it
 * happens once per cover instead of at every start of the home screen.
 */
object AppCovers {
    private const val MAX_BYTES = 50L * 1024 * 1024
    private const val MAX_AGE_MS = 7 * 24 * 60 * 60_000L

    /** Android's own: always running, and a channel's logo can change behind the same address. */
    private val SYSTEM = setOf("android.media.tv", "media")

    class Factory(private val app: Context) : Fetcher.Factory<coil3.Uri> {
        override fun create(data: coil3.Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != "content" || data.authority == null || data.authority in SYSTEM) return null
            return Fetcher { fetch(app, data.toString()) }
        }
    }

    private fun fetch(context: Context, uri: String): FetchResult {
        val file = file(context, uri)
        val saved = file.exists() && System.currentTimeMillis() - file.lastModified() in 0 until MAX_AGE_MS
        if (!saved) copy(context, uri, file)
        return SourceFetchResult(ImageSource(file.toOkioPath(), FileSystem.SYSTEM), null, DataSource.DISK)
    }

    internal fun file(context: Context, uri: String): File {
        val name = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(context.cacheDir, "covers"), name)
    }

    private fun copy(context: Context, uri: String, file: File) {
        val dir = file.parentFile!!.apply { mkdirs() }
        val part = File.createTempFile("cover", ".part", dir)
        try {
            // Unstable: with the usual kind, Android closes Aerial too when that app is closed.
            val source = Uri.parse(uri)
            context.contentResolver.acquireUnstableContentProviderClient(source)?.use { client ->
                client.openTypedAssetFileDescriptor(source, "image/*", null)?.use { opened ->
                    opened.createInputStream().use { input -> part.outputStream().use { input.copyTo(it) } }
                }
            }
            if (part.length() == 0L) throw FileNotFoundException("No cover")
            part.renameTo(file)
        } finally {
            part.delete()
        }
        trim(dir, MAX_BYTES)
    }

    /** Deletes the oldest files until the rest fits in [max]. */
    internal fun trim(dir: File, max: Long) {
        var total = 0L
        dir.listFiles().orEmpty().filter { it.extension != "part" }.sortedByDescending { it.lastModified() }.forEach {
            total += it.length()
            if (total > max) it.delete()
        }
    }
}
