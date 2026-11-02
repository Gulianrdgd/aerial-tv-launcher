package nl.julian.aerial.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    @Test
    fun noCaseNoAccents() {
        assertEquals(3, Search.score("Pokémon GO", "poke"))
        assertEquals(2, Search.score("Pokémon GO", "go"))
    }

    @Test
    fun startsBeforeWordsBeforeAnywhere() {
        val names = listOf("Prime Video", "Spotify", "YouTube Music", "Plex", "Kodi player")
        assertEquals(listOf("Plex", "Kodi player"), Search.rank(names, "pl") { it })
        assertEquals(listOf("YouTube Music"), Search.rank(names, "music") { it })
        assertEquals(listOf("Spotify"), Search.rank(names, "tif") { it })
        assertEquals(emptyList<String>(), Search.rank(names, "  ") { it })
    }
}
