package nl.julian.aerial.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SelfAdbTest {
    private val aerial = "nl.julian.aerial/nl.julian.aerial.remote.RemoteButtonsService"

    @Test
    fun turningOnRemoteButtonsKeepsOtherAccessibilityServices() {
        val talkBack = "com.google.android.marvin.talkback/.TalkBackService"
        assertEquals("$talkBack:$aerial", SelfAdb.withService(talkBack, aerial))
        assertEquals(aerial, SelfAdb.withService(aerial, aerial))
    }

    @Test
    fun aSettingThatWasNeverSetIsEmpty() {
        assertEquals(aerial, SelfAdb.withService("null", aerial))
        assertEquals(aerial, SelfAdb.withService("", aerial))
    }
}
