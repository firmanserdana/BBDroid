package dev.example.bbdroid.domain

/** Splits the app list into fixed-size grid pages (BB10 used paged grids, not one long scroll). */
fun <T> paginate(items: List<T>, perPage: Int): List<List<T>> {
    require(perPage > 0) { "perPage must be > 0" }
    return if (items.isEmpty()) listOf(emptyList()) else items.chunked(perPage)
}
