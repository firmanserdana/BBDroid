package dev.example.bbdroid.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LayoutBackupTest {
    @Test fun parsesValidBackupJson() {
        val raw = """
            {
              "format": "bbdroid-layout",
              "version": 1,
              "frames": ["pkg.a/Main#0", "", "pkg.b/Main#0"],
              "widgets": ["pkg.w/.ClockWidget"],
              "look": { "mono_icons": true, "corner_radius": 8 }
            }
        """.trimIndent()
        val parsed = parseBackupJson(raw)
        assertEquals(listOf("pkg.a/Main#0", "pkg.b/Main#0"), parsed.frames)
        assertEquals(listOf("pkg.w/.ClockWidget"), parsed.widgetProviders)
        assertTrue(parsed.look.optBoolean("mono_icons"))
        assertEquals(8, parsed.look.optInt("corner_radius"))
    }

    @Test fun handlesMissingOptionalFields() {
        val parsed = parseBackupJson("""{"format":"bbdroid-layout"}""")
        assertEquals(emptyList<String>(), parsed.frames)
        assertEquals(emptyList<String>(), parsed.widgetProviders)
        assertEquals(0, parsed.look.length())
    }

    @Test fun rejectsWrongFormat() {
        assertThrows(IllegalArgumentException::class.java) {
            parseBackupJson("""{"format":"other-app"}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            parseBackupJson("""{}""")
        }
    }
}
