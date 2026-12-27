package nl.julian.aerial.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
        assertEquals(800 * mb, cacheBytes(free = 1300 * mb, used = 300 * mb))
        assertEquals(800 * mb, cacheBytes(free = 800 * mb, used = 800 * mb)) // Full: the same size, it doesn't creep.
        assertEquals(100 * mb, cacheBytes(free = 50 * mb, used = 0))
        assertEquals(2000 * mb, cacheBytes(free = 50_000 * mb, used = 0))
    }
}
