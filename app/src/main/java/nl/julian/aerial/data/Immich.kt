package nl.julian.aerial.data

import android.util.Log
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import nl.julian.aerial.wallpaper.Aerial

/**
 * An Immich server and which of its photos to show: [album] (an album id),
 * or all photos, or only [favourites].
 */
@Serializable
data class ImmichConfig(
    val server: String,
    val apiKey: String,
    val album: String? = null,
    val favourites: Boolean = false,
)

/** Photos from a self-hosted Immich server, with an API key (asset.read, and album.read to pick an album). */
object Immich {
    const val KEY_HEADER = "x-api-key"
    /** Photos per fetch; the screensaver asks for a new random batch every hour. */
    private const val BATCH = 200

    private val http by lazy { OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build() }
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable private data class Exif(val city: String? = null, val country: String? = null, val dateTimeOriginal: String? = null)
    @Serializable private data class Asset(
        val id: String,
        val type: String = "",
        val originalFileName: String = "",
        val fileCreatedAt: String? = null,
        val exifInfo: Exif? = null,
    )
    @Serializable data class Album(val id: String, val albumName: String, val assetCount: Int = 0)

    /** "http://192.168.1.5:2283/" or "photos.example.com" → "http://192.168.1.5:2283", "https://photos.example.com". */
    fun normalize(server: String): String =
        server.trim().trimEnd('/').removeSuffix("/api").let { if (it.startsWith("http")) it else "https://$it" }

    /** Checks the address and key by asking for one photo; a failure carries the reason. */
    suspend fun check(config: ImmichConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { random(config, 1) }.map { }
    }

    suspend fun albums(config: ImmichConfig): List<Album> = withContext(Dispatchers.IO) {
        runCatching {
            get(config, "/api/albums").let { json.decodeFromString<List<Album>>(it) }
                .filter { it.assetCount > 0 }.sortedBy { it.albumName.lowercase() }
        }.onFailure { Log.d("Aerial", "immich albums: ${it.message}") }.getOrDefault(emptyList())
    }

    /** A random batch of photos as clips, captioned with place and date. Call off the main thread. */
    fun photos(config: ImmichConfig): List<Aerial> =
        runCatching { random(config, BATCH) }
            .onFailure { Log.d("Aerial", "immich: ${it.message}") }
            .getOrDefault(emptyList())
            .filter { it.type == "IMAGE" }
            .map { Aerial(caption(it), "${config.server}/api/assets/${it.id}/thumbnail?size=preview", photo = true, local = true) }

    /** True for a URI on this Immich server: it needs the key sent along. */
    fun owns(config: ImmichConfig?, uri: String) = config != null && uri.startsWith(config.server + "/api/")

    private fun random(config: ImmichConfig, size: Int): List<Asset> {
        val body = buildJsonObject {
            put("size", size)
            put("type", "IMAGE")
            put("withExif", true)
            if (config.favourites) put("isFavorite", true)
            config.album?.let { put("albumIds", JsonArray(listOf(JsonPrimitive(it)))) }
        }
        val request = Request.Builder().url("${config.server}/api/search/random")
            .header(KEY_HEADER, config.apiKey)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return http.newCall(request).execute().use { r ->
            check(r.isSuccessful) { reason(r.code) }
            json.decodeFromString<List<Asset>>(r.body.string())
        }
    }

    private fun get(config: ImmichConfig, path: String): String =
        http.newCall(Request.Builder().url(config.server + path).header(KEY_HEADER, config.apiKey).build()).execute().use { r ->
            check(r.isSuccessful) { reason(r.code) }
            r.body.string()
        }

    private fun reason(code: Int) = when (code) {
        401 -> "The API key isn't valid"
        403 -> "The API key needs the asset.read permission"
        404 -> "No Immich server at that address"
        else -> "The server answered $code"
    }

    /** "Lisbon · 12 May 2024", or the file name when the photo has neither. */
    private fun caption(asset: Asset): String {
        val date = (asset.exifInfo?.dateTimeOriginal ?: asset.fileCreatedAt)?.let {
            runCatching { OffsetDateTime.parse(it).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.getOrNull()
        }
        return listOfNotNull(asset.exifInfo?.city, date).joinToString(" · ")
            .ifEmpty { asset.originalFileName.substringBeforeLast('.') }
    }
}
