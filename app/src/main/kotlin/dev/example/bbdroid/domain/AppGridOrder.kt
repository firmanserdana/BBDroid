package dev.example.bbdroid.domain

/** User-created App Grid folder (BB10-style). */
data class AppFolder(
    val id: String,
    val name: String,
    val appKeys: List<String>,
)

/** App Grid sort order for non-pinned, non-folder apps. */
enum class AppSortMode(val id: String, val label: String) {
    AZ("az", "A–Z"),
    MOST_USED("most_used", "Most used"),
    ;

    companion object {
        fun fromId(id: String?): AppSortMode = entries.firstOrNull { it.id == id } ?: AZ
    }
}

/** One slot on the paged App Grid: either a single app or a folder containing multiple apps. */
sealed interface GridSlot {
    val key: String

    data class AppSlot(val app: AppEntry) : GridSlot {
        override val key: String get() = "a:${app.key}"
    }

    data class FolderSlot(val folder: AppFolder, val apps: List<AppEntry>) : GridSlot {
        override val key: String get() = "f:${folder.id}"
    }
}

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

    /**
     * Builds the ordered App Grid slots:
     *  - Excludes hidden apps.
     *  - Groups apps inside [folders] into [GridSlot.FolderSlot]s (skipping empty folders).
     *  - Places pinned non-folder apps first (in pin order), then folders, then remaining apps
     *    sorted by [sortMode] (`AZ` or descending [launchCounts] with label tie-break).
     */
    fun buildSlots(
        apps: List<AppEntry>,
        pinnedKeys: List<String>,
        hiddenKeys: Set<String>,
        folders: List<AppFolder>,
        sortMode: AppSortMode = AppSortMode.AZ,
        launchCounts: Map<String, Int> = emptyMap(),
    ): List<GridSlot> {
        val visible = apps.filterNot { it.key in hiddenKeys }
        val byKey = visible.associateBy { it.key }

        val folderedKeys = mutableSetOf<String>()
        val folderSlots = folders.mapNotNull { folder ->
            val members = folder.appKeys.distinct().mapNotNull { key ->
                val app = byKey[key] ?: return@mapNotNull null
                if (folderedKeys.add(key)) app else null
            }
            if (members.isEmpty()) null else GridSlot.FolderSlot(folder, members)
        }

        val standalone = visible.filterNot { it.key in folderedKeys }
        val standaloneByKey = standalone.associateBy { it.key }
        val pinnedApps = pinnedKeys.distinct().mapNotNull { standaloneByKey[it] }
        val pinnedSet = pinnedApps.mapTo(mutableSetOf()) { it.key }

        val remaining = standalone.filterNot { it.key in pinnedSet }.let { list ->
            when (sortMode) {
                AppSortMode.AZ -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
                AppSortMode.MOST_USED -> list.sortedWith(
                    compareByDescending<AppEntry> { launchCounts[it.key] ?: 0 }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label },
                )
            }
        }

        return pinnedApps.map { GridSlot.AppSlot(it) } +
            folderSlots +
            remaining.map { GridSlot.AppSlot(it) }
    }
}
