package com.bobryanskiy.hvostiki.feature.auth.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject

class DeleteAccountUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val pairRepository: PairRepository,
    private val petRepository: PetRepository,
    private val localTeardownUseCase: LocalTeardownUseCase,
    private val logger: AppLogger
) {
    companion object { private const val TAG = "DeleteAccount" }

    suspend operator fun invoke(password: String): Boolean {
        if (authRepository.reauthenticate(password) !is DomainResult.Success) return false
        val uid = authRepository.getCurrentUserId() ?: return false

        // 1. Мои pending-запросы в чужие пары
        pairRepository.getPairsWherePendingGuest(uid).getOrNull()?.forEach { pair ->
            pairRepository.cancelJoinRequest(pair.id, uid)
        }

        // 2. Пары, где я гость
        pairRepository.getPairsWhereGuest(uid).getOrNull()?.forEach { pair ->
            if (pair.status == PairStatus.ACTIVE) {
                pairRepository.leaveSession(pair.id, uid)
            }
        }

        // 3. Пары, где я хост: завершить и удалить
        pairRepository.getPairsWhereHost(uid).getOrNull()?.forEach { pair ->
            if (pair.status == PairStatus.ACTIVE) {
                pairRepository.endSession(pair.id, uid)
            }
            pairRepository.deletePair(pair.id)
        }

        // 4. Мои петы из облака
        petRepository.syncPetsForOwner(uid).getOrNull()?.forEach { pet ->
            petRepository.deletePet(pet.id)
        }

        // 5. users-док
        localTeardownUseCase()
        userRepository.deleteProfile(uid)

        // 6. Auth-аккаунт
        val ok = authRepository.deleteAccount() is DomainResult.Success

        // 7. Локальная зачистка (та же, что в logout)
        logger.d(TAG, "Account deletion finished: $ok")
        return ok
    }
}
