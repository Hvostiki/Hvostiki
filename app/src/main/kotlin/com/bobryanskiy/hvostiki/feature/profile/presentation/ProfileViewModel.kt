package com.bobryanskiy.hvostiki.feature.profile.presentation

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.feature.auth.domain.usecase.DeleteAccountUseCase
import com.bobryanskiy.hvostiki.feature.auth.domain.usecase.LogoutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class ProfileUiState {
    data object Loading : ProfileUiState()
    data class Content(
        val email: String?,
        val isGuest: Boolean,
        val activePet: Pet?
    ) : ProfileUiState()
    data class Error(@param:StringRes val messageResId: Int) : ProfileUiState()
}

sealed interface DeleteAccountUiState {
    data object Idle : DeleteAccountUiState
    data object InProgress : DeleteAccountUiState
    data object Success : DeleteAccountUiState
    data object Error : DeleteAccountUiState
}


@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val petRepository: PetRepository,
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
    private val logoutUseCase: LogoutUseCase,
    private val deleteAccountUseCase: DeleteAccountUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow<ProfileUiState>(ProfileUiState.Loading)
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _deleteAccountState = MutableStateFlow<DeleteAccountUiState>(DeleteAccountUiState.Idle)
    val deleteAccountState: StateFlow<DeleteAccountUiState> = _deleteAccountState.asStateFlow()

    init {
        loadProfile()
    }

    fun deleteAccount(deletePassword: String) {
        if (_deleteAccountState.value == DeleteAccountUiState.InProgress) return
        viewModelScope.launch {
            _deleteAccountState.value = DeleteAccountUiState.InProgress
            val ok = deleteAccountUseCase(deletePassword)
            _deleteAccountState.value =
                if (ok) DeleteAccountUiState.Success else DeleteAccountUiState.Error
        }
    }

    fun resetDeleteAccountState() {
        _deleteAccountState.value = DeleteAccountUiState.Idle
    }

    fun loadProfile() {
        viewModelScope.launch {
            _uiState.value = ProfileUiState.Loading

            val email = authRepository.getCurrentUserEmail()
            val isGuest = !authRepository.isLoggedIn()
            val petId = sessionRepository.getActivePetId()

            val pet = petId?.let {
                when (val result = petRepository.getPetById(it)) {
                    is DomainResult.Success -> result.data
                    is DomainResult.Failure -> null
                }
            }

            _uiState.value = ProfileUiState.Content(
                email = email,
                isGuest = isGuest,
                activePet = pet
            )
        }
    }

    fun logout() {
        viewModelScope.launch {
            logoutUseCase()
        }
    }
}
