package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.model.PetPair
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Завершает пару (только Host может вызвать).
 *
 * Логика:
 * 1. Валидирует входные параметры (через BaseSessionUseCase)
 * 2. Проверяет что пользователь — Host
 * 3. Проверяет что пара активна (через BaseSessionUseCase)
 * 4. Завершает пару в PairRepository
 * 5. Очищает связь у пета
 * 6. Очищает локальную сессию (через BaseSessionUseCase)
 */
class EndSessionUseCase @Inject constructor(
    pairRepository: PairRepository,
    logger: AppLogger,
    private val petRepository: PetRepository
) : BaseSessionUseCase(pairRepository, logger) {

    suspend operator fun invoke(pairId: String, callerId: String): PairResult<Unit> =
        when (val pairResult = validateAndGetPair(pairId, callerId)) {
            is DomainResult.Failure -> pairResult
            is DomainResult.Success -> endPair(pairId, callerId, pairResult.data)
        }

    private suspend fun endPair(
        pairId: String,
        callerId: String,
        pair: PetPair
    ): PairResult<Unit> =
        if (pair.userId1 != callerId) {
            logger.w(tag, "User $callerId is not host of pair $pairId")
            DomainResult.Failure(PairError.CreatorOnly)
        } else {
            when (val activeCheck = ensurePairActive(pair)) {
                is DomainResult.Failure -> activeCheck
                is DomainResult.Success -> finishEndingPair(pairId, callerId, pair)
            }
        }

    private suspend fun finishEndingPair(
        pairId: String,
        callerId: String,
        pair: PetPair
    ): PairResult<Unit> =
        when (val endResult = pairRepository.endSession(pairId, callerId)) {
            is DomainResult.Failure -> {
                logger.e(tag, "Failed to end pair $pairId in repository")
                endResult
            }
            is DomainResult.Success -> {
                try {
                    petRepository.updatePairId(pair.currentPetId, null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.w(tag, "Failed to clear pet's currentPairId", e)
                }
                logger.d(tag, "✅ Pair $pairId ended by host $callerId")
                DomainResult.Success(Unit)
            }
        }
}
