package com.bobryanskiy.hvostiki.feature.auth.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PetError
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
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
    companion object { private const val TAG = "LinkAccount" }

    suspend operator fun invoke(): PetResult<LinkAccountResult> {
        val currentUserId = authRepository.getCurrentUserId()
            ?: return DomainResult.Failure(PetError.NotAuthenticated)

        // 0. Новое устройство: восстанавливаем пет-слот из облака
        if (sessionRepository.getActivePetId() == null) {
            userRepository.getUser(currentUserId).getOrNull()
                ?.activePetId?.let { sessionRepository.saveActivePetId(it) }
        }

        // 1. Снимок облака до локальных изменений
        val remotePetsResult = petRepository.syncPetsForOwner(currentUserId)
        if (remotePetsResult is DomainResult.Failure) return DomainResult.Failure(remotePetsResult.error)
        val remotePets = (remotePetsResult as DomainResult.Success).data
        val remotePet = remotePets.firstOrNull()

        // 2. Миграция owner только для петов без владельца
        migrateOwnerForLocalPetsNotInCloud(currentUserId, remotePets.map { it.id }.toSet())

        // 3. Локальный активный пет
        val localPet = sessionRepository.getActivePetId()
            ?.let { petRepository.getPetById(it).getOrNull() }

        return when {
            localPet != null && remotePet == null -> {
                val owner = localPet.profile.ownerUserId
                if (owner != null && owner != currentUserId) {
                    logger.d(TAG, "Scenario A skipped: local pet owned by another user")
                    sessionRepository.saveActivePetId(localPet.id)
                    DomainResult.Success(LinkAccountResult.Success)
                } else {
                    logger.d(TAG, "Scenario A: local only → push to cloud")
                    val updatedPet = localPet.copy(
                        profile = localPet.profile.copy(ownerUserId = currentUserId)
                    )
                    val saveResult = petRepository.savePet(updatedPet)
                    if (saveResult is DomainResult.Failure) return DomainResult.Failure(saveResult.error)
                    sessionRepository.saveActivePetId(updatedPet.id)
                    userRepository.updateActivePet(currentUserId, updatedPet.id)
                        .onFailure { logger.w(TAG, "Pointer update failed: $it") }
                    DomainResult.Success(LinkAccountResult.Success)
                }
            }
            localPet == null && remotePet != null -> {
                logger.d(TAG, "Scenario B: remote only → pull")
                sessionRepository.saveActivePetId(remotePet.id)
                userRepository.updateActivePet(currentUserId, remotePet.id)
                    .onFailure { logger.w(TAG, "Pointer update failed: $it") }
                DomainResult.Success(LinkAccountResult.Success)
            }
            localPet != null && remotePet != null -> {
                if (localPet.id == remotePet.id) {
                    logger.d(TAG, "Scenario C0: same pet id → adopt remote")
                    sessionRepository.saveActivePetId(remotePet.id)
                    userRepository.updateActivePet(currentUserId, remotePet.id)
                        .onFailure { logger.w(TAG, "Pointer update failed: $it") }
                    DomainResult.Success(LinkAccountResult.Success)
                } else {
                    logger.d(TAG, "Scenario C: different pets → user choice")
                    DomainResult.Success(LinkAccountResult.Conflict(localPet, remotePet))
                }
            }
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
        if (needing.isEmpty()) return
        needing.forEach { pet ->
            petRepository.savePet(
                pet.copy(profile = pet.profile.copy(ownerUserId = currentUserId))
            )
        }
    }
}
