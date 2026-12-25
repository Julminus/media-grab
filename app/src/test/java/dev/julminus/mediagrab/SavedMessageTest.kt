package dev.julminus.mediagrab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedMessageTest {
    @Test
    fun saysWhenSomethingIsMissing() {
        assertEquals("Saved to Movies/MediaGrab", savedMessage(1, someFailed = false))
        assertEquals("Saved 3 videos to Movies/MediaGrab", savedMessage(3, someFailed = false))
        assertTrue("couldn't be downloaded" in savedMessage(2, someFailed = true))
        assertTrue("only its start" in savedMessage(MAX_VIDEOS, someFailed = false))
    }
}
