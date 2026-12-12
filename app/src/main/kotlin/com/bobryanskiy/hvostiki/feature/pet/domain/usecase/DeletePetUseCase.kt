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
    companion object {
        private const val TAG = "DeletePet"
    }

    suspend operator fun invoke(petId: String, callerId: String): PetResult<Unit> =
        petRepository.getPetById(petId).getOrNull()?.let { pet ->
            if (pet.profile.ownerUserId != callerId) {
                DomainResult.Failure(PetError.ActionBlocked)
            } else {
                finishPairIfNeeded(pet.profile.currentPairId, callerId).let { pairResult ->
                    when (pairResult) {
                        is DomainResult.Failure -> pairResult
                        is DomainResult.Success -> deleteAndClearSession(petId, callerId)
                    }
                }
            }
        } ?: DomainResult.Failure(PetError.PetNotFound)

    private suspend fun finishPairIfNeeded(pairId: String?, callerId: String): PetResult<Unit> {
        if (pairId == null) return DomainResult.Success(Unit)
        val pair = pairRepository.getPair(pairId).getOrNull()
        if (pair == null || pair.status != PairStatus.ACTIVE) return DomainResult.Success(Unit)
        if (pair.userId1 != callerId) {
            logger.w(TAG, "Guest cannot delete shared pet while pair active")
            return DomainResult.Failure(PetError.ActionBlocked)
        }
        return when (val result = endSessionUseCase(pairId, callerId)) {
            is DomainResult.Failure -> DomainResult.Failure(result.error.toPetError())
            is DomainResult.Success -> DomainResult.Success(Unit)
        }
    }

    private suspend fun deleteAndClearSession(petId: String, callerId: String): PetResult<Unit> =
        when (val result = petRepository.deletePet(petId)) {
            is DomainResult.Failure -> result
            is DomainResult.Success -> {
                if (sessionRepository.getActivePetId() == petId) sessionRepository.clearActivePetId()
                userRepository.updateUserSession(callerId, petId = null, pairId = null)
                    .onFailure { logger.w(TAG, "Cloud session cleanup failed: $it") }
                DomainResult.Success(Unit)
            }
        }
}
