package nl.julian.aerial.data

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import android.util.Log
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

enum class SlowKind { Start, Freeze, NoMemory, NoMemoryOnScreen, NotResponding, Crash }

@Serializable
data class SlowMoment(val at: Long, val kind: SlowKind, val ms: Long = 0)

/**
 * When Aerial was slow: slow starts, freezes, and the times Android closed it
 * (Settings › System › Slow moments). Kept in a small file; nothing leaves the
 * TV. When it keeps happening, light mode turns itself on.
 */
object SlowLog {
    const val SLOW_START_MS = 5_000L
    const val FREEZE_MS = 2_000L
    private const val MAX = 100
    private const val DAY_MS = 24 * 60 * 60_000L
    /** This many bad moments in a day and light mode turns on. */
    private const val TOO_MANY = 3

    /** [exitsUntil]: the last time Android closed Aerial that is in here already. */
    @Serializable
    private data class Saved(val exitsUntil: Long = 0, val moments: List<SlowMoment> = emptyList())

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private fun file(context: Context) = File(context.filesDir, "slow.json")
    private fun load(context: Context) = runCatching { json.decodeFromString<Saved>(file(context).readText()) }.getOrDefault(Saved())

    /** Newest first. Call off the main thread. */
    @Synchronized
    fun read(context: Context): List<SlowMoment> = load(context).moments.sortedByDescending { it.at }

    @Synchronized
    private fun add(context: Context, moments: List<SlowMoment>, exitsUntil: Long? = null) {
        val old = load(context)
        val new = Saved(exitsUntil ?: old.exitsUntil, (old.moments + moments).sortedBy { it.at }.takeLast(MAX))
        if (new != old) runCatching { file(context).writeText(json.encodeToString(Saved.serializer(), new)) }
    }

    suspend fun note(context: Context, kind: SlowKind, ms: Long) {
        Log.w("Aerial", "slow: $kind $ms ms")
        add(context, listOf(SlowMoment(System.currentTimeMillis(), kind, ms)))
        lightenIfNeeded(context)
    }

    /** Adds the times Android closed Aerial since the last look; Android 11 and up keep the reasons. */
    suspend fun collectExits(context: Context) {
        if (Build.VERSION.SDK_INT >= 30) runCatching {
            val since = load(context).exitsUntil
            val exits = context.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(context.packageName, 0, 0).filter { it.timestamp > since }
            if (exits.isNotEmpty()) add(
                context,
                exits.mapNotNull { e -> kind(e.reason, e.importance)?.let { SlowMoment(e.timestamp, it) } },
                exits.maxOf { it.timestamp },
            )
        }
        lightenIfNeeded(context)
    }

    /** Null for an update, a force stop and the like: those aren't Aerial being slow. */
    internal fun kind(reason: Int, importance: Int): SlowKind? = when (reason) {
        ApplicationExitInfo.REASON_LOW_MEMORY ->
            if (importance <= RunningAppProcessInfo.IMPORTANCE_FOREGROUND) SlowKind.NoMemoryOnScreen else SlowKind.NoMemory
        ApplicationExitInfo.REASON_ANR -> SlowKind.NotResponding
        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> SlowKind.Crash
        else -> null
    }

    /**
     * Whether this TV can't keep up: several freezes or closings in a day. Not
     * counted: slow starts, crashes, and being closed behind another app, which
     * is how a TV normally makes room. [updated]: an earlier version's don't count.
     */
    internal fun tooMany(moments: List<SlowMoment>, now: Long, updated: Long): Boolean =
        moments.count { it.at in maxOf(now - DAY_MS, updated)..now && it.kind in BAD } >= TOO_MANY

    private val BAD = setOf(SlowKind.Freeze, SlowKind.NoMemoryOnScreen, SlowKind.NotResponding)

    private suspend fun lightenIfNeeded(context: Context) {
        val store = ConfigStore.get(context)
        val config = store.config.first()
        if (config.lightMode != LightMode.Auto || config.isLight(context)) return
        if (tooMany(read(context), System.currentTimeMillis(), updatedAt(context))) {
            store.update { it.copy(struggles = true, strugglesNotice = true) }
        }
    }

    fun updatedAt(context: Context): Long = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime

    /**
     * Whether Android compiled this version of Aerial; without that everything is
     * slower. It's in the header of the compiled file, next to the app. Null when
     * the TV doesn't say, and for debug builds. Call off the main thread.
     */
    fun compiled(context: Context): Boolean? {
        val app = context.applicationInfo
        if (app.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) return null
        val abi = (if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS).firstOrNull() ?: return null
        val folder = when (abi) { "arm64-v8a" -> "arm64"; "armeabi-v7a", "armeabi" -> "arm"; else -> abi }
        return runCatching {
            File(File(app.sourceDir).parentFile, "oat/$folder/base.odex").inputStream().use { input ->
                val head = ByteArray(HEADER_BYTES)
                var n = 0
                while (n < head.size) { val read = input.read(head, n, head.size - n); if (read < 0) break; n += read }
                compiled(String(head, 0, n, Charsets.ISO_8859_1))
            }
        }.getOrNull()
    }

    internal fun compiled(header: String): Boolean? {
        val key = "compiler-filter\u0000"
        val at = header.indexOf(key).takeIf { it >= 0 } ?: return null
        return header.substring(at + key.length).substringBefore('\u0000') in COMPILED
    }

    private val COMPILED = setOf("speed-profile", "speed", "space-profile", "space", "everything-profile", "everything")
    private const val HEADER_BYTES = 64 * 1024
}
