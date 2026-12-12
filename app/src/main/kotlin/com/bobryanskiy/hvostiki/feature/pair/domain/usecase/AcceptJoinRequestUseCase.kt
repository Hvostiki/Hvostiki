package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.model.PetPair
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
    ): PairResult<Unit> =
        if (pairId.isBlank() || guestId.isBlank() || callerId.isBlank()) {
            logger.w(TAG, "Invalid input: blank parameters")
            DomainResult.Failure(PairError.InvalidInput)
        } else {
            when (val pairResult = pairRepository.getPair(pairId)) {
                is DomainResult.Failure -> pairResult
                is DomainResult.Success -> pairResult.data?.let { pair ->
                    acceptIfAllowed(pair, pairId, guestId, callerId)
                } ?: DomainResult.Failure(PairError.PairNotFound)
            }
        }

    private suspend fun acceptIfAllowed(
        pair: PetPair,
        pairId: String,
        guestId: String,
        callerId: String
    ): PairResult<Unit> {
        val error = when {
            pair.userId1 != callerId -> PairError.CreatorOnly
            !pair.canAcceptRequests -> PairError.AlreadyJoined
            pair.pendingRequest?.guestId != guestId -> PairError.InvalidRequest
            else -> null
        }
        if (error != null) return DomainResult.Failure(error)

        val result = pairRepository.acceptJoinRequest(pairId, guestId)

        when (result) {
            is DomainResult.Success -> {
                logger.d(TAG, "✅ Guest $guestId joined pair $pairId")
                userRepository.updateUserSession(callerId, pair.currentPetId, pairId)
                    .onFailure { logger.w(TAG, "Session cache update failed: $it") }
            }
            is DomainResult.Failure -> {
                logger.e(TAG, "❌ Failed to accept join request: ${result.error}")
            }
        }

        return result
    }
}
