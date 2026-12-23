package com.rcmiku.music.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Test

class SourcePercentagesTest {

    @Test
    fun `empty or negative inputs return all zeros`() {
        assertEquals(Triple(0, 0, 0), computeSourcePercentages(0L, 0L, 0L))
        assertEquals(Triple(0, 0, 0), computeSourcePercentages(-10L, -5L, 0L))
    }

    @Test
    fun `single active source gets 100 percent`() {
        assertEquals(Triple(100, 0, 0), computeSourcePercentages(3600L, 0L, 0L))
        assertEquals(Triple(0, 100, 0), computeSourcePercentages(0L, 120L, 0L))
        assertEquals(Triple(0, 0, 100), computeSourcePercentages(0L, 0L, 45L))
    }

    @Test
    fun `equal three-way split sums to 100 via largest remainder`() {
        val result = computeSourcePercentages(10L, 10L, 10L)
        assertEquals(100, result.first + result.second + result.third)
        assertEquals(Triple(34, 33, 33), result)
    }

    @Test
    fun `largest remainder distributes remaining points accurately`() {
        val result = computeSourcePercentages(1L, 1L, 4L)
        // Raw: 16.67%, 16.67%, 66.67% -> floors 16, 16, 66 (sum 98), remainders all 4/6 -> tie-break by largest value (+1 to local & ncm)
        assertEquals(100, result.first + result.second + result.third)
        assertEquals(Triple(17, 16, 67), result)

        val skewed = computeSourcePercentages(2L, 3L, 2L)
        // Raw: 28.57%, 42.86%, 28.57% -> floors 28, 42, 28 (sum 98), remainders: 0.57, 0.86, 0.57 -> +1 to bili (0.86) and ncm (0.57)
        assertEquals(100, skewed.first + skewed.second + skewed.third)
        assertEquals(Triple(29, 43, 28), skewed)
    }
}
