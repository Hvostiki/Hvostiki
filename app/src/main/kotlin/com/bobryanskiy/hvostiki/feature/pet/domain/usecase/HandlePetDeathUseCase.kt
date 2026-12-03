package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.EndSessionUseCase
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
    private val userRepository: UserRepository,
    private val sessionRepository: SessionRepository,
    private val logger: AppLogger
) {
    companion object { private const val TAG = "HandlePetDeath" }

    suspend operator fun invoke(pet: Pet) {
        logger.d(TAG, "🪦 Pet ${pet.id} died (${pet.lifeState.deathCause}), cleaning up")

        val currentUid = userRepository.getCurrentUserId()
        val pairId = pet.profile.currentPairId
        val ownerId = pet.profile.ownerUserId

        if (pairId != null && ownerId != null && ownerId == currentUid) {
            when (val result = endSessionUseCase(pairId, ownerId)) {
                is DomainResult.Success -> logger.d(TAG, "✅ Pair $pairId marked as ENDED")
                is DomainResult.Failure -> logger.e(TAG, "⚠️ Failed to end pair after pet death: ${result.error}")
            }
        }

        sessionRepository.clearActivePetId()
        if (currentUid != null) {
            userRepository.updateUserSession(currentUid, petId = null, pairId = null)
                .onFailure { logger.w(TAG, "Cloud session cleanup failed: $it") }
        }
    }
}
