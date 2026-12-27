package nl.julian.aerial.data

import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.media.tv.TvContract
import android.media.tv.TvContract.PreviewPrograms
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn

/**
 * The rows apps publish for the home screen (Android TV's preview channels:
 * YouTube's recommendations, Netflix's top picks...), per app. Shown on the
 * Top Shelf for the app focused in the dock.
 *
 * Reading other apps' rows needs the same TV listings access as Continue
 * Watching; the provider allows no selection, so filtering happens here.
 */
object ShelfRepository {
    private const val PER_APP = 12

    /** Programs by package, in each app's own order (its weight, highest first). */
    fun programs(context: Context): Flow<Map<String, List<WatchNextItem>>> = callbackFlow {
        val resolver = context.contentResolver
        fun fresh() = query(context).also { SavedRows.save(context, "shelf", it.values.flatten()) }
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { trySend(fresh()) }
        }
        if (WatchNextRepository.hasAccess(context)) SavedRows.read(context, "shelf")?.let { saved -> trySend(saved.groupBy { it.pkg!! }) }
        trySend(fresh())
        runCatching { resolver.registerContentObserver(PreviewPrograms.CONTENT_URI, true, observer) }
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate().flowOn(Dispatchers.IO)

    private val COLUMNS = arrayOf(
        PreviewPrograms._ID, PreviewPrograms.COLUMN_PACKAGE_NAME, PreviewPrograms.COLUMN_CHANNEL_ID,
        PreviewPrograms.COLUMN_TITLE, PreviewPrograms.COLUMN_EPISODE_TITLE, PreviewPrograms.COLUMN_SHORT_DESCRIPTION,
        PreviewPrograms.COLUMN_POSTER_ART_URI, PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO,
        PreviewPrograms.COLUMN_THUMBNAIL_URI, PreviewPrograms.COLUMN_INTENT_URI,
        PreviewPrograms.COLUMN_BROWSABLE, PreviewPrograms.COLUMN_WEIGHT,
    )

    private fun query(context: Context): Map<String, List<WatchNextItem>> {
        if (!WatchNextRepository.hasAccess(context)) return emptyMap()
        val shown = shownChannels(context)
        val rows = mutableListOf<Pair<Int, WatchNextItem>>()
        try {
            context.contentResolver.query(PreviewPrograms.CONTENT_URI, COLUMNS, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    if (c.int(PreviewPrograms.COLUMN_BROWSABLE) == 0) continue
                    // Only rows the home screen shows (a channel the user removed stays away).
                    if (shown != null && c.long(PreviewPrograms.COLUMN_CHANNEL_ID) !in shown) continue
                    val title = c.str(PreviewPrograms.COLUMN_TITLE) ?: continue
                    rows += (c.int(PreviewPrograms.COLUMN_WEIGHT) ?: 0) to WatchNextItem(
                        id = c.long(PreviewPrograms._ID) ?: continue,
                        pkg = c.str(PreviewPrograms.COLUMN_PACKAGE_NAME) ?: continue,
                        title = title,
                        subtitle = c.str(PreviewPrograms.COLUMN_EPISODE_TITLE) ?: c.str(PreviewPrograms.COLUMN_SHORT_DESCRIPTION),
                        imageUri = image(c),
                        intentUri = c.str(PreviewPrograms.COLUMN_INTENT_URI),
                        progress = null,
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("Aerial", "shelf not readable: ${e.message}")
        }
        return rows.groupBy { it.second.pkg!! }
            .mapValues { (_, list) -> list.sortedByDescending { it.first }.map { it.second }.take(PER_APP) }
    }

    /** Preview channels the home screen shows; null if the TV doesn't say (then all count). */
    private fun shownChannels(context: Context): Set<Long>? = runCatching {
        val ids = mutableSetOf<Long>()
        var any = false
        context.contentResolver.query(
            TvContract.Channels.CONTENT_URI, arrayOf(TvContract.Channels._ID, TvContract.Channels.COLUMN_TYPE, TvContract.Channels.COLUMN_BROWSABLE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.str(TvContract.Channels.COLUMN_TYPE) != TvContract.Channels.TYPE_PREVIEW) continue
                any = true
                if (c.int(TvContract.Channels.COLUMN_BROWSABLE) != 0) c.long(TvContract.Channels._ID)?.let(ids::add)
            }
        }
        ids.takeIf { any && it.isNotEmpty() }
    }.getOrNull()

    /** Landscape artwork for a 16:9 card: a wide poster, else the thumbnail. */
    private fun image(c: Cursor): String? {
        val poster = c.str(PreviewPrograms.COLUMN_POSTER_ART_URI)
        val wide = c.int(PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO).let {
            it == PreviewPrograms.ASPECT_RATIO_16_9 || it == PreviewPrograms.ASPECT_RATIO_3_2 || it == PreviewPrograms.ASPECT_RATIO_4_3
        }
        return (if (wide) poster else c.str(PreviewPrograms.COLUMN_THUMBNAIL_URI) ?: poster)?.let(WatchNextRepository::directArt)
    }

    private fun Cursor.idx(col: String) = getColumnIndex(col).takeIf { it >= 0 && !isNull(it) }
    private fun Cursor.str(col: String) = idx(col)?.let { getString(it) }?.takeIf { it.isNotBlank() }
    private fun Cursor.long(col: String) = idx(col)?.let { getLong(it) }
    private fun Cursor.int(col: String) = idx(col)?.let { getInt(it) }
}
