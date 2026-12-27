package nl.julian.aerial.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightModeTest {
    @Test fun `2 GB and less is a small TV`() {
        assertTrue(isSmallTv(1_999_564L * 1024, lowRam = false)) // a Philips sold as 2 GB
        assertFalse(isSmallTv(2_900_000_000, lowRam = false))
        assertTrue(isSmallTv(2_900_000_000, lowRam = true))
    }

    @Test fun `light mode leaves out what is heavy and nothing else`() {
        val config = LauncherConfig(pictureBlur = PictureBlur.Strong, glass = Glass.Frosted, snow = true, videoQuality = VideoQuality.Auto, textSize = 120)
        assertEquals(LauncherConfig(videoQuality = VideoQuality.HD, textSize = 120), config.forLightMode())
        // Chosen by hand stays chosen.
        assertEquals(VideoQuality.UHD, config.copy(videoQuality = VideoQuality.UHD).forLightMode().videoQuality)
    }
}
