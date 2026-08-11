package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.EndSessionUseCase
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject

/**
 * Обрабатывает смерть пета: завершает пару и чистит все связанные сессии.
 *
 * Это оркестрация нескольких репозиториев = бизнес-логика, поэтому domain.
 * Android side effects (отмена алармов) здесь НЕ живут —
 * они остаются в presentation (координатор).
 */
class HandlePetDeathUseCase @Inject constructor(
    private val endSessionUseCase: EndSessionUseCase,
    private val petRepository: PetRepository,
    private val userRepository: UserRepository,
    private val sessionRepository: SessionRepository,
    private val logger: AppLogger
) {

    companion object {
        private const val TAG = "HandlePetDeath"
    }

    suspend operator fun invoke(pet: Pet) {
        logger.d(TAG, "🪦 Pet ${pet.id} died (${pet.lifeState.deathCause}), cleaning up pair")

        val pairId = pet.profile.currentPairId
        val userId = pet.profile.ownerUserId

        if (pairId != null && userId != null) {
            when (val result = endSessionUseCase(pairId, userId)) {
                is DomainResult.Success -> {
                    logger.d(TAG, "✅ Pair $pairId marked as ENDED")
                    runCatching { petRepository.updatePairId(pet.id, null) }
                    runCatching { userRepository.updateUserSession(userId, pet.id, null) }
                    runCatching { sessionRepository.clearActivePairId() }
                }
                is DomainResult.Failure -> {
                    logger.e(TAG, "⚠️ Failed to end pair after pet death: ${result.error}")
                }
            }
        }
    }
}