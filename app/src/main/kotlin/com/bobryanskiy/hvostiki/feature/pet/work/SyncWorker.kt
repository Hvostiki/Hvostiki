package com.bobryanskiy.hvostiki.feature.pet.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pet.data.PetSyncManager
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncManager: PetSyncManager,
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
    private val userRepository: UserRepository,
    private val petRepository: PetRepository,
    private val logger: AppLogger
) : CoroutineWorker(context, params) {

    companion object { private const val TAG = "SyncWorker" }

    override suspend fun doWork(): Result {
        if (!authRepository.isLoggedIn()) return Result.success()

        syncSessionPointer()

        return try {
            when (val syncResult = syncManager.syncPending()) {
                is DomainResult.Success -> {
                    logger.d(TAG, "Synced ${syncResult.data} pets")
                    Result.success()
                }
                is DomainResult.Failure -> {
                    logger.w(TAG, "Sync failed: ${syncResult.error}")
                    Result.retry()
                }
            }
        } catch (e: Exception) {
            logger.e(TAG, "Sync exception", e)
            Result.retry()
        }
    }

    private suspend fun syncSessionPointer() {
        val uid = authRepository.getCurrentUserId() ?: return
        val localPetId = sessionRepository.getActivePetId()

        val localPet = localPetId?.let { petRepository.getPetById(it).getOrNull() }
        if (localPetId != null && (localPet == null || localPet.lifeState.isTerminal())) {
            logger.w(TAG, "Session pointer references absent/terminal pet $localPetId, clearing")
            sessionRepository.clearActivePetId()
            userRepository.updateUserSession(uid, null, null)
                .onFailure { logger.w(TAG, "Pointer cleanup failed: $it") }
            return
        }

        val cloudUser = userRepository.getUser(uid).getOrNull() ?: return
        if (cloudUser.activePetId != localPetId) {
            userRepository.updateActivePet(uid, localPetId)
                .onFailure { logger.w(TAG, "Session pointer sync failed: $it") }
        }
    }
}
