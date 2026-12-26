package dev.example.bbdroid.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test fun comparesSemanticVersions() {
        assertTrue(UpdateChecker.isNewerVersion("0.10.4", "v0.10.5"))
        assertTrue(UpdateChecker.isNewerVersion("0.10.4", "v0.11.0"))
        assertTrue(UpdateChecker.isNewerVersion("0.10.4", "1.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("0.10.4", "v0.10.4"))
        assertFalse(UpdateChecker.isNewerVersion("0.10.4", "v0.10.3"))
        assertFalse(UpdateChecker.isNewerVersion("0.10.4", "v0.9.9"))
        assertFalse(UpdateChecker.isNewerVersion("0.10.4", "invalid"))
    }
}
