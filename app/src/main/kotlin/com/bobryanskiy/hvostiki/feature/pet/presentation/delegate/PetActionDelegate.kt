package com.bobryanskiy.hvostiki.feature.pet.presentation.delegate

import com.bobryanskiy.hvostiki.core.domain.model.PetAction
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.ApplyPetActionUseCase
import com.bobryanskiy.hvostiki.feature.pet.presentation.coordinator.PetNotificationsCoordinator
import kotlinx.coroutines.flow.first
import javax.inject.Inject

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
    private val notificationsCoordinator: PetNotificationsCoordinator,
    private val logger: AppLogger
) {

    companion object {
        private const val TAG = "PetActionDelegate"
    }

    /**
     * Выполняет действие с петом и перепланировывает аларм при успехе.
     */
    suspend fun performAction(petId: String, action: PetAction): PetResult<Unit> {
        val result = applyActionUseCase(petId, action)

        if (result is DomainResult.Success) {
            logger.d(TAG, "✅ Action completed, rescheduling alarm")
            rescheduleAlarm(petId)
        }

        return result
    }

    private suspend fun rescheduleAlarm(petId: String) {
        val pet = petRepository.getPetById(petId).getOrNull() ?: return
        val enabled = notificationsCoordinator.observeNotificationsEnabled().first()
        if (enabled) {
            notificationsCoordinator.scheduleAlarm(pet, true)
        }
    }
}
