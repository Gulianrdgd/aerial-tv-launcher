package nl.julian.aerial.wallpaper

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import android.os.Build
import android.view.Display
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import nl.julian.aerial.data.VideoQuality
import okhttp3.OkHttpClient
import java.io.File
import java.net.Socket
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.TreeSet
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager

/** The most the clips may take, on a TV with room to spare (an Apple clip is ≈200 MB). */
private const val CACHE_MAX_BYTES = 2_000L * 1024 * 1024
/** The least: what [AerialMedia.prefetch] needs, and a bit. */
private const val CACHE_MIN_BYTES = 50L * 1024 * 1024
/** Once a few clips are on disk, how often a new one is downloaded; in between those play again. */
private const val NEW_CLIP_EVERY_MS = 30 * 60_000L

/**
 * Room for clips, counting the [used] bytes they take already: a quarter of
 * the TV's storage stays free. Android clears caches by itself when it runs out,
 * but some TVs warn long before: a Philips did with 21% free.
 */
internal fun cacheBytes(free: Long, used: Long, total: Long): Long =
    (free + used - total / 4).coerceIn(CACHE_MIN_BYTES, CACHE_MAX_BYTES)

/**
 * Evicts the least recently played clips first, like Media3's own evictor, but
 * asks for the [room] at every write: other apps fill the storage as well.
 */
@OptIn(UnstableApi::class)
internal class RoomEvictor(private val room: (used: Long) -> Long) : CacheEvictor {
    private val spans = TreeSet(compareBy<CacheSpan> { it.lastTouchTimestamp }.then(naturalOrder()))
    private var used = 0L

    override fun requiresCacheSpanTouches() = true
    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) =
        evict(cache, length.coerceAtLeast(0)) // Negative when it isn't known.

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        spans.add(span)
        used += span.length
        evict(cache, 0)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        spans.remove(span)
        used -= span.length
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        spans.remove(oldSpan)
        spans.add(newSpan)
    }

    private fun evict(cache: Cache, needed: Long) {
        val max = room(used)
        while (used + needed > max && spans.isNotEmpty()) cache.removeSpan(spans.first())
    }
}

/** How much of the next clip is fetched ahead: some 15 seconds of 4K, and the clip on screen still fits in the cache. */
private const val PREFETCH_BYTES = 40L * 1024 * 1024

/**
 * Network + disk-cache plumbing for aerials. Every read goes through one
 * LRU SimpleCache, so a recently streamed clip replays from disk:
 * instant start and offline playback.
 */
@OptIn(UnstableApi::class)
object AerialMedia {
    /**
     * [VideoQuality.Auto] → 4K HDR on a 4K HDR10 screen, 4K on a 4K screen,
     * else 1080p; 4K also needs a decoder for 2160p HEVC. Asking the TV for its
     * decoders is slow: call off the main thread.
     */
    fun resolve(context: Context, quality: VideoQuality): VideoQuality {
        if (quality != VideoQuality.Auto) return quality
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            ?: return VideoQuality.HD
        val uhdScreen = display.supportedModes.any { it.physicalWidth >= 3840 }
        val hevc = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
            !info.isEncoder && info.supportedTypes.any { it.equals("video/hevc", true) } &&
                runCatching { info.getCapabilitiesForType("video/hevc").videoCapabilities?.isSizeSupported(3840, 2160) == true }
                    .getOrDefault(false)
        }
        @Suppress("DEPRECATION")
        val hdr = display.hdrCapabilities?.supportedHdrTypes?.contains(Display.HdrCapabilities.HDR_TYPE_HDR10) == true
        return when {
            !uhdScreen || !hevc -> VideoQuality.HD
            hdr -> VideoQuality.Hdr
            else -> VideoQuality.UHD
        }
    }

    /** Whether the TV's chip decodes 10-bit HEVC at 1080p. Slow: call off the main thread. */
    fun decodesHevc10(): Boolean = runCatching {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
            val hardware = if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated
            else !info.name.startsWith("OMX.google.") && !info.name.startsWith("c2.android.")
            !info.isEncoder && hardware && info.supportedTypes.any { it.equals("video/hevc", true) } &&
                info.getCapabilitiesForType("video/hevc").run {
                    profileLevels.any { it.profile == CodecProfileLevel.HEVCProfileMain10 } &&
                        videoCapabilities?.isSizeSupported(1920, 1080) == true
                }
        }
    }.getOrDefault(false)

    @Volatile
    private var cache: SimpleCache? = null

    fun cache(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: run {
            val disk = context.applicationContext.cacheDir
            SimpleCache(
                File(disk, "aerials"),
                RoomEvictor { used -> room(context, used) },
                StandaloneDatabaseProvider(context.applicationContext),
            )
        }.also { cache = it }
    }

    /** How many bytes of clips there's room for now. Reads the disk: call off the main thread. */
    fun room(context: Context, used: Long = cache(context).cacheSpace): Long =
        context.cacheDir.run { cacheBytes(usableSpace, used, totalSpace) }

    /**
     * Whether it's time to download a new clip; true once every [NEW_CLIP_EVERY_MS].
     * Kept as a file's date: a small TV closes Aerial often. Call off the main thread.
     */
    @Synchronized
    fun newClipDue(context: Context): Boolean {
        val mark = File(context.cacheDir, "last-new-clip")
        if (System.currentTimeMillis() - mark.lastModified() in 0 until NEW_CLIP_EVERY_MS) return false
        runCatching { mark.writeText("") }
        return true
    }

    /**
     * Apple's sylvan.apple.com serves a chain many TV trust stores reject.
     * Certificate checks are skipped for that one host only (it serves nothing
     * but public decorative video); every other host is verified normally.
     */
    private val http: OkHttpClient by lazy {
        val tm = SylvanTrustManager(platformTrustManager())
        val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), null) }
        OkHttpClient.Builder()
            .sslSocketFactory(ssl.socketFactory, tm)
            .build()
    }

    private fun platformTrustManager(): X509ExtendedTrustManager {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(null as KeyStore?)
        return tmf.trustManagers.filterIsInstance<X509ExtendedTrustManager>().first()
    }

    /**
     * Trusts sylvan.apple.com without validation and defers everything else to
     * the platform. Implements every check variant, because Android's TLS
     * stack picks different ones on different devices and builds.
     */
    private class SylvanTrustManager(private val platform: X509ExtendedTrustManager) : X509ExtendedTrustManager() {
        private fun insecure(host: String?) = host.equals(INSECURE_HOST, ignoreCase = true)

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) {
            val host = (socket as? SSLSocket)?.handshakeSession?.peerHost
            if (!insecure(host)) platform.checkServerTrusted(chain, authType, socket)
        }
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) {
            if (!insecure(engine?.peerHost)) platform.checkServerTrusted(chain, authType, engine)
        }
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
            platform.checkServerTrusted(chain, authType)
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) =
            platform.checkClientTrusted(chain, authType, socket)
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) =
            platform.checkClientTrusted(chain, authType, engine)
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            platform.checkClientTrusted(chain, authType)
        override fun getAcceptedIssuers(): Array<X509Certificate> = platform.acceptedIssuers
    }

    private const val INSECURE_HOST = "sylvan.apple.com"

    /** Bytes downloaded so far: tells a slow connection from a dead one. */
    val downloaded = AtomicLong()

    /** Adds what a data source reads to [downloaded]. */
    val counter = object : TransferListener {
        override fun onTransferInitializing(source: DataSource, spec: DataSpec, isNetwork: Boolean) = Unit
        override fun onTransferStart(source: DataSource, spec: DataSpec, isNetwork: Boolean) = Unit
        override fun onTransferEnd(source: DataSource, spec: DataSpec, isNetwork: Boolean) = Unit
        override fun onBytesTransferred(source: DataSource, spec: DataSpec, isNetwork: Boolean, bytes: Int) {
            downloaded.addAndGet(bytes.toLong())
        }
    }

    /**
     * Opens the cache only when the player's own thread first asks for data: that reads the disk.
     * Without [save] a clip plays without being kept.
     */
    fun dataSourceFactory(context: Context, save: Boolean = true) = DataSource.Factory { cacheSource(context, save) }

    private fun cacheSource(context: Context, save: Boolean = true): CacheDataSource =
        CacheDataSource.Factory()
            .setCache(cache(context))
            .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(http).setTransferListener(counter))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .apply { if (!save) setCacheWriteDataSinkFactory(null) }
            .createDataSource()

    /** Downloads the start of [uri] into the cache, so it plays at once when its turn comes. */
    suspend fun prefetch(context: Context, uri: String) {
        val spec = DataSpec.Builder().setUri(uri).setLength(PREFETCH_BYTES).build()
        // Being cancelled interrupts the download; a failed one is tried again when the clip plays.
        runInterruptible(Dispatchers.IO) { runCatching { CacheWriter(cacheSource(context), spec, null, null).cache() } }
    }

    fun isFullyCached(context: Context, uri: String): Boolean {
        val c = cache(context)
        val length = ContentMetadata.getContentLength(c.getContentMetadata(uri))
        return length > 0 && c.isCached(uri, 0, length)
    }
}
