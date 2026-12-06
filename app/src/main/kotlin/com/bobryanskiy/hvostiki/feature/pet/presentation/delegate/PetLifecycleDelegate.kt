package com.bobryanskiy.hvostiki.feature.pet.presentation.delegate

import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.HandlePetDeathUseCase
import com.bobryanskiy.hvostiki.feature.pet.domain.usecase.ObservePetWithDecayUseCase
import com.bobryanskiy.hvostiki.feature.pet.presentation.coordinator.PetNotificationsCoordinator
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

/**
 * Делегат жизненного цикла.
 * Тонкая связка: бизнес-логика в UseCases, алармы в координаторе.
 */
class PetLifecycleDelegate @Inject constructor(
    private val observePetWithDecayUseCase: ObservePetWithDecayUseCase,
    private val handlePetDeathUseCase: HandlePetDeathUseCase,
    private val notificationsCoordinator: PetNotificationsCoordinator
) {

    companion object {
        private const val LIFE_STATE_CHECK_INTERVAL = 30_000L
    }

    /**
     * Периодически дёргает UseCase распада (он сам всё посчитает и сохранит).
     * Если пет терминален — сообщает наверх.
     */
    suspend fun runDecayChecker(petId: String, onPetDied: suspend (Pet) -> Unit) {
        while (currentCoroutineContext().isActive) {
            val pet = observePetWithDecayUseCase(petId).first()
            if (pet != null && pet.lifeState.isTerminal()) {
                onPetDied(pet)
            }
            delay(LIFE_STATE_CHECK_INTERVAL.milliseconds)
        }
    }

    suspend fun handlePetDeath(pet: Pet) {
        handlePetDeathUseCase(pet)
        notificationsCoordinator.showDeathNotification(pet)
        notificationsCoordinator.cancelAlarm(pet.id)
    }
}
