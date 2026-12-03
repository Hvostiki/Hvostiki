package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PetError
import com.bobryanskiy.hvostiki.core.domain.error.toPetError
import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.EndSessionUseCase
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject

class DeletePetUseCase @Inject constructor(
    private val petRepository: PetRepository,
    private val pairRepository: PairRepository,
    private val endSessionUseCase: EndSessionUseCase,
    private val userRepository: UserRepository,
    private val sessionRepository: SessionRepository,
    private val logger: AppLogger
) {
    companion object { private const val TAG = "DeletePet" }

    suspend operator fun invoke(petId: String, callerId: String): PetResult<Unit> {
        val pet = petRepository.getPetById(petId).getOrNull()
            ?: return DomainResult.Failure(PetError.PetNotFound)
        if (pet.profile.ownerUserId != callerId) {
            return DomainResult.Failure(PetError.NotAuthenticated)
        }

        val pairId = pet.profile.currentPairId
        if (pairId != null) {
            val pair = pairRepository.getPair(pairId).getOrNull()
            if (pair != null && pair.status == PairStatus.ACTIVE) {
                if (pair.userId1 != callerId) {
                    logger.w(TAG, "Guest cannot delete shared pet while pair active")
                    return DomainResult.Failure(PetError.ActionBlocked)
                }
                val end = endSessionUseCase(pairId, callerId)
                if (end is DomainResult.Failure) {
                    return DomainResult.Failure(end.error.toPetError())
                }
            }
        }

        val deleted = petRepository.deletePet(petId)
        if (deleted is DomainResult.Failure) return deleted

        if (sessionRepository.getActivePetId() == petId) sessionRepository.clearActivePetId()
        userRepository.updateUserSession(callerId, petId = null, pairId = null)
            .onFailure { logger.w(TAG, "Cloud session cleanup failed: $it") }
        return DomainResult.Success(Unit)
    }
}
