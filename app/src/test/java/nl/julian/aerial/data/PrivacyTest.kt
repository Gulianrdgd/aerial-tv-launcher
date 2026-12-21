package nl.julian.aerial.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyTest {
    private val now = 1_800_000_000_000L

    @Test
    fun theFifthWrongPinStartsAWait() {
        var config = LauncherConfig(kidsPin = "1234")
        repeat(4) { config = config.wrongPin(now) }
        assertEquals(0, config.pinWaitMinutes(now))
        config = config.wrongPin(now)
        assertEquals(5, config.pinWaitMinutes(now))
        assertEquals(1, config.pinWaitMinutes(now + 5 * 60_000L - 1))
        assertEquals(0, config.pinWaitMinutes(now + 5 * 60_000L))
        // A clock set back a day doesn't make it a day.
        assertEquals(0, config.pinWaitMinutes(now - 86_400_000L))
        // Then five more tries, not one.
        assertEquals(0, config.wrongPin(now + 5 * 60_000L).pinWaitMinutes(now + 5 * 60_000L))
    }

    @Test
    fun guestsSeeNothingPersonal() {
        val mine = LauncherConfig(
            guestMode = true, hiddenSections = emptySet(), topShelf = true, ownMedia = OwnMedia.Only,
            links = listOf("https://example.com/a.jpg"), eveningFirst = HomeSection.WatchNext, morningFirst = HomeSection.Apps,
        )
        val shown = mine.forGuests()
        listOf(8, 14, 20).forEach { hour ->
            assertTrue(shown.sectionsAt(hour).none { it in setOf(HomeSection.WatchNext, HomeSection.Jellyfin, HomeSection.Plex, HomeSection.Recent) })
        }
        assertEquals(HomeSection.Apps, shown.sectionsAt(8).first())
        assertFalse(shown.topShelf)
        assertEquals(OwnMedia.Off, shown.ownMedia)
        assertTrue(shown.links.isEmpty())
        assertNull(shown.immich)
        assertEquals(mine.copy(guestMode = false), mine.copy(guestMode = false).forGuests())
    }

    @Test
    fun theGuestTileIsOffUntilTurnedOnAndAlwaysThereInGuestMode() {
        assertFalse(QuickTileKind.Guest in LauncherConfig().quickTiles)
        assertTrue(QuickTileKind.Guest in LauncherConfig(guestTile = true).quickTiles)
        assertTrue(QuickTileKind.Guest in LauncherConfig(guestMode = true).quickTiles)
    }
}
