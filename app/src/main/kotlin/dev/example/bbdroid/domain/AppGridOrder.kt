package dev.example.bbdroid.domain

/** Orders App Grid entries with pinned apps first (in pin order) and hidden apps excluded. */
object AppGridOrder {
    fun apply(
        apps: List<AppEntry>,
        pinnedKeys: List<String>,
        hiddenKeys: Set<String>,
    ): List<AppEntry> {
        val visible = apps.filterNot { it.key in hiddenKeys }
        if (pinnedKeys.isEmpty()) return visible
        val byKey = visible.associateBy { it.key }
        val pinned = pinnedKeys.distinct().mapNotNull { byKey[it] }
        val pinnedSet = pinned.mapTo(mutableSetOf()) { it.key }
        return pinned + visible.filterNot { it.key in pinnedSet }
    }
}
