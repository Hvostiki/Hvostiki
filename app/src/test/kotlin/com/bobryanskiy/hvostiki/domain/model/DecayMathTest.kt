package com.bobryanskiy.hvostiki.domain.model

import com.bobryanskiy.hvostiki.core.domain.model.DecayMath
import org.junit.Assert.assertEquals
import org.junit.Test

class DecayMathTest {

    @Test
    fun `points floors elapsed seconds`() {
        assertEquals(1, DecayMath.points(0L, 1_000_000L, 900L))
        assertEquals(0, DecayMath.points(0L, 899_000L, 900L))
    }

    @Test
    fun `remainder survives anchor shift (H3 regression)`() {
        val interval = 900L
        val consumed = DecayMath.consumedMs(0L, 1_000_000L, interval)
        assertEquals(900_000L, consumed)
        val anchor1 = consumed
        assertEquals(1, DecayMath.points(anchor1, 1_900_000L, interval))
    }

    @Test
    fun `clock skew backwards yields zero, not negative decay`() {
        assertEquals(0, DecayMath.points(5_000L, 1_000L, 900L))
        assertEquals(0L, DecayMath.consumedMs(5_000L, 1_000L, 900L))
    }
}
