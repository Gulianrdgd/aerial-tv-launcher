package nl.julian.aerial.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads a release from GitHub and hands it to Android's installer, which
 * asks before it installs. Android itself refuses an APK that isn't Aerial or
 * is signed with another key than the one installed.
 */
object UpdateInstall {
    private const val ACTION = "nl.julian.aerial.UPDATE_STATUS"
    private const val RELEASES = "https://github.com/Gulianrdgd/aerial-tv-launcher/releases/download"

    /** Android's "install unknown apps" switch for Aerial. */
    fun allowed(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun permissionIntent(context: Context) =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    /** Returns once Android has the update and asks to install it; [onFailed] if that then doesn't work out. */
    suspend fun start(context: Context, version: String, onProgress: (Int) -> Unit, onFailed: () -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val installer = app.packageManager.packageInstaller
            var id = -1
            try {
                val conn = open("$RELEASES/v$version/aerial.apk")
                val size = conn.contentLengthLong
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(app.packageName)
                id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    session.openWrite("aerial.apk", 0, size).use { out ->
                        conn.inputStream.use { input ->
                            val buffer = ByteArray(64 * 1024)
                            var done = 0L
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                ensureActive()
                                out.write(buffer, 0, n)
                                done += n
                                if (size > 0) onProgress((done * 100 / size).toInt())
                            }
                            check(size <= 0 || done == size) { "Got $done of $size bytes" }
                        }
                        session.fsync(out)
                    }
                    profile(version)?.let { bytes ->
                        // Named after the APK, or Android doesn't take it.
                        session.openWrite("aerial.dm", 0, bytes.size.toLong()).use { it.write(bytes); session.fsync(it) }
                    }
                    listen(app, onFailed)
                    // Mutable: the installer adds its answer to it.
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    session.commit(PendingIntent.getBroadcast(app, id, Intent(ACTION).setPackage(app.packageName), flags).intentSender)
                }
                true
            } catch (e: Exception) {
                Log.w("Aerial", "update: ${e.message}")
                if (id >= 0) runCatching { installer.abandonSession(id) }
                ensureActive()
                false
            }
        }

    /**
     * The release's list of code to compile while installing. Without it Aerial runs uncompiled, so
     * slower, until Android gets round to it. Null if there is none: the update works without.
     */
    private fun profile(version: String): ByteArray? {
        val api = if (Build.VERSION.SDK_INT >= 31) 31 else if (Build.VERSION.SDK_INT >= 28) 28 else return null
        return runCatching { open("$RELEASES/v$version/aerial-api$api.dm").inputStream.use { it.readBytes() } }
            .onFailure { Log.w("Aerial", "update profile: $it") }.getOrNull()
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
    }

    /** Opens Android's question when the installer asks for it. A successful update ends this process. */
    private fun listen(app: Context, onFailed: () -> Unit) {
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    val ask = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    if (runCatching { app.startActivity(ask!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
                }
                app.unregisterReceiver(this)
                if (status != PackageInstaller.STATUS_SUCCESS) {
                    Log.w("Aerial", "update: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                    onFailed()
                }
            }
        }, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
    }
}
