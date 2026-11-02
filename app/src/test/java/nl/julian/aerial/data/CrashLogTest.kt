package nl.julian.aerial.data

import java.net.URLDecoder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {
    private val trace = buildString {
        append("thread main\n")
        append("java.lang.IllegalStateException: Couldn't reach https://jelly.example.com:8096/Items and 192.168.1.5:2283\n")
        repeat(40) { append("\tat androidx.compose.runtime.Thing.method$it(Thing.kt:$it)\n") }
        append("\tat nl.julian.aerial.data.JellyfinRepository.fetch(JellyfinRepository.kt:88)\n")
        repeat(40) { append("\tat android.os.Looper.loop$it(Looper.java:$it)\n") }
        append("Caused by: java.net.SocketTimeoutException: timeout\n")
        append("\tat okhttp3.Call.execute(Call.kt:1)\n")
        append("\t... 12 more\n")
    }
    private val crash = Crash("0.7.0", 34, "Google Chromecast", trace)

    @Test
    fun serverAddressesNeverReachTheReport() {
        val url = CrashLog.issueUrl(crash)
        val text = URLDecoder.decode(url, "UTF-8")
        assertFalse(text, "jelly.example.com" in text)
        assertFalse(text, "192.168.1.5" in text)
        assertTrue(text, "<url>" in text && "<ip>" in text)
    }

    @Test
    fun theLinkStaysShortEnoughToScanAndKeepsAerialsOwnFrame() {
        val url = CrashLog.issueUrl(crash)
        assertTrue(url.length <= 1500)
        val text = URLDecoder.decode(url, "UTF-8")
        assertTrue(text, "JellyfinRepository.fetch" in text)
        assertTrue(text, "Aerial 0.7.0, Android 34, Google Chromecast" in text)
        assertTrue(text, "title=Crash: java.lang.IllegalStateException" in text)
        assertTrue(text, "Caused by: java.net.SocketTimeoutException: timeout" in text)
    }
}
