package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import javax.inject.Inject

class CancelJoinRequestUseCase @Inject constructor(
    private val pairRepository: PairRepository
) {
    suspend operator fun invoke(pairId: String, guestId: String): PairResult<Unit> =
        pairRepository.cancelJoinRequest(pairId, guestId)
}
