package dev.julminus.mediagrab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FindUrlTest {
    @Test
    fun pullsLinkOutOfShareText() {
        assertEquals("https://vm.tiktok.com/ZMabc123/", findUrl("Check out this video! https://vm.tiktok.com/ZMabc123/ #fyp"))
        assertEquals("https://youtu.be/jNQXAC9IVRw?si=x", findUrl("https://youtu.be/jNQXAC9IVRw?si=x"))
        assertEquals("http://instagram.com/reel/abc", findUrl("look\nhttp://instagram.com/reel/abc\nnice"))
    }

    @Test
    fun noLink() {
        assertNull(findUrl("just some words"))
        assertNull(findUrl(null))
    }
}
