package dev.example.bbdroid.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HomePagesTest {
    @Test fun stripIsHubFramesThenApps() {
        assertEquals(5, HomePages.count(appPages = 3))
        assertEquals(3, HomePages.count(appPages = 0)) // always at least one app page
    }
    @Test fun landsOnFramesOnlyWhenThereAreFrames() {
        assertEquals(HomePages.FIRST_APPS, HomePages.landing(0))
        assertEquals(HomePages.FRAMES, HomePages.landing(2))
    }
}
