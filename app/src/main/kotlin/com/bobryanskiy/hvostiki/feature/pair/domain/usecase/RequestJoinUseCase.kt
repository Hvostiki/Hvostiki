package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import javax.inject.Inject

class RequestJoinUseCase @Inject constructor(
    private val pairRepository: PairRepository,
    private val userRepository: UserRepository
) {
    suspend operator fun invoke(pairId: String, guestId: String): PairResult<Unit> {
        if (pairId.isBlank() || guestId.isBlank()) {
            return DomainResult.Failure(PairError.InvalidInput)
        }

        // Сохраняем pairId в сессию гостя (для ожидания одобрения)
        //userRepository.updateUserSession(guestId, null, pairId)

        return pairRepository.requestJoin(pairId, guestId)
    }
}