package nl.julian.aerial.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SunPhaseTest {
    private val min = 60_000L
    // Two days: sunrise 07:30, sunset 17:00 (minutes from midnight), one day apart.
    private val day0 = SunDay(rise = 450 * min, set = 1020 * min)
    private val day1 = SunDay(rise = day0.rise + 1440 * min, set = day0.set + 1440 * min)
    private val sun = listOf(day0, day1)
    private fun at(minutes: Long) = sunPhase(minutes * min, sun, hour = 12)

    @Test
    fun followsTheSunThroughTheDay() {
        assertEquals(SunPhase.Night, at(6 * 60))        // 06:00, before dawn
        assertEquals(SunPhase.Dawn, at(7 * 60 + 10))    // 07:10, just before sunrise
        assertEquals(SunPhase.Dawn, at(8 * 60 + 20))    // 08:20, the hour after sunrise
        assertEquals(SunPhase.Day, at(12 * 60))
        assertEquals(SunPhase.Dusk, at(16 * 60 + 30))   // the hour before sunset
        assertEquals(SunPhase.Dusk, at(17 * 60 + 20))   // just after sunset
        assertEquals(SunPhase.Night, at(17 * 60 + 45))  // dark: no sunsets any more
        assertEquals(SunPhase.Night, at(23 * 60))
        assertEquals(SunPhase.Night, at(1440 + 3 * 60)) // 03:00 the next night, on day1's times
        assertEquals(SunPhase.Dawn, at(1440 + 7 * 60 + 30))
    }

    @Test
    fun withoutSunTimesTheClockGuesses() {
        assertEquals(SunPhase.Night, sunPhase(0, emptyList(), hour = 22))
        assertEquals(SunPhase.Day, sunPhase(0, emptyList(), hour = 12))
        // Sun times that ran out (an old forecast) count as none.
        assertEquals(SunPhase.Dusk, sunPhase(10_000 * min, sun, hour = 17))
    }

    @Test
    fun followTheSunFallsBackFromDuskToNight() {
        val cfg = LauncherConfig(aerialTime = AerialTime.Sun)
        assertEquals(listOf(setOf("dusk"), setOf("night")), cfg.aerialTimes(SunPhase.Dusk))
        assertEquals(listOf(setOf("night", "dusk")), cfg.copy(aerialTime = AerialTime.Night).aerialTimes(SunPhase.Day))
        assertEquals(null, cfg.copy(aerialTime = AerialTime.Any).aerialTimes(SunPhase.Day))
    }

    @Test
    fun nightModeWaitsUntilItsDark() {
        val cfg = LauncherConfig(nightMode = NightMode.Sun)
        assertEquals(false, cfg.isNight((17 * 60 + 10) * min, sun, hour = 17)) // just after sunset: still light
        assertEquals(true, cfg.isNight((17 * 60 + 45) * min, sun, hour = 17))  // dark
        assertEquals(true, cfg.isNight((1440 + 6 * 60) * min, sun, hour = 6))  // before dawn
        assertEquals(false, cfg.isNight((1440 + 7 * 60 + 10) * min, sun, hour = 7)) // getting light
        assertEquals(false, cfg.copy(nightMode = NightMode.Off).isNight((23 * 60) * min, sun, hour = 23))
    }
}
