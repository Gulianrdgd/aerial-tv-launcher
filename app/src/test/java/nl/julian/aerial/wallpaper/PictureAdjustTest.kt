package nl.julian.aerial.wallpaper

import nl.julian.aerial.data.PictureBlur
import nl.julian.aerial.data.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Test

class PictureAdjustTest {
    @Test
    fun blurPlays1080p() {
        assertEquals(VideoQuality.HD, streamWithEffects(VideoQuality.Hdr, PictureBlur.Soft))
        assertEquals(VideoQuality.HD, streamWithEffects(VideoQuality.UHD, PictureBlur.Strong))
    }

    @Test
    fun colourAloneKeeps4kButNotHdr() {
        assertEquals(VideoQuality.UHD, streamWithEffects(VideoQuality.Hdr, PictureBlur.Off))
        assertEquals(VideoQuality.UHD, streamWithEffects(VideoQuality.UHD, PictureBlur.Off))
        assertEquals(VideoQuality.HD, streamWithEffects(VideoQuality.HD, PictureBlur.Off))
    }
}
