package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import javax.inject.Inject

class AcceptJoinRequestUseCase @Inject constructor(
    private val pairRepository: PairRepository,
    private val userRepository: UserRepository,
    private val logger: AppLogger
) {

    companion object {
        private const val TAG = "AcceptJoinRequest"
    }

    suspend operator fun invoke(
        pairId: String,
        guestId: String,
        callerId: String
    ): PairResult<Unit> {
        if (pairId.isBlank() || guestId.isBlank() || callerId.isBlank()) {
            logger.w(TAG, "Invalid input: blank parameters")
            return DomainResult.Failure(PairError.InvalidInput)
        }

        val pairResult = pairRepository.getPair(pairId)
        if (pairResult is DomainResult.Failure) return pairResult
        val pair = (pairResult as DomainResult.Success).data
            ?: return DomainResult.Failure(PairError.PairNotFound)

        if (pair.userId1 != callerId) {
            return DomainResult.Failure(PairError.CreatorOnly)
        }

        if (!pair.canAcceptRequests) {
            return DomainResult.Failure(PairError.AlreadyJoined)
        }

        val pendingRequest = pair.pendingRequest
            ?: return DomainResult.Failure(PairError.InvalidRequest)

        if (pendingRequest.guestId != guestId) {
            return DomainResult.Failure(PairError.InvalidRequest)
        }

        val hostPetId = pair.currentPetId
        val result = pairRepository.acceptJoinRequest(pairId, guestId, callerId)

        when (result) {
            is DomainResult.Success -> {
                logger.d(TAG, "✅ Guest $guestId joined pair $pairId")
                userRepository.updateUserSession(callerId, hostPetId, pairId)
                    .onFailure { logger.w(TAG, "Session cache update failed: $it") }
            }
            is DomainResult.Failure -> {
                logger.e(TAG, "❌ Failed to accept join request: ${result.error}")
            }
        }

        return result
    }
}
