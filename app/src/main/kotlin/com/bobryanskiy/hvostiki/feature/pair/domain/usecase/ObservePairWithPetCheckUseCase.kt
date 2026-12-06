package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetPair
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import jakarta.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ObservePairWithPetCheckUseCase @Inject constructor(
    private val pairRepository: PairRepository,
    private val petRepository: PetRepository,
    private val userRepository: UserRepository,
    private val sessionRepository: SessionRepository,
    private val logger: AppLogger
) {
    companion object { private const val TAG = "PairPetCheck" }

    operator fun invoke(pairId: String): Flow<PetPair?> =
        pairRepository.observePair(pairId).map { pair ->
            if (pair == null || pair.status != PairStatus.ACTIVE) return@map pair
            if (petRepository.getPetById(pair.currentPetId).getOrNull() != null) return@map pair
            val exists = petRepository.petExistsRemotely(pair.currentPetId).getOrNull() ?: true
            if (exists) return@map pair

            logger.w(TAG, "Pair $pairId references missing pet ${pair.currentPetId}, treating as ended")
            sessionRepository.clearActivePetId()
            val uid = userRepository.getCurrentUserId()
            if (uid != null) {
                userRepository.updateUserSession(uid, petId = null, pairId = null)
                    .onFailure { logger.w(TAG, "Session cleanup failed: $it") }
            }
            null
        }
}
