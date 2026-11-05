package dev.example.bbdroid.domain

/**
 * Active Frames for M1: apps launched from BBDroid, most recent first, capped like BB10 (8).
 *
 * Honest limitation: a normal app cannot see other apps' live windows or the system recents list,
 * so these frames only know about apps started from this launcher. Live widget content comes in M2;
 * real recents need the ROM tier (priv-app recents provider).
 */
data class FrameStack(val keys: List<String> = emptyList(), val max: Int = MAX_FRAMES) {

    fun opened(key: String): FrameStack =
        copy(keys = (listOf(key) + keys.filterNot { it == key }).take(max))

    fun closed(key: String): FrameStack = copy(keys = keys.filterNot { it == key })

    /** Drop frames whose app was uninstalled. */
    fun retain(validKeys: Set<String>): FrameStack = copy(keys = keys.filter { it in validKeys })

    companion object {
        const val MAX_FRAMES = 8
    }
}
