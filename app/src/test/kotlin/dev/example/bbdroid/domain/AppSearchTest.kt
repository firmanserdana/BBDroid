package dev.example.bbdroid.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTest {
    private fun app(label: String, pkg: String = "com.example.${label.lowercase().replace(' ', '_')}") =
        AppEntry(label, pkg, "$pkg.Main", 0)

    private val apps = listOf(
        app("Camera"), app("Calendar"), app("Google Maps", "com.google.android.apps.maps"),
        app("Messages"), app("Café Finder"), app("Play Store", "com.android.vending"),
    )

    @Test fun blankQueryReturnsNothing() {
        assertTrue(AppSearch.filter(apps, "   ").isEmpty())
    }

    @Test fun prefixBeatsWordPrefixBeatsSubstring() {
        val labels = AppSearch.filter(apps + app("Mapster") + app("Roadmap"), "map").map { it.label }
        assertEquals(listOf("Mapster", "Google Maps", "Roadmap"), labels)
    }

    @Test fun caseAndAccentInsensitive() {
        assertEquals(listOf("Café Finder"), AppSearch.filter(apps, "CAFE").map { it.label })
    }

    @Test fun matchesPackageNameLast() {
        assertEquals(listOf("Play Store"), AppSearch.filter(apps, "vending").map { it.label })
    }

    @Test fun sortByLabelIgnoresCaseAndAccents() {
        val sorted = AppSearch.sortByLabel(listOf(app("zebra"), app("Éclair"), app("apple"))).map { it.label }
        assertEquals(listOf("apple", "Éclair", "zebra"), sorted)
    }
}
