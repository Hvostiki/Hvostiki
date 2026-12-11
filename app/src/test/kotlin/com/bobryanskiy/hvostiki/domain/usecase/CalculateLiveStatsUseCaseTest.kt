package com.bobryanskiy.hvostiki.domain.usecase

import com.bobryanskiy.hvostiki.FakeBalanceConfig
import com.bobryanskiy.hvostiki.core.domain.model.PetAction
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeState
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.CalculateLiveStatsUseCase
import com.bobryanskiy.hvostiki.petStats
import com.bobryanskiy.hvostiki.testPet
import org.junit.Assert.assertEquals
import org.junit.Test

class CalculateLiveStatsUseCaseTest {

    private val config = FakeBalanceConfig()
    private val useCase = CalculateLiveStatsUseCase(config)

    @Test
    fun `terminal pet is returned unchanged`() {
        val dead = testPet(lifeState = PetLifeState(PetLifeStatus.DEAD))
        assertEquals(dead, useCase(dead, 10_000_000L))
    }

    @Test
    fun `no drop before first interval`() {
        val intervalMs = config.get().secondsPerHungerPoint * 1000
        val pet = testPet(stats = petStats(hunger = 50, updatedAt = 0L))
        assertEquals(50, useCase(pet, intervalMs - 1).stats.hunger)
    }

    @Test
    fun `frequent actions do not erase decay (H3 regression)`() {
        val cfg = config.get()
        val intervalMs = cfg.secondsPerHungerPoint * 1000
        var stats = petStats(hunger = 50, updatedAt = 0L)
        var now = 0L
        repeat(3) {
            now += intervalMs * 2 / 3 // действие чаще интервала decay
            val live = useCase(testPet(stats = stats), now)
            stats = live.stats.applyAction(PetAction.Rest, now, cfg)
        }
        val acted = useCase(testPet(stats = stats), now)
        val control = useCase(testPet(stats = petStats(hunger = 50, updatedAt = 0L)), now)
        // decay обязан накопиться несмотря на действия: минус costs минус decay
        assertEquals(control.stats.hunger - 3 * cfg.restHungerCost, acted.stats.hunger)
    }
}
