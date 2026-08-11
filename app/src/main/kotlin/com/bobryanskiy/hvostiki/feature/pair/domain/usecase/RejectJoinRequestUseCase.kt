package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import javax.inject.Inject

class RejectJoinRequestUseCase @Inject constructor(
    private val pairRepository: PairRepository
) {
    suspend operator fun invoke(
        pairId: String,
        guestId: String,
        callerId: String
    ): PairResult<Unit> {
        if (pairId.isBlank() || callerId.isBlank()) {
            return DomainResult.Failure(PairError.InvalidInput)
        }

        val pairResult = pairRepository.getPair(pairId)
        if (pairResult is DomainResult.Failure) return pairResult
        val pair = (pairResult as DomainResult.Success).data
            ?: return DomainResult.Failure(PairError.PairNotFound)

        if (pair.userId1 != callerId) {
            return DomainResult.Failure(PairError.CreatorOnly)
        }

        return pairRepository.rejectJoinRequest(pairId, guestId, callerId)
    }
}