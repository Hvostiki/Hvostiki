package com.bobryanskiy.hvostiki.feature.pair.presentation

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bobryanskiy.hvostiki.R
import com.bobryanskiy.hvostiki.core.domain.error.toUiErrorStringRes
import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.model.PendingRequest
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.util.updateState
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.AcceptJoinRequestUseCase
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.ObservePendingRequestsUseCase
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.RejectJoinRequestUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

sealed interface PairWaitingUiState {
    data object Loading : PairWaitingUiState
    data class Waiting(
        val pairId: String,
        val inviteCode: String,
        val expiresAt: Long,
        val pendingRequests: List<PendingRequest>
    ) : PairWaitingUiState
    data object Activated : PairWaitingUiState
    data class Error(@param:StringRes val messageResId: Int) : PairWaitingUiState
}

@HiltViewModel
class PairWaitingViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val pairRepository: PairRepository,
    private val userRepository: UserRepository,
    private val observeRequestsUseCase: ObservePendingRequestsUseCase,
    private val acceptRequestUseCase: AcceptJoinRequestUseCase,
    private val rejectRequestUseCase: RejectJoinRequestUseCase,
    private val balanceConfigRepository: BalanceConfigRepository,
    private val logger: AppLogger,
    private val clock: Clock
) : ViewModel() {

    private val pairId: String = checkNotNull(savedStateHandle["pairId"])

    private val _uiState = MutableStateFlow<PairWaitingUiState>(PairWaitingUiState.Loading)
    val uiState: StateFlow<PairWaitingUiState> = _uiState.asStateFlow()

    private val _nicknames = MutableStateFlow<Map<String, String?>>(emptyMap())
    val nicknames: StateFlow<Map<String, String?>> = _nicknames.asStateFlow()

    private var pairJob: Job? = null
    private var requestsJob: Job? = null

    init {
        observePair()
        observeRequests()
    }

    private fun observePair() {
        pairJob = viewModelScope.launch {
            val guard = launch {
                delay(PAIR_OBSERVE_TIMEOUT_MS.milliseconds)
                if (_uiState.value is PairWaitingUiState.Loading) {
                    logger.w(TAG, "Pair $pairId not observable within timeout, treating as offline")
                    _uiState.value = PairWaitingUiState.Error(R.string.error_pair_network)
                }
            }
            pairRepository.observePair(pairId)
                .catch { e ->
                    logger.w(TAG, "observePair failed for $pairId", e)
                    guard.cancel()
                    _uiState.value = PairWaitingUiState.Error(R.string.error_pair_network)
                }
                .collect { pair ->
                    guard.cancel()
                    when {
                        pair == null -> {
                            logger.w(TAG, "Pair $pairId gone or access lost")
                            val uid = userRepository.getCurrentUserId()
                            if (uid != null) {
                                userRepository.updateUserSession(uid, petId = null, pairId = null)
                                    .onFailure { logger.w(TAG, "Cloud session cleanup failed: $it") }
                            }
                            _uiState.value = PairWaitingUiState.Error(R.string.error_pair_not_found)
                        }
                        pair.userId1 != userRepository.getCurrentUserId() -> {
                            logger.w(TAG, "Non-host opened pair waiting screen for $pairId")
                            _uiState.value = PairWaitingUiState.Error(R.string.error_pair_creator_only)
                        }
                        pair.status == PairStatus.ACTIVE -> {
                            _uiState.value = PairWaitingUiState.Activated
                        }
                        pair.status == PairStatus.PENDING && pair.inviteKey == null -> {
                            val current = _uiState.value
                            val requests = if (current is PairWaitingUiState.Waiting)
                                current.pendingRequests else emptyList()
                            _uiState.value = PairWaitingUiState.Waiting(
                                pairId = pair.id,
                                inviteCode = "",
                                expiresAt = 0L,
                                pendingRequests = requests
                            )
                        }
                        pair.inviteKey != null && _uiState.value !is PairWaitingUiState.Activated -> {
                            val current = _uiState.value
                            val requests = if (current is PairWaitingUiState.Waiting)
                                current.pendingRequests else emptyList()
                            _uiState.value = PairWaitingUiState.Waiting(
                                pairId = pair.id,
                                inviteCode = pair.inviteKey.code,
                                expiresAt = pair.inviteKey.expiresAt,
                                pendingRequests = requests
                            )
                        }
                    }
                }
        }
    }

    private fun observeRequests() {
        requestsJob = viewModelScope.launch {
            observeRequestsUseCase(pairId)
                .catch { e -> logger.w(TAG, "observeRequests failed for $pairId", e) }
                .collect { requests ->
                    requests.forEach { request ->
                        if (!_nicknames.value.containsKey(request.guestId)) {
                            val nick = userRepository.getUserNickname(request.guestId).getOrNull()
                            _nicknames.updateState { it + (request.guestId to nick) }
                        }
                    }
                    val current = _uiState.value
                    if (current is PairWaitingUiState.Waiting) {
                        _uiState.value = current.copy(pendingRequests = requests)
                    }
                }
        }
    }

    fun regenerateInviteCode() {
        viewModelScope.launch {
            when (val result = pairRepository.generateInviteKey(pairId)) {
                is DomainResult.Success -> {
                    val current = _uiState.value
                    if (current is PairWaitingUiState.Waiting) {
                        _uiState.value = current.copy(
                            inviteCode = result.data,
                            expiresAt = clock.currentTimeMillis() + balanceConfigRepository.get().inviteValidityMs
                        )
                    }
                }
                is DomainResult.Failure -> {
                    _uiState.value = PairWaitingUiState.Error(result.error.toUiErrorStringRes())
                }
            }
        }
    }

    fun acceptRequest(guestId: String) {
        val callerId = userRepository.getCurrentUserId() ?: return
        viewModelScope.launch {
            when (val result = acceptRequestUseCase(pairId, guestId, callerId)) {
                is DomainResult.Success -> { /* Firestore push активирует пару */ }
                is DomainResult.Failure -> {
                    _uiState.value = PairWaitingUiState.Error(result.error.toUiErrorStringRes())
                }
            }
        }
    }

    fun rejectRequest() {
        val callerId = userRepository.getCurrentUserId() ?: return
        viewModelScope.launch {
            when (val result = rejectRequestUseCase(pairId, callerId)) {
                is DomainResult.Success -> { /* Firestore сам обновит список */ }
                is DomainResult.Failure -> {
                    _uiState.value = PairWaitingUiState.Error(result.error.toUiErrorStringRes())
                }
            }
        }
    }

    fun retry() {
        pairJob?.cancel()
        requestsJob?.cancel()
        _uiState.value = PairWaitingUiState.Loading
        observePair()
        observeRequests()
    }

    override fun onCleared() {
        pairJob?.cancel()
        requestsJob?.cancel()
    }

    private companion object { const val TAG = "PairWaitingVM"; const val PAIR_OBSERVE_TIMEOUT_MS = 10_000L }
}
