package com.bobryanskiy.hvostiki.feature.auth.domain.usecase

import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

class LogoutUseCase @Inject constructor(
    private val localTeardownUseCase: LocalTeardownUseCase,
    private val authRepository: AuthRepository,
    private val petRepository: PetRepository,
    private val logger: AppLogger
) {
    companion object {
        private const val TAG = "Logout"
        private const val SYNC_TIMEOUT_MS = 10_000L
    }

    suspend operator fun invoke() {
        if (authRepository.isLoggedIn()) {
            withTimeoutOrNull(SYNC_TIMEOUT_MS.milliseconds) {
                petRepository.syncAllPending()
            } ?: logger.w(TAG, "Logout sync timed out; pending changes will be lost")
        }
        localTeardownUseCase()
        if (authRepository.isLoggedIn()) {
            authRepository.signOut()
        }
    }
}
