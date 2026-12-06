package com.bobryanskiy.hvostiki.feature.pet.presentation.coordinator

import com.bobryanskiy.hvostiki.core.alarm.PetAlarmManager
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.repository.SettingsRepository
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.notification.NotificationHelper
import com.bobryanskiy.hvostiki.core.notification.NotificationStringResolver
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.CalculateLiveStatsUseCase
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.PreparePetNotificationUseCase
import com.bobryanskiy.hvostiki.feature.pet.work.PetNotificationWorker
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Координирует всю работу с уведомлениями и алармами для питомца.
 * ViewModel больше не знает про PetAlarmManager, NotificationHelper и SettingsRepository.
 */
class PetNotificationsCoordinator @Inject constructor(
    private val petAlarmManager: PetAlarmManager,
    private val notificationHelper: NotificationHelper,
    private val settingsRepository: SettingsRepository,
    private val petNotificationWorker: PetNotificationWorker,
    private val calculateLiveStatsUseCase: CalculateLiveStatsUseCase,
    private val preparePetNotificationUseCase: PreparePetNotificationUseCase,
    private val notificationStringResolver: NotificationStringResolver,
    private val petRepository: PetRepository,
    private val clock: Clock,
    private val logger: AppLogger
) {
    companion object {
        private const val TAG = "PetNotificationsCoordinator"
    }

    fun observeNotificationsEnabled(): Flow<Boolean> =
        settingsRepository.observeNotificationsEnabled()

    suspend fun scheduleAlarm(pet: Pet, notificationsEnabled: Boolean) {
        if (petRepository.getPetById(pet.id).getOrNull() == null) {
            petAlarmManager.cancelCheck(pet.id)
            logger.w(TAG, "Skip alarm scheduling: pet ${pet.id} absent locally")
            return
        }
        val livePet = calculateLiveStatsUseCase(pet, clock.currentTimeMillis())
        petAlarmManager.cancelCheck(livePet.id)
        petAlarmManager.scheduleSmartAlarm(
            petId = livePet.id,
            pet = livePet,
            notificationsEnabled = notificationsEnabled
        )
    }

    suspend fun showDeathNotification(pet: Pet) {
        val notification = preparePetNotificationUseCase.deathEvent(pet)
        notificationHelper.showPetNotification(
            NotificationHelper.NotificationData(
                petId = notification.petId,
                petName = notification.petName,
                title = notificationStringResolver.resolveTitle(notification),
                message = notificationStringResolver.resolveMessage(notification),
                isUrgent = notification.isUrgent,
                status = notification.status
            )
        )
    }

    fun cancelAlarm(petId: String) {
        petAlarmManager.cancelCheck(petId)
    }

    suspend fun showTestNotification(pet: Pet) {
        notificationHelper.showPetNotification(
            NotificationHelper.NotificationData(
                petId = pet.id,
                petName = pet.profile.name,
                title = "🧪 Тест",
                message = "Уведомления работают!",
                isUrgent = true,
                status = pet.lifeState.status
            )
        )
        logger.d(TAG, "🧪 Test notification sent for ${pet.id}")
    }

    suspend fun triggerManualCheck() {
        logger.d(TAG, "🧪 Manual check triggered")
        try {
            petNotificationWorker()
            logger.d(TAG, "✅ Manual check completed")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e(TAG, "❌ Manual check failed", e)
        }
    }
}
