package dev.example.bbdroid.domain

/** Moves [item] by [delta] positions (clamped). Used to reorder frames in edit mode. */
fun <T> List<T>.moved(item: T, delta: Int): List<T> {
    val from = indexOf(item)
    if (from < 0) return this
    val to = (from + delta).coerceIn(0, lastIndex)
    if (to == from) return this
    return toMutableList().apply { removeAt(from); add(to, item) }
}
