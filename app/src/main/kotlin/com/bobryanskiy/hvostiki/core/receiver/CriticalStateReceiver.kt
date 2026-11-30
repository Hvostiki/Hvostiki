package com.bobryanskiy.hvostiki.core.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bobryanskiy.hvostiki.core.alarm.PetAlarmManager
import com.bobryanskiy.hvostiki.core.domain.repository.SettingsRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.notification.NotificationHelper
import com.bobryanskiy.hvostiki.core.notification.NotificationStringResolver
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.PreparePetNotificationUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class CriticalStateReceiver : BroadcastReceiver() {

    @Inject
    lateinit var petRepository: PetRepository
    @Inject
    lateinit var prepareNotificationUseCase: PreparePetNotificationUseCase
    @Inject
    lateinit var notificationStringResolver: NotificationStringResolver
    @Inject
    lateinit var notificationHelper: NotificationHelper
    @Inject
    lateinit var settingsRepository: SettingsRepository
    @Inject
    lateinit var petAlarmManager: PetAlarmManager
    @Inject
    lateinit var logger: AppLogger

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "CriticalStateReceiver"
        const val EXTRA_PET_ID = "extra_pet_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()

        val petId = intent.getStringExtra(EXTRA_PET_ID)
        if (petId == null) {
            pendingResult.finish()
            return
        }

        logger.d(TAG, "📥 onReceive for pet: $petId")

        receiverScope.launch {
            try {
                when (val result = petRepository.getPetById(petId)) {
                    is DomainResult.Success -> {
                        val pet = result.data
                        if (pet == null) {
                            logger.w(TAG, "Pet $petId not found in DB")
                            return@launch
                        }

                        val notificationsEnabled =
                            settingsRepository.observeNotificationsEnabled().first()

                        val notification = prepareNotificationUseCase(pet)
                        if (notification.shouldShow && notificationsEnabled) {
                            val title = notificationStringResolver.resolveTitle(notification)
                            val message = notificationStringResolver.resolveMessage(notification)

                            notificationHelper.showPetNotification(
                                NotificationHelper.NotificationData(
                                    petId = notification.petId,
                                    petName = notification.petName,
                                    title = title,
                                    message = message,
                                    isUrgent = notification.isUrgent,
                                    status = notification.status
                                )
                            )
                            logger.d(TAG, "✅ Notification shown for ${pet.profile.name}")
                        } else {
                            logger.d(TAG, "⏭️ Notification not needed for ${pet.profile.name}")
                        }
                        petAlarmManager.scheduleSmartAlarm(
                            petId = petId,
                            pet = pet,
                            notificationsEnabled = notificationsEnabled
                        )
                    }
                    is DomainResult.Failure -> {
                        logger.w(TAG, "Failed to get pet $petId: ${result.error}")
                    }
                }
            } catch (e: Exception) {
                logger.e(TAG, "Receiver error", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
