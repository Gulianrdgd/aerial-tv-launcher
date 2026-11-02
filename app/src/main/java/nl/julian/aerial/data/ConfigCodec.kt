package nl.julian.aerial.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Reads and writes the settings so that no version of Aerial can wipe them.
 *
 * A file from a newer (or older) version can hold a value this one doesn't
 * know, such as a home section added later. Strict decoding would fail on
 * it and the settings would fall back to defaults, to be saved over the
 * real ones with the next change. Instead, every setting that reads is kept,
 * unknown values fall back to their defaults one by one, and settings this
 * version doesn't know at all are written back untouched, so they're still
 * there after an update.
 */
internal object ConfigCodec {
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val serializer = LauncherConfig.serializer()
    private val known by lazy { (0 until serializer.descriptor.elementsCount).map(serializer.descriptor::getElementName).toSet() }

    /** The stored text as a JSON object; null if it isn't one (a damaged file). */
    fun parse(text: String): JsonObject? = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()

    /** The settings in [text]; null only if it isn't a settings file at all. */
    fun decode(text: String): LauncherConfig? = parse(text)?.let(::decode)

    fun decode(obj: JsonObject): LauncherConfig {
        runCatching { return json.decodeFromJsonElement(serializer, obj) }
        val kept = obj.mapNotNull { (key, value) -> salvage(key, value)?.let { key to it } }.toMap()
        return runCatching { json.decodeFromJsonElement(serializer, JsonObject(kept)) }.getOrDefault(LauncherConfig())
    }

    /** [config] as stored, with the settings from [previous] this version doesn't know carried over. */
    fun encode(config: LauncherConfig, previous: JsonObject?): String {
        val fresh = json.encodeToJsonElement(serializer, config).jsonObject
        val foreign = previous.orEmpty().filterKeys { it !in known }
        return JsonObject(fresh + foreign).toString()
    }

    private fun fits(key: String, value: JsonElement) =
        runCatching { json.decodeFromJsonElement(serializer, JsonObject(mapOf(key to value))) }.isSuccess

    /** [value] if it reads; else a list or map without the entries that don't; else nothing. */
    private fun salvage(key: String, value: JsonElement): JsonElement? {
        if (fits(key, value)) return value
        val partial = when (value) {
            is JsonArray -> JsonArray(value.filter { fits(key, JsonArray(listOf(it))) })
            is JsonObject -> JsonObject(value.filter { (k, v) -> fits(key, JsonObject(mapOf(k to v))) })
            else -> return null
        }
        return partial.takeIf { fits(key, it) }
    }
}
