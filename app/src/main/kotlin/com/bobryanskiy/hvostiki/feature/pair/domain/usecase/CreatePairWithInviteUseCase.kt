package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import com.bobryanskiy.hvostiki.core.domain.util.NameLimits
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.util.ValidationUtils.getPairNameErrorResId
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import javax.inject.Inject

class CreatePairWithInviteUseCase @Inject constructor(
    private val pairRepository: PairRepository,
    private val userRepository: UserRepository,
    private val logger: AppLogger
) {
    companion object {
        private const val TAG = "CreatePairWithInvite"
    }

    suspend operator fun invoke(pairName: String, petId: String): PairResult<PairInviteData> {
        val trimmed = pairName.trim()
        val forbidden = trimmed.any { it.isISOControl() || it in "<>{}[]\\`" }
        if (trimmed.length !in NameLimits.PAIR_NAME_MIN..NameLimits.PAIR_NAME_MAX || forbidden) {
            logger.w(TAG, "Pair name validation failed")
            return DomainResult.Failure(PairError.InvalidInput)
        }

        val creatorId = userRepository.getCurrentUserId()
            ?: return DomainResult.Failure(PairError.NotAuthenticated)

        return when (val result = pairRepository.createPair(creatorId, trimmed, petId)) {
            is DomainResult.Success -> {
                val pair = result.data
                val invite = pair.inviteKey
                if (invite == null) {
                    logger.e(TAG, "Created pair ${pair.id} has no invite key")
                    DomainResult.Failure(PairError.InvalidRequest)
                } else {
                    logger.d(TAG, "✅ Pair ${pair.id} created with invite")
                    DomainResult.Success(
                        PairInviteData(
                            pairId = pair.id,
                            inviteCode = invite.code,
                            expiresAt = invite.expiresAt,
                            creatorId = creatorId
                        )
                    )
                }
            }
            is DomainResult.Failure -> {
                logger.e(TAG, "createPair failed: ${result.error}")
                result
            }
        }
    }
}

data class PairInviteData(
    val pairId: String,
    val inviteCode: String,
    val expiresAt: Long,
    val creatorId: String
)
