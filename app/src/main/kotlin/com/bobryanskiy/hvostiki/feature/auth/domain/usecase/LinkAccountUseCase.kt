package com.bobryanskiy.hvostiki.feature.auth.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PetError
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject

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
    private val userRepository: UserRepository,
    private val logger: AppLogger
) {

    companion object {
        private const val TAG = "LinkAccount"
        private const val AUTO_RESOLVE_THRESHOLD_MS = 60_000L
    }

    suspend operator fun invoke(): PetResult<LinkAccountResult> {
        val currentUserId = authRepository.getCurrentUserId()
            ?: return DomainResult.Failure(PetError.NotAuthenticated)

        // 1. СНИМОК облака ДО любых локальных изменений и пушей
        val remotePetsResult = petRepository.syncPetsForOwner(currentUserId)
        if (remotePetsResult is DomainResult.Failure) {
            logger.e(TAG, "Failed to sync remote pets: ${remotePetsResult.error}")
            return DomainResult.Failure(remotePetsResult.error)
        }
        val remotePets = (remotePetsResult as DomainResult.Success).data
        val remotePet = remotePets.firstOrNull()

        // 2. Миграция owner — только для петов, которых НЕТ в облаке
        migrateOwnerForLocalPetsNotInCloud(
            currentUserId,
            remotePets.map { it.id }.toSet()
        )

        // 3. Локальный активный пет
        val activePetId = sessionRepository.getActivePetId()
        val localPet = activePetId?.let { petRepository.getPetById(it).getOrNull() }

        return when {
            // А: только локальный → пушим
            localPet != null && remotePet == null -> {
                logger.d(TAG, "Scenario A: local only → push to cloud")
                val updatedPet = localPet.copy(
                    profile = localPet.profile.copy(ownerUserId = currentUserId)
                )
                val saveResult = petRepository.savePet(updatedPet)
                if (saveResult is DomainResult.Failure) {
                    return DomainResult.Failure(saveResult.error)
                }
                sessionRepository.saveActivePetId(updatedPet.id)
                userRepository.updateUserSession(currentUserId, updatedPet.id, null)
                DomainResult.Success(LinkAccountResult.Success)
            }

            // Б: только remote → тянем
            localPet == null && remotePet != null -> {
                logger.d(TAG, "Scenario B: remote only → pull from cloud")
                sessionRepository.saveActivePetId(remotePet.id)
                userRepository.updateUserSession(currentUserId, remotePet.id, null)
                DomainResult.Success(LinkAccountResult.Success)
            }

            // В: ОБА существовали ДО логина → настоящий конфликт
            localPet != null && remotePet != null -> {
                if (localPet.id == remotePet.id) {
                    logger.d(TAG, "Scenario C0: same pet id → adopt remote")
                    sessionRepository.saveActivePetId(remotePet.id)
                    userRepository.updateUserSession(currentUserId, remotePet.id, null)
                    DomainResult.Success(LinkAccountResult.Success)
                } else {
                    logger.d(TAG, "Scenario C: different pets → user choice")
                    DomainResult.Success(LinkAccountResult.Conflict(localPet, remotePet))
                }
            }

            // Г: нигде ничего
            else -> {
                logger.d(TAG, "Scenario D: no pets anywhere")
                DomainResult.Success(LinkAccountResult.Success)
            }
        }
    }

    private suspend fun migrateOwnerForLocalPetsNotInCloud(
        currentUserId: String,
        remoteIds: Set<String>
    ) {
        val allLocalPets = petRepository.getAllActivePets().getOrNull() ?: emptyList()
        val needing = allLocalPets.filter {
            it.profile.ownerUserId == null && it.id !in remoteIds
        }
        if (needing.isEmpty()) {
            logger.d(TAG, "No pets need owner migration")
            return
        }
        logger.d(TAG, "Migrating owner for ${needing.size} pets")
        needing.forEach { pet ->
            petRepository.savePet(
                pet.copy(profile = pet.profile.copy(ownerUserId = currentUserId))
            )
        }
    }

    private suspend fun migrateOwnerForAllLocalPets(currentUserId: String) {
        val allLocalPets = petRepository.getAllActivePets().getOrNull() ?: emptyList()
        val petsNeedingMigration = allLocalPets.filter { it.profile.ownerUserId == null }

        if (petsNeedingMigration.isEmpty()) {
            logger.d(TAG, "No pets need owner migration")
            return
        }

        logger.d(TAG, "Migrating owner for ${petsNeedingMigration.size} pets")

        petsNeedingMigration.forEach { pet ->
            val updatedPet = pet.copy(
                profile = pet.profile.copy(ownerUserId = currentUserId)
            )
            petRepository.savePet(updatedPet)
        }
    }
}
