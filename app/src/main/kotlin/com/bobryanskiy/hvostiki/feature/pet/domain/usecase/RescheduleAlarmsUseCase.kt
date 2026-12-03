package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.alarm.PetAlarmManager
import com.bobryanskiy.hvostiki.core.domain.repository.SettingsRepository
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class RescheduleAlarmsUseCase @Inject constructor(
    private val petRepository: PetRepository,
    private val petAlarmManager: PetAlarmManager,
    private val settingsRepository: SettingsRepository,
    private val calculateLiveStatsUseCase: CalculateLiveStatsUseCase,
    private val clock: Clock,
    private val logger: AppLogger
) {
    companion object {
        private const val TAG = "RescheduleAlarmsUseCase"
    }

    suspend operator fun invoke(): Boolean {
        val notificationsEnabled = settingsRepository.observeNotificationsEnabled().first()
        if (!notificationsEnabled) {
            logger.d(TAG, "🔕 Notifications disabled, skipping alarm reschedule")
            return true
        }

        val pets = petRepository.getAllActivePets().getOrNull() ?: run {
            logger.w(TAG, "No active pets to reschedule")
            return false
        }

        logger.d(TAG, "Rescheduling alarms for ${pets.size} pets")

        pets.forEach { pet ->
            if (pet.lifeState.isTerminal()) {
                petAlarmManager.cancelCheck(pet.id)
                return@forEach
            }
            val livePet = calculateLiveStatsUseCase(pet, clock.currentTimeMillis())
            petAlarmManager.scheduleSmartAlarm(
                petId = livePet.id,
                pet = livePet,
                notificationsEnabled = true
            )
        }

        return true
    }
}
