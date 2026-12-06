package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PetError
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeState
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetProfile
import com.bobryanskiy.hvostiki.core.domain.model.PetStats
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.core.domain.util.IdGenerator
import com.bobryanskiy.hvostiki.core.domain.util.NameLimits
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject

class CreatePetUseCase @Inject constructor(
    private val petRepository: PetRepository,
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
    private val balanceConfigRepository: BalanceConfigRepository,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val userRepository: UserRepository,
    private val logger: AppLogger
) {
    suspend operator fun invoke(name: String): PetResult<String> {
        val trimmed = name.trim()

        if (trimmed.length !in NameLimits.PET_NAME_MIN..NameLimits.PET_NAME_MAX) {
            return DomainResult.Failure(PetError.InvalidInput)
        }

        val existingActive = sessionRepository.getActivePetId()
            ?.let { petRepository.getPetById(it).getOrNull() }
        if (existingActive != null && !existingActive.lifeState.isTerminal()) {
            logger.d(TAG, "Active pet already exists, returning it (idempotent create)")
            return DomainResult.Success(existingActive.id)
        }

        val ownerId = authRepository.getCurrentUserId()
        val now = clock.currentTimeMillis()
        val id = idGenerator.generate()
        val initialStat = balanceConfigRepository.get().initialStatValue

        val newPet = Pet(
            id = id,
            profile = PetProfile(
                name = trimmed,
                ownerUserId = ownerId,
                currentPairId = null,
                createdAt = now,
                abandonedAt = null
            ),
            stats = PetStats(
                initialStat,
                initialStat,
                initialStat,
                initialStat,
                now),
            lifeState = PetLifeState(PetLifeStatus.NORMAL, null)
        )

        val saveResult = petRepository.createPet(newPet)
        if (saveResult is DomainResult.Failure) return saveResult

        sessionRepository.saveActivePetId(newPet.id)
        if (ownerId != null) {
            userRepository.updateActivePet(ownerId, newPet.id)
                .onFailure { logger.w(TAG, "Cloud pet pointer write failed: $it") }
        }
        return DomainResult.Success(newPet.id)
    }

    companion object { private const val TAG = "CreatePet"}
}
