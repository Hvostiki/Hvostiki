package com.bobryanskiy.hvostiki.feature.pair.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bobryanskiy.hvostiki.R
import com.bobryanskiy.hvostiki.core.util.updateState
import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetPair
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.FindPairByInviteKeyUseCase
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.RequestJoinUseCase
import com.bobryanskiy.hvostiki.core.domain.error.toUiErrorStringRes
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pair.domain.usecase.CancelJoinRequestUseCase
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

sealed interface JoinPairUiState {
    data object Idle : JoinPairUiState
    data object Searching : JoinPairUiState
    data object SendingRequest : JoinPairUiState
    data class WaitingForApproval(val pairName: String, val hostId: String) : JoinPairUiState
    data class Joined(val pairId: String, val petId: String) : JoinPairUiState
    data class Error(val messageResId: Int) : JoinPairUiState
}

@HiltViewModel
class JoinPairViewModel @Inject constructor(
    private val findPairByInviteKeyUseCase: FindPairByInviteKeyUseCase,
    private val requestJoinUseCase: RequestJoinUseCase,
    private val cancelJoinRequestUseCase: CancelJoinRequestUseCase,
    private val pairRepository: PairRepository,
    private val sessionRepository: SessionRepository,
    private val userRepository: UserRepository,
    savedStateHandle: SavedStateHandle,
    private val logger: AppLogger
) : ViewModel() {
    private companion object {
        const val TAG = "JoinPairVM"
        private const val PAIR_OBSERVE_TIMEOUT_MS = 10_000L
    }
    private val _uiState = MutableStateFlow<JoinPairUiState>(JoinPairUiState.Idle)

    val uiState: StateFlow<JoinPairUiState> = _uiState.asStateFlow()
    private var currentPairId: String? = null

    private var pairObservationJob: Job? = null



    private var isResuming = false

    init {
        savedStateHandle.get<String>("pairId")?.let { pairId ->
            isResuming = true
            currentPairId = pairId
            _uiState.value = JoinPairUiState.SendingRequest
            startObservingPair(pairId)
        }
    }

    fun submitInviteCode(inviteCode: String) {
        viewModelScope.launch {
            val guestId = userRepository.getCurrentUserId()
            if (guestId == null) {
                _uiState.value = JoinPairUiState.Error(R.string.error_not_authenticated)
                return@launch
            }

            if (inviteCode.isBlank()) {
                _uiState.value = JoinPairUiState.Error(R.string.error_pair_invalid_input)
                return@launch
            }

            _uiState.value = JoinPairUiState.Searching

            when (val pairResult = findPairByInviteKeyUseCase(inviteCode.uppercase())) {
                is DomainResult.Success -> {
                    val pair = pairResult.data
                    currentPairId = pair.id
                    startObservingPair(pair.id)

                    _uiState.value = JoinPairUiState.SendingRequest

                    when (val joinResult = requestJoinUseCase(pair.id, guestId)) {
                        is DomainResult.Success -> {
                            sessionRepository.savePendingPairId(pair.id)
                            _uiState.updateState { current ->
                                if (current is JoinPairUiState.SendingRequest) {
                                    JoinPairUiState.WaitingForApproval(pairName = pair.name, hostId = pair.userId1)
                                } else current
                            }
                        }
                        is DomainResult.Failure -> {
                            pairObservationJob?.cancel()
                            _uiState.value = JoinPairUiState.Error(joinResult.error.toUiErrorStringRes())
                        }
                    }
                }
                is DomainResult.Failure -> {
                    _uiState.value = JoinPairUiState.Error(pairResult.error.toUiErrorStringRes())
                }
            }
        }
    }

    private fun startObservingPair(pairId: String) {
        pairObservationJob?.cancel()
        pairObservationJob = viewModelScope.launch {
            val guard = launch {
                delay(PAIR_OBSERVE_TIMEOUT_MS.milliseconds)
                if (_uiState.value is JoinPairUiState.Searching ||
                    _uiState.value is JoinPairUiState.SendingRequest
                ) {
                    logger.w(TAG, "Pair $pairId not observable within timeout, treating as offline")
                    _uiState.value = JoinPairUiState.Error(R.string.error_pair_network)
                }
            }
            pairRepository.observePair(pairId)
                .catch { e ->
                    logger.e(TAG, "Observation error for $pairId", e)
                    _uiState.value = JoinPairUiState.Error(R.string.error_pair_network)
                }
                .collect { pair ->
                    guard.cancel()
                    if (pair == null) handlePairGone(pairId) else handlePairUpdate(pair)
                }
        }
    }

    private suspend fun handlePairGone(pairId: String) {
        logger.w(TAG, "Pair $pairId gone or access lost, clearing pointers")
        val uid = userRepository.getCurrentUserId()
        if (uid != null) {
            userRepository.updateUserSession(uid, petId = null, pairId = null)
                .onFailure { logger.w(TAG, "Cloud session cleanup failed: $it") }
        }
        currentPairId = null
        _uiState.value = JoinPairUiState.Error(R.string.error_pair_not_found)
        pairObservationJob?.cancel()
    }

    private fun handlePairUpdate(petPair: PetPair) {
        val currentUserId = userRepository.getCurrentUserId() ?: return

        // 0. Нас приняли (покрывает и resume уже принятой пары)
        if (petPair.userId2 == currentUserId) {
            if (_uiState.value is JoinPairUiState.Joined) return
            viewModelScope.launch {
                val petId = petPair.currentPetId
                sessionRepository.saveActivePetId(petId)
                sessionRepository.clearPendingPairId()
                userRepository.updateUserSession(currentUserId, petId, petPair.id)
                _uiState.value = JoinPairUiState.Joined(pairId = petPair.id, petId = petId)
            }
            return
        }

        // 1. Мы в ожидании (обычный флоу или resume)
        if (petPair.pendingRequest?.guestId == currentUserId &&
            petPair.status == PairStatus.PENDING &&
            petPair.userId2 == null
        ) {
            isResuming = false
            if (_uiState.value !is JoinPairUiState.WaitingForApproval) {
                _uiState.value = JoinPairUiState.WaitingForApproval(petPair.name, petPair.userId1)
            }
            return
        }

        // 2. Запрос исчез: отклонили, или истёк во время resume
        if (petPair.pendingRequest == null &&
            petPair.userId2 == null &&
            petPair.status == PairStatus.PENDING &&
            (_uiState.value is JoinPairUiState.WaitingForApproval || isResuming)
        ) {
            isResuming = false
            _uiState.value = JoinPairUiState.Error(R.string.error_pair_request_rejected)
            pairObservationJob?.cancel()
            return
        }

        // 3. Пара завершена
        if (petPair.status == PairStatus.ENDED) {
            _uiState.value = JoinPairUiState.Error(R.string.error_pair_kicked)
            pairObservationJob?.cancel()
        }
    }

    fun cancelWaiting(onDone: () -> Unit) {
        val pairId = currentPairId
        val guestId = userRepository.getCurrentUserId()
        viewModelScope.launch {
            if (pairId != null && guestId != null) {
                cancelJoinRequestUseCase(pairId, guestId)
            }
            sessionRepository.clearPendingPairId()
            pairObservationJob?.cancel()
            pairObservationJob = null
            currentPairId = null
            _uiState.value = JoinPairUiState.Idle
            onDone()
        }
    }

    fun resetState() {
        viewModelScope.launch { sessionRepository.clearPendingPairId() }
        pairObservationJob?.cancel()
        pairObservationJob = null
        currentPairId = null
        _uiState.value = JoinPairUiState.Idle
    }

    override fun onCleared() {
        pairObservationJob?.cancel()
    }
}
