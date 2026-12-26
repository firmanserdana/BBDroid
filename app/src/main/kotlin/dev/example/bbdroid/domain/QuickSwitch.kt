package dev.example.bbdroid.domain

/**
 * Bottom-edge quick-switch between recent tasks. Opening a task moves it to the front of Android's recents, so the
 * live order can't be used to step back and forth: this keeps the order from when the user started switching, and
 * starts over when something else came to the front or a task was opened or closed.
 */
class QuickSwitch {
    private var order: List<Int> = emptyList()
    private var position = 0
    private var switchedFrom = NONE
    private var switchedAt = 0L

    /**
     * Task to open, or null when there is none. [taskIds] is most recent first, starting with the app on screen.
     * [older] steps to the previously used app, otherwise back towards the newest (both wrap around).
     */
    @Synchronized
    fun next(taskIds: List<Int>, older: Boolean, nowMs: Long): Int? {
        val current = taskIds.firstOrNull() ?: return null
        // A second quick swipe can arrive before Android has reordered recents for the first one.
        val stillSwitching = current == switchedFrom && nowMs - switchedAt < SETTLE_MS
        val continues = (order.getOrNull(position) == current || stillSwitching) && order.toSet() == taskIds.toSet()
        if (!continues) {
            order = taskIds
            position = 0
        }
        position = Math.floorMod(position + (if (older) 1 else -1), order.size)
        switchedFrom = current
        switchedAt = nowMs
        return order[position]
    }

    @Synchronized
    fun reset() {
        order = emptyList()
        position = 0
        switchedFrom = NONE
    }

    private companion object {
        const val NONE = -1
        const val SETTLE_MS = 1_000L
    }
}
