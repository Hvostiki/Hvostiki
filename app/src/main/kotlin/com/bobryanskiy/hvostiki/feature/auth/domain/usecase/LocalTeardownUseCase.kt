package com.bobryanskiy.hvostiki.feature.auth.domain.usecase

import com.bobryanskiy.hvostiki.core.alarm.PetAlarmManager
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.notification.NotificationHelper
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject

class LocalTeardownUseCase @Inject constructor(
    private val petRepository: PetRepository,
    private val petAlarmManager: PetAlarmManager,
    private val notificationHelper: NotificationHelper,
    private val sessionRepository: SessionRepository,
    private val logger: AppLogger
) {
    companion object { private const val TAG = "LocalTeardown" }

    suspend operator fun invoke() {
        val pets = petRepository.getAllActivePets().getOrNull() ?: emptyList()
        pets.forEach {
            petAlarmManager.cancelCheck(it.id)
            notificationHelper.cancelPetNotification(it.id)
        }
        petRepository.clearLocalPets()
        sessionRepository.clearAllSessionData()
        logger.d(TAG, "🧹 Local teardown complete (${pets.size} pets)")
    }
}
