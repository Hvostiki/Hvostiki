package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetPair
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import javax.inject.Inject

class KickPartnerUseCase @Inject constructor(
    private val pairRepository: PairRepository,
    private val logger: AppLogger
) {
    companion object {
        private const val TAG = "KickPartnerUseCase"
    }

    suspend operator fun invoke(pairId: String, callerId: String): PairResult<Unit> =
        if (pairId.isBlank() || callerId.isBlank()) {
            logger.w(TAG, "Invalid input: pairId or callerId is blank")
            DomainResult.Failure(PairError.InvalidInput)
        } else {
            when (val pairResult = pairRepository.getPair(pairId)) {
                is DomainResult.Failure -> {
                    logger.w(TAG, "Failed to get pair $pairId: ${pairResult.error}")
                    pairResult
                }

                is DomainResult.Success -> pairResult.data?.let { pair ->
                    kickIfAllowed(pairId, callerId, pair)
                } ?: run {
                    logger.w(TAG, "Pair $pairId not found")
                    DomainResult.Failure(PairError.PairNotFound)
                }
            }
        }

    private suspend fun kickIfAllowed(
        pairId: String,
        callerId: String,
        pair: PetPair
    ): PairResult<Unit> =
        when {
            pair.userId1 != callerId -> {
                logger.w(TAG, "User $callerId tried to kick from pair $pairId but is not host")
                DomainResult.Failure(PairError.CreatorOnly)
            }

            pair.status != PairStatus.ACTIVE -> {
                logger.w(TAG, "Pair $pairId is not ACTIVE (status=${pair.status}), can't kick")
                DomainResult.Failure(PairError.SessionNotActive)
            }

            pair.userId2 == null -> {
                logger.w(TAG, "Pair $pairId has no guest to kick")
                DomainResult.Failure(PairError.PairNotFound)
            }

            else -> finishKick(pairId, callerId, pair.userId2)
        }

    private suspend fun finishKick(pairId: String, callerId: String, guestId: String): PairResult<Unit> =
        when (val result = pairRepository.kickPartner(pairId)) {
            is DomainResult.Failure -> {
                logger.e(TAG, "Failed to kick guest from pair $pairId")
                result
            }

            is DomainResult.Success -> {
                logger.d(TAG, "✅ Host $callerId kicked guest $guestId from pair $pairId")
                DomainResult.Success(Unit)
            }
        }
}
