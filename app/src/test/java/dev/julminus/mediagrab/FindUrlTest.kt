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
    fun dropsPunctuationAroundTheLink() {
        assertEquals("https://www.instagram.com/p/Cabc", findUrl("Watch https://www.instagram.com/p/Cabc."))
        assertEquals("https://www.instagram.com/p/Cabc", findUrl("(https://www.instagram.com/p/Cabc)."))
        assertEquals("https://www.instagram.com/p/Cabc", findUrl("<https://www.instagram.com/p/Cabc>"))
        assertEquals("https://x.org/File:A_(b)", findUrl("https://x.org/File:A_(b)"))
    }

    @Test
    fun noLink() {
        assertNull(findUrl("just some words"))
        assertNull(findUrl(null))
    }
}
