package com.bobryanskiy.hvostiki.domain.model

import com.bobryanskiy.hvostiki.core.domain.model.GameBalanceConfig
import com.bobryanskiy.hvostiki.core.domain.model.PetAction
import com.bobryanskiy.hvostiki.core.domain.model.PetStats
import org.junit.Assert.assertEquals
import org.junit.Test

class PetStatsTest {

    private val initialStats = PetStats(
        hunger = 50, energy = 50, cleanliness = 50, happiness = 50, updatedAt = 0L
    )
    private val defaultConfig = GameBalanceConfig.DEFAULT

    @Test
    fun `Feed should increase hunger by configured amount`() {
        val result = initialStats.applyAction(PetAction.Feed, currentTime = 1000L, config = defaultConfig)

        assertEquals(80, result.hunger)
        assertEquals(48, result.energy)
        assertEquals(49, result.cleanliness)
        assertEquals(60, result.happiness)
        assertEquals(1000L, result.updatedAt)
    }

    @Test
    fun `Play should increase happiness by configured amount`() {
        val result = initialStats.applyAction(PetAction.Play, currentTime = 2000L, config = defaultConfig)

        assertEquals(75, result.happiness)
        assertEquals(45, result.energy)
        assertEquals(47, result.hunger)
        assertEquals(48, result.cleanliness)
        assertEquals(2000L, result.updatedAt)
    }

    @Test
    fun `stats should not exceed 100 or drop below 0`() {
        val maxStats =
            PetStats(hunger = 90, energy = 90, cleanliness = 90, happiness = 90, updatedAt = 0L)
        val result = maxStats.applyAction(PetAction.Feed, currentTime = 1000L, config = defaultConfig)

        assertEquals(100, result.hunger)
    }

    @Test
    fun `custom config should affect action result`() {
        val customConfig = GameBalanceConfig(feedHungerBoost = 50)
        val result = initialStats.applyAction(PetAction.Feed, currentTime = 1000L, config = customConfig)

        assertEquals(100, result.hunger) // 50 + 50 = 100
    }
}
