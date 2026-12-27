package nl.julian.aerial.data

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/**
 * For sideloaded builds: is there a newer release on GitHub? F-Droid
 * installs are skipped, F-Droid updates those itself.
 */
object UpdateCheck {
    const val PAGE = "https://github.com/Gulianrdgd/aerial-tv-launcher/releases/latest"
    private const val API = "https://api.github.com/repos/Gulianrdgd/aerial-tv-launcher/releases"

    @Serializable internal data class Release(val tag_name: String, val draft: Boolean = false)

    /** The newer version's name ("0.3.0"), or null if up to date, from F-Droid, or offline. */
    suspend fun newer(context: Context, beta: Boolean): String? {
        val mine = installed(context) ?: return null
        return latest(context, beta)?.takeIf { isNewer(it, mine) }
    }

    fun installed(context: Context): String? = context.packageManager.getPackageInfo(context.packageName, 0).versionName

    /** The newest version's name, newer or not, test versions only with [beta]; null if from F-Droid or offline. */
    suspend fun latest(context: Context, beta: Boolean): String? = withContext(Dispatchers.IO) {
        if (fromFdroid(context)) return@withContext null
        runCatching {
            val conn = URL(if (beta) "$API?per_page=10" else "$API/latest").openConnection() as HttpURLConnection
            conn.connectTimeout = 5_000
            conn.readTimeout = 5_000
            val body = conn.inputStream.use { it.readBytes().decodeToString() }
            val json = Json { ignoreUnknownKeys = true }
            if (beta) newest(json.decodeFromString(body)) else json.decodeFromString<Release>(body).tag_name.removePrefix("v")
        }.onFailure { Log.w("Aerial", "update check: $it") }.getOrNull()
    }

    internal fun newest(releases: List<Release>): String? = releases.filter { !it.draft }.map { it.tag_name.removePrefix("v") }
        .reduceOrNull { a, b -> if (isNewer(b, a)) b else a }

    /** "0.10.0-beta2" is newer than "0.10.0-beta1", and older than "0.10.0". */
    private fun numbers(version: String): List<Int> {
        val parts = version.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val beta = version.substringAfter('-', "").filter(Char::isDigit).toIntOrNull()
        return List(3) { parts.getOrElse(it) { 0 } } + if ('-' in version) beta ?: 0 else Int.MAX_VALUE
    }

    internal fun isNewer(a: String, b: String): Boolean {
        val x = numbers(a)
        val y = numbers(b)
        for (i in x.indices) if (x[i] != y[i]) return x[i] > y[i]
        return false
    }

    /** The home screen asks at most once a day. */
    internal fun due(config: LauncherConfig, now: Long): Boolean =
        config.updateCheck && now - config.updateAskedAt !in 0 until DAY_MS

    /** The version to tell about in the alerts: newer than [mine], and not dismissed. */
    internal fun notice(config: LauncherConfig, mine: String): String? =
        config.updateFound?.takeIf { config.updateCheck && it != config.updateDismissed && isNewer(it, mine) }

    private const val DAY_MS = 24 * 60 * 60_000L

    private fun fromFdroid(context: Context): Boolean {
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= 30) context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            else @Suppress("DEPRECATION") context.packageManager.getInstallerPackageName(context.packageName)
        }.getOrNull()
        return installer != null && ("fdroid" in installer || installer == "com.looker.droidify")
    }
}
