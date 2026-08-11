package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeState
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import javax.inject.Inject

data class DecayCheckResult(
    val pet: Pet,
    val newState: PetLifeState,
    val hasChanged: Boolean
)

class CheckPetLifeDecayUseCase @Inject constructor(
    private val calculateLiveStatsUseCase: CalculateLiveStatsUseCase,
    private val evaluatePetCriticalStateUseCase: EvaluatePetCriticalStateUseCase,
    private val clock: Clock
) {
    operator fun invoke(pet: Pet): DecayCheckResult {
        if (pet.lifeState.isTerminal()) {
            return DecayCheckResult(pet, pet.lifeState, hasChanged = false)
        }

        val currentTime = clock.currentTimeMillis()
        val decayedPet = calculateLiveStatsUseCase(pet, currentTime)
        val newState = evaluatePetCriticalStateUseCase(decayedPet.stats, currentTime)
        val hasChanged = newState.status != pet.lifeState.status

        return DecayCheckResult(
            pet = if (hasChanged) decayedPet.copy(lifeState = newState) else decayedPet,
            newState = newState,
            hasChanged = hasChanged
        )
    }
}
