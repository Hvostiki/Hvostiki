package com.bobryanskiy.hvostiki.feature.auth.domain.usecase

import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import javax.inject.Inject

class LogoutUseCase @Inject constructor(
    private val localTeardownUseCase: LocalTeardownUseCase,
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke() {
        localTeardownUseCase()
        if (authRepository.isLoggedIn()) {
            authRepository.signOut()
        }
    }
}
