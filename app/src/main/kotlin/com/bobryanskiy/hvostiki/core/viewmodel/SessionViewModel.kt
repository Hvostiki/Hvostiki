package com.bobryanskiy.hvostiki.core.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.util.Loadable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
    val startState: StateFlow<StartState> = sessionRepository.observeActivePetId()
        .combine(sessionRepository.observePendingPairId()) { pet, pendingPairId ->
            when (pet) {
                is Loadable.Loading -> StartState.Loading
                is Loadable.Loaded -> StartState.Ready(
                    activePetId = pet.value,
                    pendingPairId = pendingPairId
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = StartState.Loading
        )
}
