package nl.julian.aerial.data

import android.app.ActivityManager.RunningAppProcessInfo
import android.app.ApplicationExitInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlowLogTest {
    private val hour = 60 * 60_000L
    private val now = 100 * hour
    private fun freezes(vararg hoursAgo: Int) = hoursAgo.map { SlowMoment(now - it * hour, SlowKind.Freeze, 3_000) }

    @Test
    fun threeFreezesInADayAreTooMany() {
        assertTrue(SlowLog.tooMany(freezes(1, 2, 23), now, updated = 0))
        assertFalse(SlowLog.tooMany(freezes(1, 2, 25), now, updated = 0))
    }

    @Test
    fun anEarlierVersionsFreezesDoNotCount() {
        assertFalse(SlowLog.tooMany(freezes(1, 2, 5), now, updated = now - 3 * hour))
    }

    @Test
    fun closedBehindAnotherAppIsNormal() {
        val closed = List(9) { SlowMoment(now - it, SlowKind.NoMemory) }
        assertFalse(SlowLog.tooMany(closed, now, updated = 0))
    }

    @Test
    fun onlyRealTroubleIsKept() {
        val cached = RunningAppProcessInfo.IMPORTANCE_CACHED
        val front = RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        assertEquals(SlowKind.NoMemory, SlowLog.kind(ApplicationExitInfo.REASON_LOW_MEMORY, cached))
        assertEquals(SlowKind.NoMemoryOnScreen, SlowLog.kind(ApplicationExitInfo.REASON_LOW_MEMORY, front))
        assertEquals(SlowKind.NotResponding, SlowLog.kind(ApplicationExitInfo.REASON_ANR, front))
        assertNull(SlowLog.kind(ApplicationExitInfo.REASON_USER_REQUESTED, front))
    }

    @Test
    fun readsWhetherAndroidCompiledAerial() {
        assertEquals(true, SlowLog.compiled("x\u0000compiler-filter\u0000speed-profile\u0000y"))
        assertEquals(false, SlowLog.compiled("x\u0000compiler-filter\u0000verify\u0000y"))
        assertNull(SlowLog.compiled("nothing here"))
    }
}
