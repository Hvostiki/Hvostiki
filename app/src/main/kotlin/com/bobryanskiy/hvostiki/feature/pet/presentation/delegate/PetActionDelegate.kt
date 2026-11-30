package com.bobryanskiy.hvostiki.feature.pet.presentation.delegate

import com.bobryanskiy.hvostiki.core.alarm.PetAlarmManager
import com.bobryanskiy.hvostiki.core.domain.model.PetAction
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.ApplyPetActionUseCase
import com.bobryanskiy.hvostiki.feature.pet.presentation.coordinator.PetNotificationsCoordinator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

/**
 * Делегат действий с петом.
 *
 * Отвечает за:
 * - выполнение действий (feed / play / clean / sleep)
 * - перепланирование алармов после действия
 * - удаление пета
 * - ручные тестовые уведомления
 */
class PetActionDelegate @Inject constructor(
    private val applyActionUseCase: ApplyPetActionUseCase,
    private val petRepository: PetRepository,
    private val sessionRepository: SessionRepository,
    private val petAlarmManager: PetAlarmManager,
    private val notificationsCoordinator: PetNotificationsCoordinator,
    private val logger: AppLogger
) {

    companion object {
        private const val TAG = "PetActionDelegate"
        private const val POST_ACTION_DELAY = 500L
    }

    /**
     * Выполняет действие с петом и перепланировывает аларм при успехе.
     */
    suspend fun performAction(petId: String, action: PetAction): PetResult<Unit> {
        val result = applyActionUseCase(petId, action)

        if (result is DomainResult.Success) {
            logger.d(TAG, "✅ Action completed, rescheduling alarm")
            delay(POST_ACTION_DELAY.milliseconds)
            rescheduleAlarm(petId)
        }

        return result
    }

    /**
     * У
     * даляет пета.
     */
    suspend fun abandonPet(petId: String): PetResult<Unit> {
        petAlarmManager.cancelCheck(petId)
        val result = petRepository.deletePet(petId)
        if (result is DomainResult.Success) sessionRepository.clearActivePetId()
        return result
    }

    /**
     * Тестовое уведомление + ручная проверка (для отладки).
     */
    suspend fun triggerManualAlarm(petId: String) {
        val pet = petRepository.getPetById(petId).getOrNull()
        if (pet == null) {
            logger.w(TAG, "⚠️ Cannot trigger: pet not loaded")
            return
        }
        notificationsCoordinator.showTestNotification(pet)
        notificationsCoordinator.triggerManualCheck()
    }

    private suspend fun rescheduleAlarm(petId: String) {
        val pet = petRepository.getPetById(petId).getOrNull() ?: return
        val enabled = notificationsCoordinator.observeNotificationsEnabled().first()
        if (enabled) {
            notificationsCoordinator.scheduleAlarm(pet, true)
        }
    }
}
