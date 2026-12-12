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

        failures += cleanupPendingRequests(uid)
        failures += cleanupGuestPairs(uid)
        failures += cleanupHostPairs(uid)
        failures += cleanupOwnedPets(uid)

        localTeardownUseCase()
        if (userRepository.deleteProfile(uid) !is DomainResult.Success)
            failures += "deleteProfile"

        if (failures.isNotEmpty()) {
            logger.e(TAG, "Cloud cleanup incomplete, account kept: $failures")
            return false
        }
        val ok = authRepository.deleteAccount() is DomainResult.Success

        logger.d(TAG, "Account deletion finished: $ok")
        return ok
    }

    private suspend fun cleanupPendingRequests(uid: String): List<String> {
        val failures = mutableListOf<String>()
        when (val pending = pairRepository.getPairsWherePendingGuest(uid)) {
            is DomainResult.Success -> pending.data.forEach { pair ->
                if (pairRepository.cancelJoinRequest(pair.id, uid) !is DomainResult.Success)
                    failures += "cancelJoin:${pair.id}"
            }

            is DomainResult.Failure -> failures += "listPending:${pending.error}"
        }
        return failures
    }

    private suspend fun cleanupGuestPairs(uid: String): List<String> {
        val failures = mutableListOf<String>()
        when (val guest = pairRepository.getPairsWhereGuest(uid)) {
            is DomainResult.Success -> guest.data.forEach { pair ->
                if (pair.status == PairStatus.ACTIVE &&
                    pairRepository.leaveSession(pair.id, uid) !is DomainResult.Success
                ) failures += "leave:${pair.id}"
            }

            is DomainResult.Failure -> failures += "listGuest:${guest.error}"
        }
        return failures
    }

    private suspend fun cleanupHostPairs(uid: String): List<String> {
        val failures = mutableListOf<String>()
        when (val host = pairRepository.getPairsWhereHost(uid)) {
            is DomainResult.Success -> host.data.forEach { pair ->
                if (pair.status == PairStatus.ACTIVE &&
                    pairRepository.endSession(pair.id, uid) !is DomainResult.Success
                ) failures += "end:${pair.id}"
                if (pairRepository.deletePair(pair.id) !is DomainResult.Success)
                    failures += "deletePair:${pair.id}"
            }

            is DomainResult.Failure -> failures += "listHost:${host.error}"
        }
        return failures
    }

    private suspend fun cleanupOwnedPets(uid: String): List<String> {
        val failures = mutableListOf<String>()
        when (val owned = petRepository.syncPetsForOwner(uid)) {
            is DomainResult.Success -> owned.data.forEach { pet ->
                if (petRepository.deletePet(pet.id) !is DomainResult.Success)
                    failures += "deletePet:${pet.id}"
            }

            is DomainResult.Failure -> failures += "listPets:${owned.error}"
        }
        return failures
    }
}
