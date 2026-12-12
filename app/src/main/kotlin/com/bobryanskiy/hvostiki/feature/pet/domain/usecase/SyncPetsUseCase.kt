package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.SyncError
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject

class SyncPetsUseCase @Inject constructor(
    private val petRepository: PetRepository
) {
    suspend operator fun invoke(ownerId: String? = null): DomainResult<Int, SyncError> {
        if (ownerId != null) {
            return when (val result = petRepository.syncPetsForOwner(ownerId)) {
                is DomainResult.Success -> DomainResult.Success(result.data.size)
                is DomainResult.Failure -> DomainResult.Failure(SyncError.NetworkError)
            }
        }
        return petRepository.syncAllPending()
    }
}
