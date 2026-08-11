package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Наблюдает пета и сразу применяет распад статов.
 *
 * Бизнес-логика:
 * 1. Наблюдает пета (Room, offline-first)
 * 2. Пересчитывает актуальные статы (CheckPetLifeDecayUseCase)
 * 3. Если состояние изменилось — сохраняет его (updateCriticalState)
 * 4. Возвращает пета с актуальным состоянием
 */
class ObservePetWithDecayUseCase @Inject constructor(
    private val petRepository: PetRepository,
    private val checkPetLifeDecayUseCase: CheckPetLifeDecayUseCase,
    private val logger: AppLogger
) {

    companion object {
        private const val TAG = "ObservePetWithDecay"
    }

    operator fun invoke(petId: String): Flow<Pet?> =
        petRepository.observePet(petId).map { pet ->
            if (pet == null) return@map null

            val decayResult = checkPetLifeDecayUseCase(pet)

            if (decayResult.hasChanged) {
                logger.d(
                    TAG,
                    "🔄 State changed: ${pet.lifeState.status} → ${decayResult.newState.status}"
                )
                petRepository.updateCriticalState(petId, decayResult.newState)
            }

            decayResult.pet
        }
}