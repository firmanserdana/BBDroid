package dev.example.bbdroid.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PagingTest {
    @Test fun emptyListGivesOneEmptyPage() = assertEquals(listOf(emptyList<Int>()), paginate(emptyList<Int>(), 20))
    @Test fun splitsIntoFullPagesAndRemainder() {
        val pages = paginate((1..45).toList(), 20)
        assertEquals(listOf(20, 20, 5), pages.map { it.size })
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsZeroPageSize() { paginate(listOf(1), 0) }
}
