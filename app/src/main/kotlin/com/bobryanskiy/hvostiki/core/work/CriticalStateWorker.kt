package com.bobryanskiy.hvostiki.core.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pet.work.PetNotificationWorker
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class CriticalStateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val petNotificationWorker: PetNotificationWorker,
    private val logger: AppLogger
) : CoroutineWorker(context, params) {

    companion object {
        private const val TAG = "CriticalStateWorker"
    }

    override suspend fun doWork(): Result {
        logger.d(TAG, "Starting critical state check for all pets")
        return try {
            petNotificationWorker()
            Result.success()
        } catch (e: Exception) {
            logger.e(TAG, "Critical error during check", e)
            Result.retry()
        }
    }
}
