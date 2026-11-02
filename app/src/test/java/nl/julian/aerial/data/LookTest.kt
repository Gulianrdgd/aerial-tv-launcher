package nl.julian.aerial.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    @Test
    fun aReadyLookKeepsTextSizeAndShowsAsChosen() {
        val cinema = READY_LOOKS.first { it.name == "Cinema" }.look
        val config = LauncherConfig(textSize = 120, highContrast = true, kidsPin = "1234").withReadyLook(cinema)
        assertEquals(120, config.textSize)
        assertTrue(config.highContrast)
        assertEquals("1234", config.kidsPin)
        assertTrue(config.look().sameAs(cinema))
    }

    @Test
    fun theReadyLooksAreAllDifferent() {
        assertEquals(READY_LOOKS.size, READY_LOOKS.map { it.look }.toSet().size)
    }
}
