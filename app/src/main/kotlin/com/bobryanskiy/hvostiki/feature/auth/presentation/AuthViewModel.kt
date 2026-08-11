package com.bobryanskiy.hvostiki.feature.auth.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bobryanskiy.hvostiki.R
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.UserResult
import com.bobryanskiy.hvostiki.feature.auth.domain.usecase.LinkAccountResult
import com.bobryanskiy.hvostiki.feature.auth.domain.usecase.LinkAccountUseCase
import com.bobryanskiy.hvostiki.core.domain.error.toUiErrorStringRes
import com.bobryanskiy.hvostiki.core.util.ValidationUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class AuthUiState {
    data object Idle : AuthUiState()
    data object Loading : AuthUiState()
    data object Success : AuthUiState()
    data class Error(val messageResId: Int) : AuthUiState()
    data class Conflict(
        val localPet: Pet,
        val remotePet: Pet
    ) : AuthUiState()
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val linkAccountUseCase: LinkAccountUseCase,
    private val sessionRepository: SessionRepository,
    private val petRepository: PetRepository,
    private val logger: AppLogger
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val _linkConflict = MutableStateFlow<Pair<Pet, Pet>?>(null)
    val linkConflict: StateFlow<Pair<Pet, Pet>?> = _linkConflict.asStateFlow()

    companion object {
        private const val TAG = "AuthVM"
    }

    private fun executeAuthAction(authOperation: suspend () -> UserResult<Unit>) {
        _uiState.value = AuthUiState.Loading
        viewModelScope.launch {
            when (val result = authOperation()) {
                is DomainResult.Success -> {
                    when (val linkResult = linkAccountUseCase()) {
                        is DomainResult.Success -> {
                            when (val data = linkResult.data) {
                                is LinkAccountResult.Success -> {
                                    logger.d(TAG, "Account linked successfully")
                                    _uiState.value = AuthUiState.Success
                                }
                                is LinkAccountResult.Conflict -> {
                                    logger.w(TAG, "Link conflict detected")
                                    _linkConflict.value = Pair(data.localPet, data.remotePet)
                                    _uiState.value = AuthUiState.Conflict(
                                        localPet = data.localPet,
                                        remotePet = data.remotePet
                                    )
                                }
                            }
                        }
                        is DomainResult.Failure -> {
                            logger.w(TAG, "Link failed: ${linkResult.error}")
                            _uiState.value = AuthUiState.Success
                        }
                    }
                }
                is DomainResult.Failure -> {
                    _uiState.value = AuthUiState.Error(result.error.toUiErrorStringRes())
                }
            }
        }
    }

    fun resolveConflict(chooseLocal: Boolean) {
        val conflict = _linkConflict.value ?: return
        viewModelScope.launch {
            val winner = if (chooseLocal) conflict.first else conflict.second
            petRepository.savePet(winner)
            sessionRepository.saveActivePetId(winner.id)
            _linkConflict.value = null

            _uiState.value = AuthUiState.Success
        }
    }

    fun login(email: String, password: String) {
        val emailError = ValidationUtils.getEmailErrorResId(email)
        val passwordError = ValidationUtils.getPasswordErrorResId(password)

        if (emailError != null || passwordError != null) {
            _uiState.value = AuthUiState.Error(
                emailError ?: passwordError ?: R.string.error_unknown
            )
            return
        }

        executeAuthAction { authRepository.signIn(email, password) }
    }

    fun register(email: String, password: String) {
        val emailError = ValidationUtils.getEmailErrorResId(email)
        val passwordError = ValidationUtils.getPasswordErrorResId(password)

        if (emailError != null || passwordError != null) {
            _uiState.value = AuthUiState.Error(
                emailError ?: passwordError ?: R.string.error_unknown
            )
            return
        }

        executeAuthAction { authRepository.signUp(email, password) }
    }
}
