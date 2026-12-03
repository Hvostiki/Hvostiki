package com.bobryanskiy.hvostiki.feature.pet.presentation.coordinator

import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.AccessResult
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.VerifyPetAccessUseCase
import javax.inject.Inject

/**
 * Управляет доступом пользователя к питомцу.
 * Инкапсулирует проверку прав и очистку при потере доступа.
 */
class PetAccessController @Inject constructor(
    private val verifyPetAccessUseCase: VerifyPetAccessUseCase,
    private val petRepository: PetRepository,
    private val sessionRepository: SessionRepository,
    private val userRepository: UserRepository,
    private val logger: AppLogger
) {
    companion object {
        private const val TAG = "PetAccessController"
    }

    suspend fun ensureAccess(pet: Pet): Boolean {
        return when (verifyPetAccessUseCase(pet)) {
            AccessResult.Owner -> {
                logger.d(TAG, "✅ User is owner of pet ${pet.id}")
                true
            }
            AccessResult.CoOwner -> {
                logger.d(TAG, "✅ User is co-owner of pet ${pet.id}")
                true
            }
            AccessResult.NoAccess -> {
                logger.w(TAG, "⚠️ User lost access to pet ${pet.id}, cleaning up")
                cleanup(pet.id)
                false
            }
            AccessResult.Unknown -> {
                logger.w(TAG, "⏸️ User ID unknown, keeping pet ${pet.id} alive")
                true
            }
        }
    }

    private suspend fun cleanup(petId: String) {
        petRepository.deletePetLocal(petId)
        sessionRepository.clearActivePetId()
        val uid = userRepository.getCurrentUserId()
        if (uid != null) {
            userRepository.updateUserSession(uid, petId = null, pairId = null)
                .onFailure { logger.w(TAG, "Cloud session cleanup failed: $it") }
        }
        logger.d(TAG, "🧹 Local-only cleanup for pet $petId")
    }
}
