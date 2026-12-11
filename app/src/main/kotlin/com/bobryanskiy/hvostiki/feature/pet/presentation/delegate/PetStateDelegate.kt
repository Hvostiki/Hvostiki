package com.bobryanskiy.hvostiki.feature.pet.presentation.delegate

import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.ObservePetWithDecayUseCase
import com.bobryanskiy.hvostiki.feature.pet.presentation.PairButtonState
import com.bobryanskiy.hvostiki.feature.pet.presentation.PetUiState
import com.bobryanskiy.hvostiki.feature.pet.presentation.coordinator.PetNotificationsCoordinator
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Делегат presentation-слоя.
 * Только маппинг данных в UI-состояния + Android side effects (алармы).
 * Вся бизнес-логика — в UseCases.
 */
class PetStateDelegate @Inject constructor(
    private val observePetWithDecayUseCase: ObservePetWithDecayUseCase,
    private val pairRepository: PairRepository,
    private val notificationsCoordinator: PetNotificationsCoordinator,
    private val logger: AppLogger
) {

    companion object {
        private const val TAG = "PetStateDelegate"
    }

    fun observePetUiState(petId: String): Flow<PetUiState> =
        combine(
            observePetWithDecayUseCase(petId),
            notificationsCoordinator.observeNotificationsEnabled()
        ) { pet, notificationsEnabled ->
            pet to notificationsEnabled
        }
            .map { [pet, enabled] ->
                val state = when {
                    pet == null -> PetUiState.Loading
                    pet.lifeState.isTerminal() -> PetUiState.GameOver(pet)
                    else -> PetUiState.Content(pet)
                }
                state to enabled
            }
            .distinctUntilChanged()
            .onEach { [state, enabled] ->
                when (state) {
                    is PetUiState.Content ->
                        if (enabled) notificationsCoordinator.scheduleAlarm(state.pet, true)
                        else notificationsCoordinator.cancelAlarm(state.pet.id)

                    is PetUiState.GameOver -> notificationsCoordinator.cancelAlarm(state.pet.id)
                    else -> notificationsCoordinator.cancelAlarm(petId)
                }
            }
            .map { it.first}
            .catch {e ->
                logger.e(TAG, "observePet error", e)
                emit(PetUiState.NotFound)
            }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePairButtonState(petId: String): Flow<PairButtonState> =
        observePetWithDecayUseCase(petId)
            .map { it?.profile?.currentPairId }
            .distinctUntilChanged()
            .flatMapLatest { pairId ->
                if (pairId == null) flowOf(PairButtonState.NoPair)
                else pairRepository.observePair(pairId)
                    .map { pair ->
                        when {
                            pair == null -> PairButtonState.NoPair
                            pair.status == PairStatus.ACTIVE ->
                                PairButtonState.Active(pair.id)
                            pair.status == PairStatus.PENDING && pair.userId2 == null ->
                                PairButtonState.WaitingApproval(pair.id, pair.pendingRequest != null)
                            else -> PairButtonState.NoPair
                        }
                    }.catch { e ->
                        logger.e(TAG, "observePair error", e)
                        emit(PairButtonState.NoPair)
                    }
            }
}
