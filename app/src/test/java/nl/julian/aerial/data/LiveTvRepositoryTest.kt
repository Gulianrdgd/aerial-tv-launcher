package nl.julian.aerial.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveTvRepositoryTest {
    @Test
    fun channelsSortLikeARemoteCounts() {
        val numbers = listOf("10", null, "2", "5-1", "5", "5.2", "1")
        assertEquals(listOf("1", "2", "5", "5-1", "5.2", "10", null), numbers.sortedBy(::channelSortKey))
    }
}
