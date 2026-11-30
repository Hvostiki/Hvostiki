package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import javax.inject.Inject

sealed class AccessResult {
    data object Owner : AccessResult()
    data object CoOwner : AccessResult()
    data object NoAccess : AccessResult()
    data object Unknown : AccessResult()
}

class VerifyPetAccessUseCase @Inject constructor(
    private val userRepository: UserRepository,
    private val pairRepository: PairRepository
) {
    suspend operator fun invoke(pet: Pet): AccessResult {
        val currentUserId = userRepository.getCurrentUserId() ?: return AccessResult.Unknown

        if (pet.profile.ownerUserId == currentUserId) {
            return AccessResult.Owner
        }

        val pairId = pet.profile.currentPairId ?: return AccessResult.NoAccess

        return when (val pairResult = pairRepository.getPair(pairId)) {
            is DomainResult.Failure -> AccessResult.Unknown
            is DomainResult.Success -> {
                val pair = pairResult.data
                when {
                    pair == null -> AccessResult.NoAccess
                    pair.userId1 == currentUserId -> AccessResult.CoOwner
                    pair.status == PairStatus.ACTIVE && pair.userId2 == currentUserId -> AccessResult.CoOwner
                    else -> AccessResult.NoAccess
                }
            }
        }
    }
}
