package dev.julminus.mediagrab

import org.junit.Assert.assertEquals
import org.junit.Test

class FriendlyErrorTest {
    @Test
    fun keepsOnlyTheErrorLineWithoutPrefix() {
        val stderr = "WARNING: [youtube] something\nERROR: [TikTok] 6748451240264420610: Your IP address is blocked from accessing this post\n"
        assertEquals("Your IP address is blocked from accessing this post", friendlyError(stderr))
    }

    @Test
    fun errorsWithoutSitePrefix() {
        assertEquals("Postprocessing: Conversion failed!", friendlyError("ERROR: Postprocessing: Conversion failed!"))
        assertEquals("No video found at that link.", friendlyError("No video found at that link."))
    }
}
