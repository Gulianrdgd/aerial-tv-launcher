package nl.julian.aerial.data

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.media.tv.TvContract
import android.media.tv.TvContract.Channels
import android.media.tv.TvContract.Programs
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/** A live channel and what's on it now. */
data class LiveChannel(
    val id: Long,
    val number: String?,
    val name: String,
    val program: String?,
    /** The programme's artwork, else the channel's logo. */
    val imageUri: String?,
    /** How far into the programme, 0..1; null without a programme. */
    val progress: Float?,
    val appLink: String?,
    /** [imageUri] is the channel's logo, not the programme's artwork. */
    val imageIsLogo: Boolean = true,
)

/**
 * Live TV: channels from the TV's tuner and from live TV apps (Google TV's
 * free channels, Pluto, Channels DVR...), with what's on now. Preview
 * channels (the rows apps fill with suggestions) are left out.
 *
 * Needs the same READ_TV_LISTINGS access as Continue Watching: without it
 * the provider shows each app only its own channels. The provider refuses a
 * selection from apps without system access, so filtering happens here.
 */
object LiveTvRepository {
    private const val MAX_CHANNELS = 40

    fun channels(context: Context): Flow<List<LiveChannel>> = callbackFlow {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { trySend(query(context)) }
        }
        runCatching {
            resolver.registerContentObserver(Channels.CONTENT_URI, true, observer)
            resolver.registerContentObserver(Programs.CONTENT_URI, true, observer)
        }
        // Programmes end and progress moves on without the provider changing: look again every minute.
        val ticker = launch {
            while (true) {
                trySend(query(context))
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
        awaitClose {
            ticker.cancel()
            resolver.unregisterContentObserver(observer)
        }
    }.conflate().flowOn(Dispatchers.IO)

    fun launchIntent(channel: LiveChannel): Intent {
        val link = channel.appLink?.let { runCatching { Intent.parseUri(it, Intent.URI_INTENT_SCHEME) }.getOrNull() }
        return (link ?: Intent(Intent.ACTION_VIEW, TvContract.buildChannelUri(channel.id))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun query(context: Context): List<LiveChannel> {
        if (!WatchNextRepository.hasAccess(context)) return emptyList()
        return try {
            val now = System.currentTimeMillis()
            val onNow = nowPlaying(context, now)
            channelRows(context).map { ch ->
                val p = onNow[ch.id]
                ch.copy(
                    program = p?.title,
                    imageUri = p?.image ?: ch.imageUri,
                    imageIsLogo = p?.image == null,
                    progress = p?.let { ((now - it.start).toFloat() / (it.end - it.start)).coerceIn(0f, 1f) },
                )
            }
        } catch (e: Exception) {
            // SecurityException without access; some TVs' providers throw their own.
            Log.w("Aerial", "live tv not readable: ${e.message}")
            emptyList()
        }
    }

    private fun channelRows(context: Context): List<LiveChannel> {
        // (input, browsable, channel)
        val rows = mutableListOf<Triple<String?, Boolean, LiveChannel>>()
        context.contentResolver.query(Channels.CONTENT_URI, CHANNEL_COLUMNS, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.str(Channels.COLUMN_TYPE) == Channels.TYPE_PREVIEW) continue
                val id = c.long(Channels._ID) ?: continue
                val name = c.str(Channels.COLUMN_DISPLAY_NAME) ?: c.str(Channels.COLUMN_DISPLAY_NUMBER) ?: continue
                rows += Triple(
                    c.str(Channels.COLUMN_INPUT_ID), c.int(Channels.COLUMN_BROWSABLE) == 1,
                    LiveChannel(
                        id = id, number = c.str(Channels.COLUMN_DISPLAY_NUMBER), name = name, program = null,
                        imageUri = TvContract.buildChannelLogoUri(id).toString(), progress = null,
                        appLink = c.str(Channels.COLUMN_APP_LINK_INTENT_URI),
                    ),
                )
            }
        }
        // Only the system's TV app can mark channels browsable, after a scan or when you edit
        // the channel list. An input with none marked was never curated: show all of its channels.
        val curated = rows.filter { it.second }.map { it.first }.toSet()
        return rows.filter { (input, browsable) -> browsable || input !in curated }.map { it.third }
            .sortedWith(compareBy({ channelSortKey(it.number) }, { it.name.lowercase() })).take(MAX_CHANNELS)
    }

    private class OnNow(val title: String, val image: String?, val start: Long, val end: Long)

    /** What's on now, by channel: one query over every channel, limited by time. */
    private fun nowPlaying(context: Context, now: Long): Map<Long, OnNow> {
        // The parameters buildProgramsUriForChannel uses, without its channel: every channel at once.
        val uri = Programs.CONTENT_URI.buildUpon()
            .appendQueryParameter("start_time", now.toString())
            .appendQueryParameter("end_time", now.toString())
            .build()
        val found = mutableMapOf<Long, OnNow>()
        context.contentResolver.query(uri, PROGRAM_COLUMNS, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val channel = c.long(Programs.COLUMN_CHANNEL_ID) ?: continue
                val start = c.long(Programs.COLUMN_START_TIME_UTC_MILLIS) ?: continue
                val end = c.long(Programs.COLUMN_END_TIME_UTC_MILLIS) ?: continue
                if (end <= start || now !in start until end) continue
                val title = c.str(Programs.COLUMN_TITLE) ?: continue
                found[channel] = OnNow(title, c.str(Programs.COLUMN_THUMBNAIL_URI) ?: c.str(Programs.COLUMN_POSTER_ART_URI), start, end)
            }
        }
        return found
    }

    private val CHANNEL_COLUMNS = arrayOf(
        Channels._ID, Channels.COLUMN_INPUT_ID, Channels.COLUMN_TYPE, Channels.COLUMN_BROWSABLE, Channels.COLUMN_DISPLAY_NAME,
        Channels.COLUMN_DISPLAY_NUMBER, Channels.COLUMN_APP_LINK_INTENT_URI,
    )
    private val PROGRAM_COLUMNS = arrayOf(
        Programs.COLUMN_CHANNEL_ID, Programs.COLUMN_TITLE, Programs.COLUMN_START_TIME_UTC_MILLIS,
        Programs.COLUMN_END_TIME_UTC_MILLIS, Programs.COLUMN_THUMBNAIL_URI, Programs.COLUMN_POSTER_ART_URI,
    )

    private fun Cursor.idx(col: String) = getColumnIndex(col).takeIf { it >= 0 && !isNull(it) }
    private fun Cursor.str(col: String) = idx(col)?.let { getString(it) }?.takeIf { it.isNotBlank() }
    private fun Cursor.long(col: String) = idx(col)?.let { getLong(it) }
    private fun Cursor.int(col: String) = idx(col)?.let { getInt(it) }
}

/**
 * Orders channel numbers the way a remote counts: "2" before "10", and
 * "5-1" (ATSC sub-channels) or "5.1" right after "5". Unnumbered channels go last.
 */
internal fun channelSortKey(number: String?): String {
    val parts = number?.split('-', '.', ' ')?.mapNotNull { it.toIntOrNull() }.orEmpty()
    if (parts.isEmpty()) return "~"
    return parts.joinToString(".") { it.toString().padStart(6, '0') }
}
