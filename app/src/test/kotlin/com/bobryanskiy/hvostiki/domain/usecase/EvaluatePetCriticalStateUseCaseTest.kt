package com.bobryanskiy.hvostiki.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.DeathCause
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.FakeBalanceConfig
import com.bobryanskiy.hvostiki.petStats
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.EvaluatePetCriticalStateUseCase
import org.junit.Assert.assertEquals
import org.junit.Test

class EvaluatePetCriticalStateUseCaseTest {

    private val useCase = EvaluatePetCriticalStateUseCase(FakeBalanceConfig())

    @Test
    fun `alive stats stay NORMAL`() {
        assertEquals(PetLifeStatus.NORMAL, useCase(petStats()).status)
    }

    @Test
    fun `zero hunger maps to HUNGER death`() {
        val state = useCase(petStats(hunger = 0))
        assertEquals(PetLifeStatus.DEAD, state.status)
        assertEquals(DeathCause.HUNGER, state.deathCause)
    }

    @Test
    fun `zero energy maps to EXHAUSTION death`() {
        val state = useCase(petStats(energy = 0))
        assertEquals(PetLifeStatus.DEAD, state.status)
        assertEquals(DeathCause.EXHAUSTION, state.deathCause)
    }
}
