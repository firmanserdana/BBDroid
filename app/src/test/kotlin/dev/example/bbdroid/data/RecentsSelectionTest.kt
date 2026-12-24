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
}
