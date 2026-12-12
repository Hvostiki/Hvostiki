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
        callerId: String
    ): PairResult<Unit> =
        if (pairId.isBlank() || callerId.isBlank()) {
            DomainResult.Failure(PairError.InvalidInput)
        } else {
            when (val pairResult = pairRepository.getPair(pairId)) {
                is DomainResult.Failure -> pairResult
                is DomainResult.Success -> pairResult.data?.let { pair ->
                    if (pair.userId1 == callerId) {
                        pairRepository.rejectJoinRequest(pairId)
                    } else {
                        DomainResult.Failure(PairError.CreatorOnly)
                    }
                } ?: DomainResult.Failure(PairError.PairNotFound)
            }
        }
}
