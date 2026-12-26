package dev.example.bbdroid.domain

import java.text.Normalizer
import java.util.Locale

/** App list ordering and search ranking used by the app grid and Search. */
object AppSearch {

    fun sortByLabel(apps: List<AppEntry>): List<AppEntry> =
        apps.map { normalize(it.label) to it }
            .sortedWith(compareBy<Pair<String, AppEntry>> { it.first }.thenBy { it.second.packageName })
            .map { it.second }

    /**
     * Ranks matches: label prefix, then word prefix, then substring, then package name substring.
     * Matching ignores case and accents. Blank query returns an empty list.
     */
    fun filter(apps: List<AppEntry>, query: String): List<AppEntry> {
        val q = normalize(query.trim())
        if (q.isEmpty()) return emptyList()
        return apps.mapNotNull { app ->
            val label = normalize(app.label)
            val rank = when {
                label.startsWith(q) -> 0
                label.split(' ', '-', '_', '.').any { it.startsWith(q) } -> 1
                label.contains(q) -> 2
                app.packageName.lowercase(Locale.ROOT).contains(q) -> 3
                else -> return@mapNotNull null
            }
            rank to app
        }.sortedWith(compareBy<Pair<Int, AppEntry>> { it.first }.thenBy { normalize(it.second.label) })
            .map { it.second }
    }

    private val MARKS = Regex("\\p{M}+")

    internal fun normalize(s: String): String =
        if (s.all { it.code < 0x80 }) s.lowercase(Locale.ROOT)
        else Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)
}
