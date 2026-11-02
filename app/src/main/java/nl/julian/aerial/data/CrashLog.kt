package nl.julian.aerial.data

import android.content.Context
import android.os.Build
import java.io.File
import java.net.URLEncoder

/** A crash saved on the TV, to offer as a report on the next start. */
data class Crash(val version: String, val android: Int, val device: String, val trace: String)

/**
 * Crash reports without a server: a crash is written to a file, and the
 * next start offers to report it as a GitHub issue (see CrashNotice). Nothing
 * leaves the TV unless someone scans the code.
 */
object CrashLog {
    private const val FILE = "crash.txt"
    private const val ISSUES = "https://github.com/Gulianrdgd/aerial-tv-launcher/issues/new"
    /** Longer links make a QR code too dense to scan from the sofa. */
    private const val MAX_URL = 1500

    /** Keeps the first crash until it's been dealt with; Android still shows its own dialog after. */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val file = File(app.filesDir, FILE)
                if (!file.exists()) {
                    val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"
                    file.writeText(
                        "$version\n${Build.VERSION.SDK_INT}\n${Build.MANUFACTURER} ${Build.MODEL}\n" +
                            "thread ${thread.name}\n" + error.stackTraceToString().take(20_000)
                    )
                }
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The crash from last time, if it hasn't been reported or dismissed. Call off the main thread. */
    fun pending(context: Context): Crash? = runCatching {
        val lines = File(context.filesDir, FILE).takeIf { it.exists() }?.readLines() ?: return null
        Crash(lines[0], lines[1].toInt(), lines[2], lines.drop(3).joinToString("\n"))
    }.getOrNull()

    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
    }

    /** Server addresses and IPs out of the report: it ends up in a public issue. */
    internal fun scrub(text: String): String = text
        .replace(Regex("""\b[a-z][a-z0-9+.-]*://[^\s"')]+""", RegexOption.IGNORE_CASE), "<url>")
        .replace(Regex("""\b\d{1,3}(\.\d{1,3}){3}(:\d+)?\b"""), "<ip>")

    /** The exception and as much of the stack as fits a scannable code; Aerial's own frames first. */
    internal fun summary(crash: Crash, maxFrames: Int = Int.MAX_VALUE): String {
        val lines = scrub(crash.trace).lines().filter { it.isNotBlank() }
        val thread = lines.firstOrNull { it.startsWith("thread ") }
        val rest = lines.filterNot { it.startsWith("thread ") }
        fun frame(line: String) = line.trimStart().let { it.startsWith("at ") || it.startsWith("...") }
        // The exception, and the cause at the bottom of the chain: usually the one that explains it.
        val messages = rest.filterNot(::frame)
        val head = listOfNotNull(messages.firstOrNull(), messages.lastOrNull { it.startsWith("Caused by") }).distinct()
        val frames = rest.filter { it.trimStart().startsWith("at ") }
        val ours = frames.filter { "nl.julian.aerial" in it }
        val picked = (frames.take(3) + ours).distinct().take(maxFrames)
        return (head + picked.map { "  " + it.trim() } + listOfNotNull(thread)).joinToString("\n")
    }

    /** A new-issue link with the title and details filled in. */
    fun issueUrl(crash: Crash): String {
        fun url(frames: Int): String {
            val title = "Crash: " + scrub(crash.trace.lineSequence().drop(1).firstOrNull().orEmpty()).take(80)
            val body = "Aerial ${crash.version}, Android ${crash.android}, ${crash.device}\n\n```\n${summary(crash, frames)}\n```\n\nWhat were you doing when it happened?\n"
            return "$ISSUES?title=${enc(title)}&body=${enc(body)}"
        }
        return (12 downTo 1).map(::url).firstOrNull { it.length <= MAX_URL } ?: url(0)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
