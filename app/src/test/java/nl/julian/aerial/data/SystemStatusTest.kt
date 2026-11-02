package nl.julian.aerial.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemStatusTest {
    @Test
    fun ratesUseKilobytesThenMegabytes() {
        val saved = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            assertEquals("0 KB/s", formatRate(0))
            assertEquals("820 KB/s", formatRate(820_400))
            assertEquals("12.4 MB/s", formatRate(12_400_000))
            assertEquals("250 MB/s", formatRate(250_000_000))
        } finally {
            Locale.setDefault(saved)
        }
    }
}
