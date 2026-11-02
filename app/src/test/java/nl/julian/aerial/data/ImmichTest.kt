package nl.julian.aerial.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImmichTest {
    @Test
    fun addressesAreTidied() {
        assertEquals("http://192.168.1.5:2283", Immich.normalize(" http://192.168.1.5:2283/ "))
        assertEquals("https://photos.example.com", Immich.normalize("photos.example.com"))
        assertEquals("https://photos.example.com", Immich.normalize("https://photos.example.com/api/"))
    }

    @Test
    fun onlyThisServersPhotosGetTheKey() {
        val im = ImmichConfig("http://nas:2283", "secret")
        assertTrue(Immich.owns(im, "http://nas:2283/api/assets/1/thumbnail?size=preview"))
        assertFalse(Immich.owns(im, "http://nas:2283.evil.com/api/assets/1"))
        assertFalse(Immich.owns(null, "http://nas:2283/api/assets/1"))
    }
}
