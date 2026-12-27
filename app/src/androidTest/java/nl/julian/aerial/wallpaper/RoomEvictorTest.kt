package nl.julian.aerial.wallpaper

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.SimpleCache
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class RoomEvictorTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun oldClipsGoWhenThereIsLessRoom() {
        val dir = File(context.cacheDir, "evictor-test").apply { deleteRecursively() }
        val database = StandaloneDatabaseProvider(context)
        var room = 300L
        fun open() = SimpleCache(dir, RoomEvictor { room }, database)
        fun SimpleCache.write(clip: String) {
            val hole = startReadWrite(clip, 0, 100)
            commitFile(startFile(clip, 0, 100).apply { writeBytes(ByteArray(100)) }, 100)
            releaseHoleSpan(hole)
            Thread.sleep(5) // Each its own time.
        }
        var cache = open()
        try {
            listOf("a", "b", "c").forEach { cache.write(it) }
            assertEquals(setOf("a", "b", "c"), cache.keys)
            cache.startReadWrite("a", 0, 100) // Played again, so "b" is now the oldest.
            Thread.sleep(5)
            cache.write("d")
            assertEquals(setOf("a", "c", "d"), cache.keys)
            // Another app took the space.
            room = 200
            cache.write("e")
            assertEquals(setOf("d", "e"), cache.keys)
            assertEquals(200, cache.cacheSpace)
            // And while Aerial wasn't running.
            cache.release()
            room = 100
            cache = open()
            assertEquals(setOf("e"), cache.keys)
        } finally {
            cache.release()
            SimpleCache.delete(dir, database)
        }
    }
}
