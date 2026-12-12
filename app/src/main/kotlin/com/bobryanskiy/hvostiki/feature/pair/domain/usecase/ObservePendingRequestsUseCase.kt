package com.bobryanskiy.hvostiki.feature.pair.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.PendingRequest
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import javax.inject.Inject

class ObservePendingRequestsUseCase @Inject constructor(
    private val pairRepository: PairRepository
) {
    operator fun invoke(pairId: String): Flow<List<PendingRequest>> {
        return pairRepository.observePendingRequests(pairId)
            .catch { e ->
                emit(emptyList())
            }
    }
}
