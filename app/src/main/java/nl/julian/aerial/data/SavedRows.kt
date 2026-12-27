package nl.julian.aerial.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The home screen's rows as they were last, so a start shows them at once
 * instead of waiting for the TV's list or a server. In the cache folder:
 * artwork addresses can hold a server's token, and that isn't backed up.
 */
object SavedRows {
    /** [owner] tells accounts apart: one server's row never shows for another. */
    @Serializable
    private data class Saved(val owner: Int, val items: List<WatchNextItem>)

    private val json = Json { ignoreUnknownKeys = true }
    private val last = ConcurrentHashMap<String, Saved>()

    private fun file(context: Context, name: String) = File(File(context.cacheDir, "rows"), "$name.json")

    /** Null if there is none. Call off the main thread. */
    fun read(context: Context, name: String, owner: Int = 0): List<WatchNextItem>? {
        val saved = last[name]
            ?: runCatching { json.decodeFromString<Saved>(file(context, name).readText()) }.getOrNull()?.also { last[name] = it }
        return saved?.takeIf { it.owner == owner }?.items
    }

    /** Only writes when something changed: apps update their rows all the time. Call off the main thread. */
    fun save(context: Context, name: String, items: List<WatchNextItem>, owner: Int = 0) {
        val saved = Saved(owner, items)
        if (last.put(name, saved) == saved) return
        runCatching {
            val file = file(context, name)
            file.parentFile?.mkdirs()
            // Written beside it first: the TV can lose power halfway.
            val part = File(file.path + ".part")
            part.writeText(json.encodeToString(Saved.serializer(), saved))
            part.renameTo(file)
        }
    }
}
