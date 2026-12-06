package com.bobryanskiy.hvostiki.feature.pair.presentation

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bobryanskiy.hvostiki.R
import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.EndSessionUseCase
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.KickPartnerUseCase
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.LeaveSessionUseCase
import com.bobryanskiy.hvostiki.core.domain.error.toUiErrorStringRes
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.ObservePairWithPetCheckUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface PairActiveUiState {
    data object Loading : PairActiveUiState
    data class Content(
        val pairId: String,
        val pairName: String,
        val isCreator: Boolean,
        val partnerId: String?,
        val partnerNickname: String?
    ) : PairActiveUiState
    data object Ended : PairActiveUiState
    data class Reopened(val pairId: String) : PairActiveUiState
    data class Error(@param:StringRes val messageResId: Int) : PairActiveUiState
}

@HiltViewModel
class PairActiveViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val pairRepository: PairRepository,
    private val userRepository: UserRepository,
    private val endSessionUseCase: EndSessionUseCase,
    private val kickPartnerUseCase: KickPartnerUseCase,
    private val leaveSessionUseCase: LeaveSessionUseCase,
    private val observePairWithPetCheckUseCase: ObservePairWithPetCheckUseCase,
    private val logger: AppLogger
) : ViewModel() {

    private val pairId: String = checkNotNull(savedStateHandle["pairId"])

    private val _uiState = MutableStateFlow<PairActiveUiState>(PairActiveUiState.Loading)
    val uiState: StateFlow<PairActiveUiState> = _uiState.asStateFlow()

    private val _partnerNickname = MutableStateFlow<String?>(null)
    val partnerNickname: StateFlow<String?> = _partnerNickname.asStateFlow()

    private var pairJob: Job? = null

    init {
        observePair()
    }

    private fun observePair() {
        pairJob = viewModelScope.launch {
            observePairWithPetCheckUseCase(pairId)
                .catch { e ->
                    logger.w(TAG, "observePair failed for $pairId", e)
                    _uiState.value = PairActiveUiState.Error(R.string.error_pair_network)
                }
                .collect { pair ->
                    if (pair == null) {
                        _uiState.value = PairActiveUiState.Ended
                        return@collect
                    }
                    val currentUserId = userRepository.getCurrentUserId() ?: return@collect
                    val partnerId = if (pair.userId1 == currentUserId) pair.userId2 else pair.userId1
                    if (partnerId != null && _partnerNickname.value == null) {
                        _partnerNickname.value = userRepository.getUserNickname(partnerId).getOrNull()
                    }
                    when {
                        pair.status == PairStatus.ACTIVE -> {
                            _uiState.value = PairActiveUiState.Content(
                                pairId = pair.id,
                                pairName = pair.name,
                                isCreator = pair.userId1 == currentUserId,
                                partnerId = partnerId,
                                partnerNickname = _partnerNickname.value
                            )
                        }
                        pair.status == PairStatus.ENDED || pair.userId1 != currentUserId -> {
                            _uiState.value = PairActiveUiState.Ended
                        }
                        else -> {
                            _uiState.value = PairActiveUiState.Reopened(pair.id)
                        }
                    }
                }
        }
    }

    fun renamePair(newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            when (val result = pairRepository.updatePairName(pairId, newName)) {
                is DomainResult.Success -> { /* UI обновится через observe */ }
                is DomainResult.Failure -> {
                    _uiState.value = PairActiveUiState.Error(result.error.toUiErrorStringRes())
                }
            }
        }
    }

    fun kickPartner() {
        val callerId = userRepository.getCurrentUserId() ?: return
        viewModelScope.launch {
            when (val result = kickPartnerUseCase(pairId, callerId)) {
                is DomainResult.Success -> { /* observePair переведёт в Ended */ }
                is DomainResult.Failure -> {
                    _uiState.value = PairActiveUiState.Error(result.error.toUiErrorStringRes())
                }
            }
        }
    }

    fun retry() {
        pairJob?.cancel()
        _uiState.value = PairActiveUiState.Loading
        observePair()
    }

    fun endSession() {
        val callerId = userRepository.getCurrentUserId() ?: return
        viewModelScope.launch {
            when (val result = endSessionUseCase(pairId, callerId)) {
                is DomainResult.Success -> { }
                is DomainResult.Failure -> {
                    _uiState.value = PairActiveUiState.Error(result.error.toUiErrorStringRes())
                }
            }
        }
    }

    fun leaveSession() {
        val userId = userRepository.getCurrentUserId() ?: return
        viewModelScope.launch {
            when (val result = leaveSessionUseCase(pairId, userId)) {
                is DomainResult.Success -> { }
                is DomainResult.Failure -> {
                    _uiState.value = PairActiveUiState.Error(result.error.toUiErrorStringRes())
                }
            }
        }
    }

    override fun onCleared() {
        pairJob?.cancel()
    }

    private companion object { const val TAG = "PairActiveVM" }
}
