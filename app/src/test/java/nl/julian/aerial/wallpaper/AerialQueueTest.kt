package nl.julian.aerial.wallpaper

import nl.julian.aerial.data.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AerialQueueTest {
    private val clips = (1..5).map { Aerial("Clip $it", "https://example.com/$it.mov") }

    @Test
    fun everyClipPlaysOnceBeforeAnyRepeats() {
        val queue = AerialQueue(clips)
        repeat(20) {
            val round = List(clips.size) { queue.next() }
            assertEquals(clips.toSet(), round.toSet())
        }
    }

    @Test
    fun noClipPlaysTwiceInARowAcrossRefills() {
        val queue = AerialQueue(clips)
        var previous = queue.next()
        repeat(500) {
            val current = queue.next()
            assertNotEquals(previous, current)
            previous = current
        }
    }

    @Test
    fun peekReturnsWhatNextWillPlay() {
        val queue = AerialQueue(clips)
        repeat(12) { assertEquals(queue.peek(), queue.next()) }
    }

    @Test
    fun preferFirstMovesMatchToTheFront() {
        val queue = AerialQueue(clips)
        queue.preferFirst { it.title == "Clip 4" }
        assertEquals("Clip 4", queue.next().title)
    }

    @Test
    fun replaysWhatIsOnDiskInTurns() {
        val queue = AerialQueue(clips)
        val onDisk = clips.take(3).toSet()
        val round = List(9) {
            queue.replay(onDisk)
            queue.next()
        }
        assertEquals(onDisk, round.toSet())
        round.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
    }

    @Test
    fun downloadsWhileThereIsLittleOnDisk() {
        val queue = AerialQueue(clips)
        val next = queue.peek()
        queue.replay(clips.filter { it != next }.take(2).toSet())
        assertEquals(next, queue.next())
    }

    @Test
    fun yourOwnMediaKeepsItsTurn() {
        val photo = Aerial("Photo", "content://photo", photo = true, local = true)
        val queue = AerialQueue(clips + photo)
        queue.preferFirst { it == photo }
        queue.replay(clips.take(3).toSet())
        assertEquals(photo, queue.next())
    }

    @Test
    fun cacheFollowsTheFreeStorage() {
        val mb = 1024L * 1024
        // The Philips that warned: 5 GB, of which a quarter stays free.
        assertEquals(350 * mb, cacheBytes(free = 1300 * mb, used = 300 * mb, total = 5000 * mb))
        assertEquals(350 * mb, cacheBytes(free = 1250 * mb, used = 350 * mb, total = 5000 * mb)) // Full: the same size, it doesn't creep.
        assertEquals(50 * mb, cacheBytes(free = 900 * mb, used = 300 * mb, total = 5000 * mb))
        assertEquals(2000 * mb, cacheBytes(free = 50_000 * mb, used = 0, total = 64_000 * mb))
    }

    @Test
    fun smallerVersionWhereTheTvCanPlayIt() {
        val clip = Aerial("Clip", "avc", uri4k = "4k", sizes = mapOf("avc" to 300, "hevc" to 200, "4k" to 400))
        assertEquals("avc", clip.stream(VideoQuality.HD))
        assertFalse(clip.fits(VideoQuality.HD, room = 250))
        val small = clip.copy(uriHevc = "hevc")
        assertEquals("hevc", small.stream(VideoQuality.HD))
        assertTrue(small.fits(VideoQuality.HD, room = 250))
        assertEquals("4k", small.stream(VideoQuality.UHD))
        assertFalse(small.fits(VideoQuality.UHD, room = 250))
        assertTrue(Aerial("Mine", "content://video", local = true).fits(VideoQuality.HD, room = 0))
    }
}
