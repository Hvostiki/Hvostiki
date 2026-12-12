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

/**
 * Покидает пару (только Guest может вызвать).
 *
 * Логика:
 * 1. Валидирует входные параметры (через BaseSessionUseCase)
 * 2. Проверяет что пользователь — Guest (не Host)
 * 3. Проверяет что пара активна (через BaseSessionUseCase)
 * 4. Покидает пару в PairRepository
 * 5. Очищает локальную сессию (через BaseSessionUseCase)
 * 6. Обновляет сессию пользователя в Firestore
 */
class LeaveSessionUseCase @Inject constructor(
    pairRepository: PairRepository,
    logger: AppLogger,
    private val userRepository: UserRepository
) : BaseSessionUseCase(pairRepository, logger) {

    suspend operator fun invoke(pairId: String, userId: String): PairResult<Unit> =
        when (val pairResult = validateAndGetPair(pairId, userId)) {
            is DomainResult.Failure -> pairResult
            is DomainResult.Success -> leaveIfAllowed(pairId, userId, pairResult.data)
        }

    private suspend fun leaveIfAllowed(
        pairId: String,
        userId: String,
        pair: PetPair
    ): PairResult<Unit> =
        when {
            pair.userId1 == userId -> {
                logger.w(tag, "User $userId is host, cannot leave - use EndSession instead")
                DomainResult.Failure(PairError.CreatorOnly)
            }

            pair.userId2 != userId -> {
                logger.w(tag, "User $userId is not a member of pair $pairId")
                DomainResult.Failure(PairError.GuestOnly)
            }

            else -> when (val activeCheck = ensurePairActive(pair)) {
                is DomainResult.Failure -> activeCheck
                is DomainResult.Success -> finishLeavingPair(pairId, userId)
            }
        }

    private suspend fun finishLeavingPair(pairId: String, userId: String): PairResult<Unit> =
        when (val result = pairRepository.leaveSession(pairId, userId)) {
            is DomainResult.Failure -> {
                logger.e(tag, "Failed to leave pair $pairId in repository")
                result
            }

            is DomainResult.Success -> {
                userRepository.updateUserSession(userId, petId = null, pairId = null)
                    .onFailure { logger.w(tag, "Failed to update user session: $it") }
                logger.d(tag, "✅ User $userId left pair $pairId")
                DomainResult.Success(Unit)
            }
        }
}
