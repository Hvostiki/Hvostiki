package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PetError
import com.bobryanskiy.hvostiki.core.domain.model.GameBalanceConfig
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetAction
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject

class ApplyPetActionUseCase @Inject constructor(
    private val petRepository: PetRepository,
    private val evaluateStateUseCase: EvaluatePetCriticalStateUseCase,
    private val calculateLiveStatsUseCase: CalculateLiveStatsUseCase,
    private val balanceConfigRepository: BalanceConfigRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(petId: String, action: PetAction): PetResult<Unit> {
        val config = balanceConfigRepository.get()

        return when (val result = petRepository.getPetById(petId)) {
            is DomainResult.Failure -> result
            is DomainResult.Success -> result.data?.let { pet ->
                applyAction(petId, pet, action, config)
            } ?: DomainResult.Failure(PetError.PetNotFound)
        }
    }

    private suspend fun applyAction(
        petId: String,
        pet: Pet,
        action: PetAction,
        config: GameBalanceConfig
    ): PetResult<Unit> =
        if (pet.lifeState.status == PetLifeStatus.DEAD) {
            DomainResult.Failure(PetError.ActionBlocked)
        } else {
            applyLiveAction(petId, pet, action, config)
        }

    private suspend fun applyLiveAction(
        petId: String,
        pet: Pet,
        action: PetAction,
        config: GameBalanceConfig
    ): PetResult<Unit> {
        val currentTime = clock.currentTimeMillis()
        val livePet = calculateLiveStatsUseCase(pet, currentTime)
        val applied = livePet.stats.applyAction(action, currentTime, config)
        val newStats = applied.copy(
            hunger = applied.hunger.coerceAtLeast(1),
            energy = applied.energy.coerceAtLeast(1),
            cleanliness = applied.cleanliness.coerceAtLeast(1),
            happiness = applied.happiness.coerceAtLeast(1),
        )
        val newState = evaluateStateUseCase(newStats)

        val statsResult = petRepository.updateStats(
            petId = petId,
            hunger = newStats.hunger,
            energy = newStats.energy,
            cleanliness = newStats.cleanliness,
            happiness = newStats.happiness,
            hungerAnchor = newStats.hungerAnchor,
            energyAnchor = newStats.energyAnchor,
            cleanlinessAnchor = newStats.cleanlinessAnchor,
            happinessAnchor = newStats.happinessAnchor
        )
        return when (statsResult) {
            is DomainResult.Failure -> statsResult
            is DomainResult.Success -> petRepository.updateCriticalState(petId, newState)
        }
    }
}
