package nl.julian.aerial.wallpaper

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import nl.julian.aerial.data.VideoQuality

/**
 * [kind] is the scenery: city, nature, water (underwater), space, or "" (neither, e.g. a fireplace).
 * [time] is "day", "night", or "" for clips that suit any time (underwater, fireplaces).
 * [uri] (1080p) also identifies the clip; [uri4k] and [uriHdr] are Apple's 4K HEVC versions, where there are any.
 * [uriHevc] is Apple's 1080p in 10-bit HEVC, over a third smaller; empty when this TV can't decode that in hardware.
 */
data class Aerial(
    val title: String,
    val uri: String,
    val kind: String = "",
    val time: String = "",
    val uri4k: String = "",
    val uriHdr: String = "",
    /** Apple's captions for where the camera is: seconds into the clip to caption, in order. */
    val places: List<Pair<Int, String>> = emptyList(),
    /** One of your own photos (a still image), not a video. */
    val photo: Boolean = false,
    /** From the TV's own storage (a content:// URI): played directly, not cached. */
    val local: Boolean = false,
    val uriHevc: String = "",
    /** How big each version is, by its address. */
    val sizes: Map<String, Long> = emptyMap(),
) {
    /** The caption for [seconds] into the clip, if the clip has any. */
    fun placeAt(seconds: Int): String? = places.lastOrNull { it.first <= seconds }?.second

    /** The file to play at [quality]; clips without a 4K version play in 1080p. */
    fun stream(quality: VideoQuality): String = when (quality) {
        VideoQuality.Hdr -> uriHdr.ifEmpty { uri4k }.ifEmpty { hd }
        VideoQuality.UHD -> uri4k.ifEmpty { hd }
        else -> hd
    }

    private val hd get() = uriHevc.ifEmpty { uri }

    /** Whether the version for [quality] can be on disk whole, with [room] bytes for all clips. */
    fun fits(quality: VideoQuality, room: Long) = photo || local || (sizes[stream(quality)] ?: 0) <= room
}

/**
 * The bundled aerial manifest: 289 1080p H.264 clips (Apple, Amazon Fire TV,
 * community). Manifest from couchy-launcher (GPL-3.0, see NOTICE).
 */
object Aerials {
    @Serializable
    private data class Poi(val s: Int, val c: String)

    @Serializable
    private data class Entry(val t: String = "", val u: String, val k: String = "", val d: String = "", val s4: String = "", val h4: String = "", val p: List<Poi> = emptyList(), val h: String = "", val m: List<Long> = emptyList())

    /** The clips once [load] is done; null before. */
    @Volatile
    var cache: List<Aerial>? = null
        private set

    /** Parses the manifest the first time (slow: call off the main thread). */
    @Synchronized
    fun load(context: Context): List<Aerial> = cache ?: runCatching {
        val hevc = AerialMedia.decodesHevc10()
        val json = context.assets.open("aerials.json").bufferedReader().use { it.readText() }
        Json { ignoreUnknownKeys = true }.decodeFromString<List<Entry>>(json)
            // Amazon's "… Motion" pieces are abstract motion art, not aerial footage.
            .filterNot { it.t.endsWith(" Motion") }
            .map {
                Aerial(
                    it.t, it.u, it.k, it.d, it.s4, it.h4, it.p.map { p -> p.s to p.c },
                    uriHevc = if (hevc) it.h else "",
                    // "m" is in MB, in this order.
                    sizes = listOf(it.u, it.h, it.s4, it.h4).zip(it.m) { uri, mb -> uri to mb * 1024 * 1024 }.toMap(),
                )
            }
    }.getOrDefault(emptyList()).also { cache = it }
}

/**
 * Shuffle bag: every clip plays once before any repeats, and a clip never
 * plays twice in a row across refills.
 */
class AerialQueue(private val all: List<Aerial>) {
    private companion object {
        /** Fewer clips than this on disk would repeat too soon. */
        const val MIN_ON_DISK = 3
    }

    private val upcoming = ArrayDeque<Aerial>()
    private var last: Aerial? = null
    /** What has played, the longest ago first. */
    private val played = mutableListOf<Aerial>()

    private fun refill() {
        val bag = all.shuffled().toMutableList()
        if (bag.size > 1 && bag.first() == last) bag.add(bag.removeAt(0))
        upcoming.addAll(bag)
    }

    /** Moves the first clip matching [prefer] to the front (e.g. one already cached). */
    fun preferFirst(prefer: (Aerial) -> Boolean) {
        if (upcoming.isEmpty()) refill()
        val hit = upcoming.firstOrNull(prefer) ?: return
        upcoming.remove(hit)
        upcoming.addFirst(hit)
    }

    /** If the next clip would have to be downloaded, plays the one [onDisk] from longest ago in its place. */
    fun replay(onDisk: Set<Aerial>) {
        if (onDisk.size < MIN_ON_DISK) return
        val next = peek()
        if (next.photo || next.local || next in onDisk) return
        val again = onDisk.filter { it != last }.shuffled().minBy { played.indexOf(it) }
        upcoming.removeFirst()
        upcoming.remove(again)
        upcoming.addFirst(again)
    }

    /** The clips that can be on disk. */
    val streamed: List<Aerial> get() = all.distinct().filter { !it.photo && !it.local }

    operator fun contains(clip: Aerial) = clip in all

    fun next(): Aerial {
        if (upcoming.isEmpty()) refill()
        return upcoming.removeFirst().also {
            last = it
            played.remove(it)
            played.add(it)
        }
    }

    /** The clip [next] will return. */
    fun peek(): Aerial {
        if (upcoming.isEmpty()) refill()
        return upcoming.first()
    }
}
