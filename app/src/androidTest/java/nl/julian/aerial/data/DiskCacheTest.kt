package nl.julian.aerial.data

import android.content.Context
import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DiskCacheTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun load(uri: String) = runBlocking {
        SingletonImageLoader.get(context).memoryCache?.clear()
        SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(uri).build())
    }

    @Test
    fun aCoverOnDiskNeedsNoOtherApp() {
        // No app answers to this address, so only the file can give the picture.
        val uri = "content://nl.julian.aerial.test.gone/cover?id=1"
        val file = AppCovers.file(context, uri)
        file.delete()
        assertTrue(load(uri) is ErrorResult)
        file.parentFile!!.mkdirs()
        file.outputStream().use { Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        try {
            assertTrue(load(uri) is SuccessResult)
        } finally {
            file.delete()
        }
    }

    @Test
    fun trimKeepsTheNewest() {
        val dir = File(context.cacheDir, "trim-test").apply { deleteRecursively(); mkdirs() }
        listOf("old", "mid", "new").forEachIndexed { i, name ->
            File(dir, name).apply { writeBytes(ByteArray(10)); setLastModified(1_000_000L * (i + 1)) }
        }
        AppCovers.trim(dir, 20)
        assertArrayEquals(arrayOf("mid", "new"), dir.list()!!.sortedArray())
        dir.deleteRecursively()
    }

    @Test
    fun savedRowsBelongToOneAccount() {
        val items = listOf(WatchNextItem(1, "app", "Title", null, "http://server/1", null, 0.5f))
        SavedRows.save(context, "test", items, owner = 7)
        assertEquals(items, SavedRows.read(context, "test", owner = 7))
        assertNull(SavedRows.read(context, "test", owner = 8))
        File(context.cacheDir, "rows/test.json").delete()
    }
}
