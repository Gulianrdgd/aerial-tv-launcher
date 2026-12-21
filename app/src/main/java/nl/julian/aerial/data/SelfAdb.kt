package nl.julian.aerial.data

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.File
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.cert.Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.julian.aerial.media.LauncherListenerService
import nl.julian.aerial.remote.RemoteButtonsService

/** One step of the setup and how it went; [note] says why when it didn't. */
data class SetupStep(val name: String, val ok: Boolean, val note: String? = null)

/**
 * Setup without a computer: what the README does with adb from a computer,
 * done by Aerial itself over the TV's network debugging (127.0.0.1:5555).
 * The TV asks "Allow debugging?" first. Only these fixed commands run, then
 * the connection closes. Wireless debugging (Android 11's pairing code) is a
 * different route and isn't used.
 */
object SelfAdb {
    private const val PORT = 5555
    /** Printed after every command, so Aerial knows it's done. */
    private const val END = "__AERIAL_END__"
    /** Stock home screens that keep taking Home back, by package. */
    private val STOCK_LAUNCHERS = listOf("com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx")

    /** Whether the TV still accepts debugging over the network. */
    suspend fun debuggingOn(): Boolean = withContext(Dispatchers.IO) {
        runCatching { Socket().use { it.connect(InetSocketAddress("127.0.0.1", PORT), 500) } }.isSuccess
    }

    /** Connects, runs the setup, disconnects. Takes as long as it takes someone to press Allow (up to 2 minutes). */
    suspend fun setUp(context: Context, switchOffStock: Boolean, remoteButtons: Boolean): Result<List<SetupStep>> = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        runCatching {
            val manager = manager(app)
            try {
                try {
                    // False: the question was cancelled, or went unanswered for two minutes.
                    if (!manager.connect("127.0.0.1", PORT) && !manager.isConnected) error("The TV didn't allow it. Try again and choose Allow.")
                } catch (e: ConnectException) {
                    throw IllegalStateException("Network debugging is off. Turn it on in Developer options, then try again.", e)
                }
                fun shell(command: String): String = manager.openStream("shell:$command 2>&1; echo $END").use { stream ->
                    // Read until the end marker, not until the stream ends: libadb-android 3.1.1 can miss
                    // the TV closing a stream and then waits forever (or reports "Stream closed").
                    val input = stream.openInputStream()
                    val out = StringBuilder()
                    val buffer = ByteArray(4096)
                    while (END !in out) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.append(String(buffer, 0, n, Charsets.UTF_8))
                    }
                    out.toString().substringBefore(END).trim()
                }

                buildList {
                    val listener = "${app.packageName}/${LauncherListenerService::class.java.name}"
                    val granted = shell("cmd notification allow_listener $listener")
                    add(SetupStep("Now Playing & notifications", granted.isEmpty(), granted.ifEmpty { null }))

                    if (remoteButtons) {
                        val service = "${app.packageName}/${RemoteButtonsService::class.java.name}"
                        val on = shell("settings get secure enabled_accessibility_services")
                        shell("settings put secure enabled_accessibility_services '${withService(on, service)}'")
                        val out = shell("settings put secure accessibility_enabled 1")
                        val ok = RemoteButtonsService.isEnabled(app)
                        add(SetupStep("Remote buttons", ok, out.takeIf { !ok && it.isNotEmpty() }))
                    }

                    if (switchOffStock) {
                        val installed = shell("pm list packages -e").lines().map { it.removePrefix("package:").trim() }.toSet()
                        STOCK_LAUNCHERS.filter { it in installed }.forEach { pkg ->
                            val out = shell("pm disable-user --user 0 $pkg")
                            add(SetupStep("Switch off $pkg", "disabled" in out, out.takeUnless { "disabled" in it }))
                        }
                        val home = shell("cmd package set-home-activity ${app.packageName}/.MainActivity")
                        add(SetupStep("Aerial as the Home app", home.contains("Success", ignoreCase = true), home.takeUnless { it.contains("Success", ignoreCase = true) }))
                    }

                    // Last: compiling can take a minute, and everything above is done by then.
                    val compiled = shell("cmd package compile -m speed -f ${app.packageName}")
                    add(SetupStep("Compile Aerial for speed", compiled.contains("Success", ignoreCase = true), compiled.takeUnless { it.contains("Success", ignoreCase = true) }))
                }
            } finally {
                runCatching { manager.close() }
            }
        }
    }

    /** [enabled] (the setting's value, "null" when it was never set) with [service] added; other services stay on. */
    internal fun withService(enabled: String, service: String): String =
        (enabled.split(':').filter { it.isNotBlank() && it != "null" } + service).distinct().joinToString(":")

    private fun manager(context: Context): AbsAdbConnectionManager {
        val (private, public) = keys(context)
        return object : AbsAdbConnectionManager() {
            override fun getPrivateKey(): PrivateKey = private
            override fun getCertificate(): Certificate = PublicKeyOnly(public)
            override fun getDeviceName(): String = "Aerial"
        }.apply {
            setApi(Build.VERSION.SDK_INT)
            // Time to find the remote and press Allow.
            setTimeout(2, TimeUnit.MINUTES)
        }
    }

    /** Aerial's adb key, kept in its private storage so the TV can remember it ("Always allow"). */
    private fun keys(context: Context): Pair<PrivateKey, PublicKey> {
        val dir = File(context.filesDir, "adb").apply { mkdirs() }
        val private = File(dir, "key")
        val public = File(dir, "key.pub")
        if (!private.exists() || !public.exists()) {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            private.writeBytes(pair.private.encoded)
            public.writeBytes(pair.public.encoded)
        }
        val rsa = KeyFactory.getInstance("RSA")
        return rsa.generatePrivate(PKCS8EncodedKeySpec(private.readBytes())) to rsa.generatePublic(X509EncodedKeySpec(public.readBytes()))
    }

    /** Network debugging only needs the public key; a real certificate is for Wireless debugging's TLS. */
    private class PublicKeyOnly(private val key: PublicKey) : Certificate("X.509") {
        override fun getEncoded(): ByteArray = key.encoded
        override fun verify(key: PublicKey) = Unit
        override fun verify(key: PublicKey, sigProvider: String) = Unit
        override fun toString() = "public key only"
        override fun getPublicKey(): PublicKey = key
    }
}
