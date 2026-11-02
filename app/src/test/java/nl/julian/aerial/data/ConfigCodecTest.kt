package nl.julian.aerial.data

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConfigCodecTest {
    @Test
    fun aSectionFromANewerVersionDoesNotWipeTheRest() {
        // A newer Aerial added a "Weather" section; this version doesn't know it.
        val text = """{"dock":["a.b","c.d"],"kidsPin":"1234","sectionOrder":["Apps","Weather","Dock"],"hiddenSections":["Weather","Recent"],"glass":"Frosted"}"""
        val config = ConfigCodec.decode(text)!!
        assertEquals(listOf("a.b", "c.d"), config.dock)
        assertEquals("1234", config.kidsPin)
        assertEquals(listOf(HomeSection.Apps, HomeSection.Dock), config.sectionOrder)
        assertEquals(setOf(HomeSection.Recent), config.hiddenSections)
        assertEquals(Glass.Frosted, config.glass)
    }

    @Test
    fun anUnknownChoiceFallsBackToItsDefaultAlone() {
        val config = ConfigCodec.decode("""{"glass":"Liquid","kidsPin":"9999","morningFirst":"Weather"}""")!!
        assertEquals(Glass.Tinted, config.glass)
        assertNull(config.morningFirst)
        assertEquals("9999", config.kidsPin)
    }

    @Test
    fun unknownShortcutKeysAreDroppedOthersKept() {
        val config = ConfigCodec.decode("""{"shortcuts":{"Red":"inputs","Mic":"screensaver"}}""")!!
        assertEquals(mapOf(RemoteKey.Red to "inputs"), config.shortcuts)
    }

    @Test
    fun settingsThisVersionDoesNotKnowSurviveAWrite() {
        val stored = ConfigCodec.parse("""{"kidsPin":"1234","futureThing":{"on":true}}""")
        val written = ConfigCodec.encode(LauncherConfig(kidsPin = "5678"), stored)
        val obj = ConfigCodec.parse(written)!!
        assertEquals("5678", obj["kidsPin"]!!.jsonPrimitive.content)
        assertEquals("true", obj["futureThing"]!!.jsonObject["on"]!!.jsonPrimitive.content)
    }

    @Test
    fun aDamagedFileIsNotASettingsFile() {
        assertNull(ConfigCodec.decode("""{"dock":["a.b" """))
        assertNull(ConfigCodec.decode("[]"))
    }
}
