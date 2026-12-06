package com.bobryanskiy.hvostiki.core.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.util.Loadable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import javax.inject.Inject

sealed interface StartState {
    data object Loading : StartState
    data class Ready(
        val activePetId: String?,
        val pendingPairId: String?
    ) : StartState
}

@HiltViewModel
class SessionViewModel @Inject constructor(
    sessionRepository: SessionRepository
) : ViewModel() {
    val startState: StateFlow<StartState> =
        combine(
            sessionRepository.observeActivePetId(),
            sessionRepository.observePendingPairId()
        ) { pet, pair -> pet to pair }
            .filter { [pet, _] -> pet is Loadable.Loaded }
            .take(1)
            .map { [pet, pair] ->
                StartState.Ready(
                    activePetId = (pet as Loadable.Loaded).value,
                    pendingPairId = pair
                ) as StartState
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, StartState.Loading)
}
