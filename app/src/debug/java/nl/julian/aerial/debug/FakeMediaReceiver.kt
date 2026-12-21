package nl.julian.aerial.debug

import nl.julian.aerial.data.ConfigStore
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json
import kotlinx.coroutines.runBlocking
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ContentUris
import android.content.ContentValues
import android.media.tv.TvContract
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.SystemClock

/**
 * Debug builds only: test hooks for an emulator. Actions: play, pause, stop
 * (a fake playing track for Now Playing) and input-on / input-off (the fake
 * TV input for the input switcher), and set-config (any setting, by key).
 */
class FakeMediaReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "play" -> session(context).apply { isActive = true; setState(this, playing = true) }
            "pause" -> session?.let { setState(it, playing = false) }
            "stop" -> { session?.release(); session = null }
            "input-on", "input-off" -> context.packageManager.setComponentEnabledSetting(
                ComponentName(context, FakeTvInputService::class.java),
                if (intent.action == "input-on") PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
            // Fake live channels with what's on now, for the Live TV row (needs input-on first).
            "channels-on" -> addChannels(context)
            // Your own artwork from a link, as the Artwork panel does: -a artwork --es pkg <package> --es url <link>
            "artwork" -> runBlocking {
                val pkg = intent.getStringExtra("pkg") ?: return@runBlocking
                nl.julian.aerial.data.Artwork.save(context, pkg, intent.getStringExtra("url").orEmpty())
                    .onSuccess { ConfigStore.get(context).update { it.copy(artwork = it.artwork + pkg) } }
                    .onFailure { android.util.Log.w("Aerial", "artwork: ${it.message}") }
            }
            // Setup without a computer, as the Settings page runs it: -a adb-setup [--ez stock true] switches off the stock home screen too.
            "adb-setup" -> Thread {
                runBlocking { nl.julian.aerial.data.SelfAdb.setUp(context, switchOffStock = intent.getBooleanExtra("stock", false), remoteButtons = intent.getBooleanExtra("remote", false)) }
                    .onSuccess { steps -> steps.forEach { android.util.Log.i("AerialAdb", "${if (it.ok) "OK" else "FAILED"} ${it.name} ${it.note.orEmpty()}") } }
                    .onFailure { android.util.Log.w("AerialAdb", "setup failed: ${it.message}") }
            }.start()
            // A crash on purpose, to try the crash report on the next start.
            "crash" -> throw IllegalStateException("Test crash talking to http://192.168.1.5:8096/Users/abc")
            "channels-off" -> context.contentResolver.delete(TvContract.Channels.CONTENT_URI, null, null)
            // am broadcast ... -a set-config --es key glass --es value Frosted
            "set-config" -> runBlocking {
                val store = ConfigStore.get(context)
                val raw = intent.getStringExtra("value") ?: return@runBlocking
                val value = if (raw.startsWith("[") || raw.startsWith("{")) Json.parseToJsonElement(raw)
                else raw.toBooleanStrictOrNull()?.let { JsonPrimitive(it) }
                    ?: raw.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(raw)
                val cfg = Json.parseToJsonElement(store.export()).jsonObject
                store.import(JsonObject(cfg + (intent.getStringExtra("key")!! to value)).toString())
            }
        }
    }

    private fun addChannels(context: Context) {
        val resolver = context.contentResolver
        resolver.delete(TvContract.Channels.CONTENT_URI, null, null)
        val input = TvContract.buildInputId(ComponentName(context, FakeTvInputService::class.java))
        val now = System.currentTimeMillis()
        listOf("1" to "NPO 1", "2" to "NPO 2", "10" to "Test Channel", "5-1" to "Sub channel").forEachIndexed { i, (number, name) ->
            val channel = resolver.insert(TvContract.Channels.CONTENT_URI, ContentValues().apply {
                put(TvContract.Channels.COLUMN_INPUT_ID, input)
                put(TvContract.Channels.COLUMN_TYPE, TvContract.Channels.TYPE_DVB_T2)
                put(TvContract.Channels.COLUMN_DISPLAY_NUMBER, number)
                put(TvContract.Channels.COLUMN_DISPLAY_NAME, name)
                put(TvContract.Channels.COLUMN_SEARCHABLE, 1)
            }) ?: return
            val id = ContentUris.parseId(channel)
            runCatching {
                resolver.openOutputStream(TvContract.buildChannelLogoUri(id))?.use { art(i).compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            // The last channel has nothing on, to show the plain channel card.
            if (i < 3) resolver.insert(TvContract.Programs.CONTENT_URI, ContentValues().apply {
                put(TvContract.Programs.COLUMN_CHANNEL_ID, id)
                put(TvContract.Programs.COLUMN_TITLE, listOf("Journaal", "Het Klokhuis", "Nature Now")[i])
                put(TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS, now - (i + 1) * 10 * 60_000L)
                put(TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS, now + 30 * 60_000L)
            })
        }
    }

    companion object {
        private var session: MediaSession? = null
        private var position = 64_000L
        private var track = 0
        private val TRACKS = listOf("Off The Knob" to "Marlon Craft", "Night Drive" to "Aerial Test")

        private fun session(context: Context): MediaSession = session ?: MediaSession(context, "fake").also { s ->
            s.setCallback(object : MediaSession.Callback() {
                override fun onPlay() = setState(s, playing = true)
                override fun onPause() = setState(s, playing = false)
                override fun onSkipToNext() { track = (track + 1) % TRACKS.size; position = 0; setMeta(s); setState(s, true) }
                override fun onSkipToPrevious() { position = 0; setState(s, true) }
            })
            setMeta(s)
            session = s
        }

        private fun setMeta(s: MediaSession) {
            val (title, artist) = TRACKS[track]
            s.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, 214_000L)
                    .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art(track))
                    .build()
            )
        }

        private fun setState(s: MediaSession, playing: Boolean) {
            s.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(
                        PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS
                    )
                    .setState(
                        if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                        position, 1f, SystemClock.elapsedRealtime(),
                    )
                    .build()
            )
        }

        private fun art(seed: Int): Bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).also {
            val colors = if (seed == 0) intArrayOf(0xFFE8503A.toInt(), 0xFF7A1F4A.toInt())
            else intArrayOf(0xFF2A6BE8.toInt(), 0xFF1B2448.toInt())
            Canvas(it).drawRect(0f, 0f, 256f, 256f, Paint().apply {
                shader = LinearGradient(0f, 0f, 256f, 256f, colors[0], colors[1], Shader.TileMode.CLAMP)
            })
        }
    }
}
