package nl.julian.aerial.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckTest {
    private val day = 24 * 60 * 60_000L
    private val found = LauncherConfig(updateFound = "0.10.0")

    @Test
    fun asksOnceADay() {
        val asked = LauncherConfig(updateAskedAt = 5 * day)
        assertFalse(UpdateCheck.due(asked, 6 * day - 1))
        assertTrue(UpdateCheck.due(asked, 6 * day))
        // The TV's clock was ahead when it last asked.
        assertTrue(UpdateCheck.due(asked, 4 * day))
        assertFalse(UpdateCheck.due(asked.copy(updateCheck = false), 9 * day))
    }

    @Test
    fun tellsOfNewerVersionsOnly() {
        assertEquals("0.10.0", UpdateCheck.notice(found, "0.9.3"))
        assertNull(UpdateCheck.notice(found, "0.10.0"))
        assertNull(UpdateCheck.notice(found.copy(updateCheck = false), "0.9.3"))
    }

    @Test
    fun dismissedUntilTheNextVersion() {
        val dismissed = found.copy(updateDismissed = "0.10.0")
        assertNull(UpdateCheck.notice(dismissed, "0.9.3"))
        assertEquals("0.10.1", UpdateCheck.notice(dismissed.copy(updateFound = "0.10.1"), "0.9.3"))
    }
}
