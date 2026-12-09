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

        val failures = mutableListOf<String>()

        // 1. Мои pending-запросы в чужие пары
        pairRepository.getPairsWherePendingGuest(uid).getOrNull()?.forEach { pair ->
            if (pairRepository.cancelJoinRequest(pair.id, uid) !is DomainResult.Success)
                failures += "cancelJoin:${pair.id}"
        }

        // 2. Пары, где я гость
        pairRepository.getPairsWhereGuest(uid).getOrNull()?.forEach { pair ->
            if (pair.status == PairStatus.ACTIVE) {
                if (pairRepository.leaveSession(pair.id, uid) !is DomainResult.Success)
                    failures += "leave:${pair.id}"
            }
        }

        // 3. Пары, где я хост: завершить и удалить
        pairRepository.getPairsWhereHost(uid).getOrNull()?.forEach { pair ->
            if (pair.status == PairStatus.ACTIVE) {
                if (pairRepository.endSession(pair.id, uid) !is DomainResult.Success)
                    failures += "end:${pair.id}"
            }
            if (pairRepository.deletePair(pair.id) !is DomainResult.Success)
                failures += "deletePair:${pair.id}"
        }

        // 4. Мои петы из облака
        petRepository.syncPetsForOwner(uid).getOrNull()?.forEach { pet ->
            if (petRepository.deletePet(pet.id) !is DomainResult.Success)
                failures += "deletePet:${pet.id}"
        }

        // 5. users-док
        localTeardownUseCase()
        if (userRepository.deleteProfile(uid) !is DomainResult.Success)
            failures += "deleteProfile"

        // 6. Auth удаляем ТОЛЬКО после полной облачной зачистки (data-deletion compliance):
        // иначе аккаунт исчезнет, а документы останутся сиротами навсегда
        if (failures.isNotEmpty()) {
            logger.e(TAG, "Cloud cleanup incomplete, account kept: $failures")
            return false
        }
        val ok = authRepository.deleteAccount() is DomainResult.Success

        // 7. Локальная зачистка (та же, что в logout)
        logger.d(TAG, "Account deletion finished: $ok")
        return ok
    }
}
