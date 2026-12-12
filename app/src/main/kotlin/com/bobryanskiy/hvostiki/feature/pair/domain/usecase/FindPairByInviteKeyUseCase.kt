package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.model.PetPair
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import javax.inject.Inject

class FindPairByInviteKeyUseCase @Inject constructor(
    private val pairRepository: PairRepository,
    private val userRepository: UserRepository
) {
    suspend operator fun invoke(inviteCode: String): PairResult<PetPair> {
        if (userRepository.getCurrentUserId() == null) {
            return DomainResult.Failure(PairError.NotAuthenticated)
        }

        if (inviteCode.isBlank()) {
            return DomainResult.Failure(PairError.InvalidInput)
        }

        return pairRepository.findPairByInviteKey(inviteCode.uppercase())
    }
}
