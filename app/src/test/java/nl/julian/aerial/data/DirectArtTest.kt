package nl.julian.aerial.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DirectArtTest {
    private val provider = "content://org.jellyfin.androidtv.integration.provider.ImageProvider"

    @Test fun `a Jellyfin cover is loaded from the server, not through the app`() = assertEquals(
        "http://tv.local:8096/Items/1/Images/Primary?tag=a&maxWidth=640",
        WatchNextRepository.directArt("$provider?src=http%3A%2F%2Ftv.local%3A8096%2FItems%2F1%2FImages%2FPrimary%3Ftag%3Da%26maxWidth%3D640&v=0.19.0"),
    )

    @Test fun `anything else stays as it is`() = listOf(
        "https://example.com/a.jpg?src=http%3A%2F%2Fb",
        "content://com.example/art?src=http%3A%2F%2Fb",
        provider,
        "$provider?src=file%3A%2F%2F%2Fdata",
    ).forEach { assertEquals(it, WatchNextRepository.directArt(it)) }
}
