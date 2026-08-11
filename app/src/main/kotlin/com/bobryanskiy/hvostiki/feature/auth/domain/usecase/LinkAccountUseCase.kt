package com.bobryanskiy.hvostiki.feature.auth.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PetError
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject
import kotlin.math.abs

sealed class LinkAccountResult {
    data object Success : LinkAccountResult()
    data class Conflict(val localPet: Pet, val remotePet: Pet) : LinkAccountResult()
}

/**
 * UseCase для связывания локального аккаунта с облачным.
 *
 * Сценарии:
 * - А: Локальный есть, в облаке нет → пушим локального (Гость → Регистрация)
 * - Б: Локального нет, в облаке есть → тянем из облака (Новое устройство)
 * - В: Оба есть → проверяем timestamps, при большом расхождении — конфликт
 * - Г: Ни там ни там → успех (создаст позже)
 */
class LinkAccountUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val petRepository: PetRepository,
    private val sessionRepository: SessionRepository,
    private val logger: AppLogger
) {

    companion object {
        private const val TAG = "LinkAccount"
        private const val AUTO_RESOLVE_THRESHOLD_MS = 60_000L
    }

    suspend operator fun invoke(): PetResult<LinkAccountResult> {
        val currentUserId = authRepository.getCurrentUserId()
            ?: return DomainResult.Failure(PetError.NotAuthenticated)

        val activePetId = sessionRepository.getActivePetId()
        val localPet = activePetId?.let { petRepository.getPetById(it).getOrNull() }

        val remotePetsResult = petRepository.syncPetsForOwner(currentUserId)
        if (remotePetsResult is DomainResult.Failure) {
            logger.e(TAG, "Failed to sync remote pets: ${remotePetsResult.error}")
            return DomainResult.Failure(remotePetsResult.error)
        }
        val remotePet = (remotePetsResult as DomainResult.Success).data.firstOrNull()

        return when {
            // Сценарий А: Только локальный → пушим в облако
            localPet != null && remotePet == null -> {
                logger.d(TAG, "Scenario A: local only → push to cloud")
                val updatedPet = localPet.copy(
                    profile = localPet.profile.copy(ownerUserId = currentUserId)
                )
                val saveResult = petRepository.savePet(updatedPet)
                if (saveResult is DomainResult.Failure) {
                    return DomainResult.Failure(saveResult.error)
                }
                DomainResult.Success(LinkAccountResult.Success)
            }

            // Сценарий Б: Только remote → используем его
            localPet == null && remotePet != null -> {
                logger.d(TAG, "Scenario B: remote only → pull from cloud")
                sessionRepository.saveActivePetId(remotePet.id)
                DomainResult.Success(LinkAccountResult.Success)
            }

            // Сценарий В: КОНФЛИКТ — оба есть
            localPet != null && remotePet != null -> {
                val timeDiff = abs(localPet.stats.updatedAt - remotePet.stats.updatedAt)
                if (timeDiff < AUTO_RESOLVE_THRESHOLD_MS) {
                    // Разница < 1 мин — берём свежее автоматически
                    logger.d(TAG, "Scenario C1: small time diff → auto-resolve")
                    val winner = if (remotePet.stats.updatedAt > localPet.stats.updatedAt)
                        remotePet else localPet
                    val saveResult = petRepository.savePet(winner)
                    if (saveResult is DomainResult.Failure) {
                        return DomainResult.Failure(saveResult.error)
                    }
                    DomainResult.Success(LinkAccountResult.Success)
                } else {
                    // Большая разница — пусть пользователь выбирает
                    logger.d(TAG, "Scenario C2: large time diff → user choice")
                    DomainResult.Success(LinkAccountResult.Conflict(localPet, remotePet))
                }
            }

            // Сценарий Г: Ни там ни там
            else -> {
                logger.d(TAG, "Scenario D: no pets anywhere")
                DomainResult.Success(LinkAccountResult.Success)
            }
        }
    }
}
