package dev.julminus.mediagrab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendlyErrorTest {
    @Test
    fun keepsOnlyTheErrorLineWithoutPrefix() {
        val stderr = "WARNING: [youtube] something\nERROR: [TikTok] 6748451240264420610: Your IP address is blocked from accessing this post\n"
        assertEquals("Your IP address is blocked from accessing this post", friendlyError(stderr))
    }

    @Test
    fun photosInAMixedPostAreNotAFailure() {
        val photo = "ERROR: [Instagram] D0JC: No video formats found!; please report this issue on ..."
        assertTrue(onlyPhotosFailed("WARNING: x\n$photo\n$photo\n"))
        assertFalse(onlyPhotosFailed("$photo\nERROR: unable to download video data: HTTP Error 404: File not found"))
        assertFalse(onlyPhotosFailed("ERROR: [youtube] abc: No video formats found!"))
        assertFalse(onlyPhotosFailed(""))
    }

    @Test
    fun errorsWithoutSitePrefix() {
        assertEquals("Postprocessing: Conversion failed!", friendlyError("ERROR: Postprocessing: Conversion failed!"))
        assertEquals("No video found at that link.", friendlyError("No video found at that link."))
    }
}
