package dev.example.bbdroid.data

import dev.example.bbdroid.domain.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomIconStoreTest {
    private fun app(label: String, pkg: String, serial: Long = 0L) =
        AppEntry(label = label, packageName = pkg, activityName = "$pkg.Main", userSerial = serial)

    @Test fun customIconFileNameIsDeterministicAndSafe() {
        val a = customIconFileName("com.example.one/Main#0")
        val b = customIconFileName("com.example.two/Main#0")
        assertTrue(a.endsWith(".png"))
        assertEquals(a, customIconFileName("com.example.one/Main#0"))
        assertTrue(a != b)
        assertTrue(a.removeSuffix(".png").all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test fun computeInSampleSizeUsesPowerOfTwo() {
        assertEquals(1, computeInSampleSize(128, 128, 256))
        assertEquals(1, computeInSampleSize(256, 256, 256))
        assertEquals(4, computeInSampleSize(1024, 1024, 256))
        assertEquals(8, computeInSampleSize(2048, 2048, 256))
        assertEquals(1, computeInSampleSize(1024, 300, 256))
        assertEquals(1, computeInSampleSize(1000, 1000, 0))
    }

    @Test fun normalizeIconNameFiltersJunkAndExtensions() {
        assertEquals("com.example.mail", normalizeIconName("icons/com.example.mail.PNG"))
        assertEquals("camera", normalizeIconName("res\\Camera.webp"))
        assertEquals("clock", normalizeIconName("Clock.jpeg"))
        assertEquals("notes", normalizeIconName("notes.jpg"))
        assertNull(normalizeIconName("icons/"))
        assertNull(normalizeIconName("__MACOSX/icons/._camera.png"))
        assertNull(normalizeIconName(".hidden.png"))
        assertNull(normalizeIconName("icons/readme.txt"))
        assertNull(normalizeIconName("icons/noext"))
    }

    @Test fun matchAppsPrefersPackageThenLabelThenSlug() {
        val apps = listOf(
            app("Camera", "com.android.camera2"),
            app("Play Store", "com.android.vending"),
            app("My App", "com.example.myapp", serial = 0L),
            app("My App", "com.example.myapp", serial = 10L),
        )
        assertEquals(
            listOf(apps[2], apps[3]),
            matchAppsForIconEntry("pack/com.example.myapp.png", apps),
        )
        assertEquals(
            listOf(apps[0]),
            matchAppsForIconEntry("camera.webp", apps),
        )
        assertEquals(
            listOf(apps[1]),
            matchAppsForIconEntry("Play_Store.png", apps),
        )
        assertEquals(
            emptyList<AppEntry>(),
            matchAppsForIconEntry("unknown_app.png", apps),
        )
    }
}
