package com.bobryanskiy.hvostiki.feature.pet.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.pet.data.PetSyncManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncManager: PetSyncManager,
    private val authRepository: AuthRepository,
    private val logger: AppLogger
) : CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "SyncWorker"
    }

    override suspend fun doWork(): Result {
        if (!authRepository.isLoggedIn()) return Result.success()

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
}