package com.bobryanskiy.hvostiki.domain.usecase

import com.bobryanskiy.hvostiki.FakeBalanceConfig
import com.bobryanskiy.hvostiki.FakeClock
import com.bobryanskiy.hvostiki.core.domain.error.PetError
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetAction
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeState
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.ApplyPetActionUseCase
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.CalculateLiveStatsUseCase
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.EvaluatePetCriticalStateUseCase
import com.bobryanskiy.hvostiki.petStats
import com.bobryanskiy.hvostiki.testPet
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever

class ApplyPetActionUseCaseTest {

    private val config = FakeBalanceConfig()
    private val repo = mock<PetRepository>()
    private val evaluate = mock<EvaluatePetCriticalStateUseCase>()
    private val clock = FakeClock(0L)
    private val useCase = ApplyPetActionUseCase(
        repo, evaluate, CalculateLiveStatsUseCase(config), config, clock
    )

    private fun stub(pet: Pet) {
        whenever { repo.getPetById(pet.id) }.thenReturn(DomainResult.Success(pet))
        whenever { evaluate(any()) }.thenReturn(PetLifeState(PetLifeStatus.NORMAL))
        whenever {
            repo.updateStats(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }.thenReturn(DomainResult.Success(Unit))
        whenever { repo.updateCriticalState(any(), any()) }.thenReturn(DomainResult.Success(Unit))
    }

    @Test
    fun `rescue action allowed with two low stats (M5 regression)`() = runTest {
        val pet = testPet(stats = petStats(hunger = 2, energy = 3, cleanliness = 50, happiness = 50))
        stub(pet)
        val result = useCase(pet.id, PetAction.Feed)
        assertTrue(result is DomainResult.Success)
        // побочный cost не имеет права опустить стат в ноль
        verifyBlocking(repo) {
            updateStats(
                eq(pet.id), any(), argThat { this >= 1 }, any(), any(),
                any(), any(), any(), any()
            )
        }
    }

    @Test
    fun `dead pet blocks actions`() = runTest {
        val dead = testPet(lifeState = PetLifeState(PetLifeStatus.DEAD))
        stub(dead)
        val result = useCase(dead.id, PetAction.Feed)
        assertTrue(result is DomainResult.Failure && result.error == PetError.ActionBlocked)
        verifyBlocking(repo, never()) {
            updateStats(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }
}
