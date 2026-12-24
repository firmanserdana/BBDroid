package dev.example.bbdroid.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentsSelectionTest {
    private fun task(id: Int, pkg: String, activity: String = "$pkg.Main", time: Long = id.toLong()) =
        RawRecentTask(taskId = id, packageName = pkg, activityName = activity, lastActiveTime = time)

    @Test fun filtersSelfAndInvalidTasks() {
        val raw = listOf(
            task(0, "com.example.zero"),
            task(-1, "com.example.neg"),
            task(1, ""),
            task(2, "io.github.firmanserdana.bbdroid"),
            task(3, "com.example.keep"),
        )
        val result = selectRecentTasks(raw, selfPackage = "io.github.firmanserdana.bbdroid")
        assertEquals(listOf("com.example.keep"), result.map { it.packageName })
    }

    @Test fun deduplicatesKeepingMostRecentAndCapsAtMax() {
        val raw = listOf(
            task(10, "com.example.a", time = 500),
            task(9, "com.example.b", time = 400),
            task(8, "com.example.a", time = 300),
        ) + (1..10).map { task(100 + it, "com.example.app$it") }

        val result = selectRecentTasks(raw, selfPackage = "self", max = 8)
        assertEquals(8, result.size)
        assertEquals(10, result[0].taskId)
        assertEquals(9, result[1].taskId)
        assertEquals(1, result.count { it.packageName == "com.example.a" })
    }

    @Test fun resolvesRecentsModePriority() {
        assertEquals(RecentsMode.PRIV_APP, resolveRecentsMode(isPrivileged = true, shizukuGranted = true, usageAccessGranted = true))
        assertEquals(RecentsMode.PRIV_APP, resolveRecentsMode(isPrivileged = true, shizukuGranted = false, usageAccessGranted = false))
        assertEquals(RecentsMode.SHIZUKU, resolveRecentsMode(isPrivileged = false, shizukuGranted = true, usageAccessGranted = true))
        assertEquals(RecentsMode.USAGE_STATS, resolveRecentsMode(isPrivileged = false, shizukuGranted = false, usageAccessGranted = true))
        assertEquals(RecentsMode.LAUNCHER_ONLY, resolveRecentsMode(isPrivileged = false, shizukuGranted = false, usageAccessGranted = false))
    }

    @Test fun selectsUsagePackagesSortedDedupedFilteredAndRespectsDismiss() {
        val records = listOf(
            UsageRecord("io.github.firmanserdana.bbdroid", 999),
            UsageRecord("com.example.hidden", 950),
            UsageRecord("com.example.old", 100),
            UsageRecord("com.example.recent", 800),
            UsageRecord("com.example.recent", 600),
            UsageRecord("com.example.dismissed", 500),
            UsageRecord("com.example.reopened", 700),
            UsageRecord("com.example.zero", 0),
        ) + (1..10).map { UsageRecord("com.example.extra$it", 200L + it) }
        val launchable = setOf(
            "io.github.firmanserdana.bbdroid",
            "com.example.old",
            "com.example.recent",
            "com.example.dismissed",
            "com.example.reopened",
            "com.example.zero",
        ) + (1..10).map { "com.example.extra$it" }.toSet()
        val dismissedAt = mapOf(
            "com.example.dismissed" to 550L,
            "com.example.reopened" to 650L,
        )

        val result = selectUsagePackages(records, "io.github.firmanserdana.bbdroid", launchable, dismissedAt, max = 5)
        assertEquals(
            listOf("com.example.recent", "com.example.reopened", "com.example.extra10", "com.example.extra9", "com.example.extra8"),
            result,
        )
    }
}
