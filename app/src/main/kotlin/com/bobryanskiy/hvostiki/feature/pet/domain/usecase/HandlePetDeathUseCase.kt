package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.EndSessionUseCase
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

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
                    try { petRepository.updatePairId(petId = pet.id, pairId = null) }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { logger.w(TAG, "Failed to clear pairId", e) }

                    try { userRepository.updateUserSession(uid = userId, petId = pet.id, pairId = null) }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { logger.w(TAG, "Failed to update user session", e) }
                }
                is DomainResult.Failure -> {
                    logger.e(TAG, "⚠️ Failed to end pair after pet death: ${result.error}")
                }
            }
        }
    }
}
