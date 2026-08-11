package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetPair
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository

/**
 * Базовый класс для UseCase, работающих с сессиями пар.
 *
 * Инкапсулирует общую логику:
 * - Валидация входных параметров
 * - Получение пары из репозитория
 * - Проверка статуса пары
 * - Очистка сессии
 */
abstract class BaseSessionUseCase(
    protected val pairRepository: PairRepository,
    protected val sessionRepository: SessionRepository,
    protected val logger: AppLogger
) {

    protected val tag: String
        get() = this::class.simpleName ?: "BaseSessionUseCase"

    /**
     * Валидирует входные параметры и возвращает пару.
     *
     * @return Success с PetPair или Failure с ошибкой
     */
    protected suspend fun validateAndGetPair(
        pairId: String,
        userId: String
    ): PairResult<PetPair> {
        if (pairId.isBlank() || userId.isBlank()) {
            logger.w(tag, "Invalid input: pairId or userId is blank")
            return DomainResult.Failure(PairError.InvalidInput)
        }

        val pairResult = pairRepository.getPair(pairId)
        if (pairResult is DomainResult.Failure) {
            logger.w(tag, "Failed to get pair $pairId: ${pairResult.error}")
            return pairResult
        }

        val pair = (pairResult as DomainResult.Success).data
        if (pair == null) {
            logger.w(tag, "Pair $pairId not found")
            return DomainResult.Failure(PairError.PairNotFound)
        }

        return DomainResult.Success(pair)
    }

    /**
     * Проверяет что пара активна.
     */
    protected fun ensurePairActive(pair: PetPair): PairResult<Unit> {
        if (pair.status != PairStatus.ACTIVE) {
            logger.w(tag, "Pair ${pair.id} is not ACTIVE (status=${pair.status})")
            return DomainResult.Failure(PairError.SessionNotActive)
        }
        return DomainResult.Success(Unit)
    }

    /**
     * Очищает локальную сессию пользователя.
     */
    protected suspend fun clearUserSession() {
        runCatching {
            sessionRepository.clearActivePairId()
            sessionRepository.clearPairStatus()
        }.onFailure { e ->
            logger.w(tag, "Failed to clear session: ${e.message}")
        }
    }
}