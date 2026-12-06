package com.bobryanskiy.hvostiki.feature.pet.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bobryanskiy.hvostiki.core.domain.error.toUiErrorStringRes
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetAction
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.di.IoDispatcher
import com.bobryanskiy.hvostiki.core.domain.util.Loadable
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.DeletePetUseCase
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.MathTask
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.MathTaskGeneratorUseCase
import com.bobryanskiy.hvostiki.feature.pet.presentation.delegate.PetActionDelegate
import com.bobryanskiy.hvostiki.feature.pet.presentation.delegate.PetLifecycleDelegate
import com.bobryanskiy.hvostiki.feature.pet.presentation.delegate.PetStateDelegate
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlin.time.Duration.Companion.milliseconds

sealed class PetUiState {
    data object Loading : PetUiState()
    data class Content(val pet: Pet) : PetUiState()
    data class GameOver(val pet: Pet) : PetUiState()
    data object NotFound : PetUiState()
}

sealed interface UiEvent {
    data class ShowError(val messageResId: Int) : UiEvent
}

data class TaskDialogState(
    val action: PetAction,
    val isProcessing: Boolean = false
)

sealed class PairButtonState {
    data object Loading : PairButtonState()
    data object NoPair : PairButtonState()
    data class WaitingApproval(val pairId: String, val hasPendingRequests: Boolean) : PairButtonState()
    data class Active(val pairId: String) : PairButtonState()
}

/**
 * Тонкий ViewModel: только связывает делегатов с UI.
 *
 * Было 14 зависимостей — стало 7.
 * Вся логика живёт в делегатах и координаторах.
 */
@HiltViewModel
class PetViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val stateDelegate: PetStateDelegate,
    private val lifecycleDelegate: PetLifecycleDelegate,
    private val actionDelegate: PetActionDelegate,
    private val taskGenerator: MathTaskGeneratorUseCase,
    private val sessionRepository: SessionRepository,
    private val userRepository: UserRepository,
    private val deletePetUseCase: DeletePetUseCase,
    private val logger: AppLogger,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    val petId: String = checkNotNull(savedStateHandle["petId"])

    private val _uiState = MutableStateFlow<PetUiState>(PetUiState.Loading)
    val uiState: StateFlow<PetUiState> = _uiState.asStateFlow()

    private val _uiEvent = MutableSharedFlow<UiEvent>(extraBufferCapacity = 1)
    val uiEvent: SharedFlow<UiEvent> = _uiEvent.asSharedFlow()

    private val _dialogState = MutableStateFlow<TaskDialogState?>(null)
    val dialogState: StateFlow<TaskDialogState?> = _dialogState.asStateFlow()

    private val _pairButtonState = MutableStateFlow<PairButtonState>(PairButtonState.Loading)
    val pairButtonState: StateFlow<PairButtonState> = _pairButtonState.asStateFlow()

    private val deathHandled = AtomicBoolean(false)
    private var activePetJob: Job? = null

    private val _pendingDeletePetId = MutableStateFlow<String?>(null)
    val pendingDeletePetId: StateFlow<String?> = _pendingDeletePetId.asStateFlow()

    private val _deleteErrorRes = MutableStateFlow<Int?>(null)
    val deleteErrorRes: StateFlow<Int?> = _deleteErrorRes.asStateFlow()

    companion object {
        private const val TAG = "PetVM"
        private const val NOT_FOUND_TIMEOUT_MS = 5_000L
    }

    /**
     * Точка входа для наблюдений. Вызывается из UI через LaunchedEffect.
     */
    fun start() {
        logger.d(TAG, "PetVM start for $petId")
        if (activePetJob != null) return

        activePetJob = viewModelScope.launch(ioDispatcher) {
            supervisorScope {
                launch { observePetState() }
                launch { observePairState() }
                launch { runDecayChecker() }
                launch { observeSessionLeave() }
            }
        }
    }

    fun requestDelete(petId: String) { _pendingDeletePetId.value = petId }
    fun cancelDelete() { _pendingDeletePetId.value = null }
    fun clearDeleteError() { _deleteErrorRes.value = null }

    fun confirmDelete() {
        val petId = _pendingDeletePetId.value ?: return
        _pendingDeletePetId.value = null
        viewModelScope.launch {
            val uid = userRepository.getCurrentUserId() ?: return@launch
            when (val result = deletePetUseCase(petId, uid)) {
                is DomainResult.Success -> {
                    logger.d(TAG, "🗑️ Pet $petId deleted")
                    _uiState.value = PetUiState.NotFound
                }
                is DomainResult.Failure -> _deleteErrorRes.value = result.error.toUiErrorStringRes()
            }
        }
    }

    fun generateMathTask(): MathTask = taskGenerator()

    fun onActionRequested(action: PetAction) {
        _dialogState.value = TaskDialogState(action = action, isProcessing = false)
    }

    fun onTaskCompleted() {
        val currentDialog = _dialogState.value ?: return
        viewModelScope.launch(ioDispatcher) {
            _dialogState.value = currentDialog.copy(isProcessing = true)
            when (val result = actionDelegate.performAction(petId, currentDialog.action)) {
                is DomainResult.Success -> _dialogState.value = null
                is DomainResult.Failure -> {
                    _uiEvent.emit(UiEvent.ShowError(result.error.toUiErrorStringRes()))
                    _dialogState.value = null
                }
            }
        }
    }

    fun onDialogDismiss() {
        _dialogState.value = null
    }

    fun triggerAlarmManually() {
        viewModelScope.launch(ioDispatcher) {
            actionDelegate.triggerManualAlarm(petId)
        }
    }

    override fun onCleared() {
        activePetJob?.cancel()
    }

    private suspend fun observePetState() = coroutineScope {
        try {
            val notFoundGuard = launch {
                delay(NOT_FOUND_TIMEOUT_MS.milliseconds)
                if (_uiState.value is PetUiState.Loading) {
                    logger.w(TAG, "Pet $petId not found within ${NOT_FOUND_TIMEOUT_MS}ms, clearing session")
                    sessionRepository.clearActivePetId()
                    _uiState.value = PetUiState.NotFound
                }
            }
            stateDelegate.observePetUiState(petId).collect { state ->
                if (state is PetUiState.Content || state is PetUiState.GameOver) {
                    notFoundGuard.cancel()
                }
                _uiState.value = state
                if (state is PetUiState.GameOver) {
                    handleDeathOnce(state.pet)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e(TAG, "observePet failed", e)
        }
    }

    private var sessionPointedHere = false

    private suspend fun observeSessionLeave() {
        sessionRepository.observeActivePetId().collect { loadable ->
            val current = (loadable as? Loadable.Loaded)?.value
            logger.d(TAG, "Session pointer observed: $current (screen pet $petId)")
            if (current == petId) {
                sessionPointedHere = true
            } else if (sessionPointedHere) {
                logger.w(TAG, "Session no longer points to pet $petId, leaving screen")
                _uiState.value = PetUiState.NotFound
            }
        }
    }

    private suspend fun observePairState() {
        try {
            stateDelegate.observePairButtonState(petId).collect { state ->
                _pairButtonState.value = state
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e(TAG, "observePairState failed", e)
        }
    }

    private suspend fun runDecayChecker() {
        try {
            lifecycleDelegate.runDecayChecker(petId) { pet ->
                handleDeathOnce(pet)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e(TAG, "decay checker failed", e)
        }
    }

    private suspend fun handleDeathOnce(pet: Pet) {
        if (deathHandled.compareAndSet(false, true)) {
            lifecycleDelegate.handlePetDeath(pet)
        }
    }
}
