package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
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
    sessionRepository: SessionRepository,
    logger: AppLogger,
    private val userRepository: UserRepository
) : BaseSessionUseCase(pairRepository, sessionRepository, logger) {

    suspend operator fun invoke(pairId: String, userId: String): PairResult<Unit> {
        val pairResult = validateAndGetPair(pairId, userId)
        if (pairResult is DomainResult.Failure) return pairResult
        val pair = (pairResult as DomainResult.Success).data

        if (pair.userId1 == userId) {
            logger.w(tag, "User $userId is host, cannot leave — use EndSession instead")
            return DomainResult.Failure(PairError.CreatorOnly)
        }
        if (pair.userId2 != userId) {
            logger.w(tag, "User $userId is not a member of pair $pairId")
            return DomainResult.Failure(PairError.GuestOnly)
        }

        val activeCheck = ensurePairActive(pair)
        if (activeCheck is DomainResult.Failure) return activeCheck

        val leaveResult = pairRepository.leaveSession(pairId, userId)
        if (leaveResult is DomainResult.Failure) {
            logger.e(tag, "Failed to leave pair $pairId in repository")
            return leaveResult
        }

        clearUserSession()

        runCatching {
            userRepository.updateUserSession(userId, petId = null, pairId = null)
        }.onFailure { e ->
            logger.w(tag, "Failed to update user session: ${e.message}")
        }

        logger.d(tag, "✅ User $userId left pair $pairId")
        return DomainResult.Success(Unit)
    }
}