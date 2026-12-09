package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import androidx.compose.ui.util.fastCoerceAtLeast
import com.bobryanskiy.hvostiki.core.domain.model.DecayMath
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetStats
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import javax.inject.Inject

/**
 * Вычисляет "живые" статы пета на основе времени, прошедшего с последнего обновления.
 */
class CalculateLiveStatsUseCase @Inject constructor(
    private val balanceConfigRepository: BalanceConfigRepository
) {
    operator fun invoke(pet: Pet, currentTime: Long): Pet {
        if (pet.lifeState.isTerminal()) {
            return pet
        }
        val config = balanceConfigRepository.get()

        val s = pet.stats
        val hungerDrop = DecayMath.points(s.hungerAnchor, currentTime, config.secondsPerHungerPoint)
        val energyDrop = DecayMath.points(s.energyAnchor, currentTime, config.secondsPerEnergyPoint)
        val cleanlinessDrop = DecayMath.points(s.cleanlinessAnchor, currentTime, config.secondsPerCleanlinessPoint)
        val happinessDrop = DecayMath.points(s.happinessAnchor, currentTime, config.secondsPerHappinessPoint)

        if (hungerDrop == 0 && energyDrop == 0 &&
            cleanlinessDrop == 0 && happinessDrop == 0) return pet

        val newStats = PetStats(
            hunger = (s.hunger - hungerDrop).coerceIn(0, 100),
            energy = (s.energy - energyDrop).coerceIn(0, 100),
            cleanliness = (s.cleanliness - cleanlinessDrop).coerceIn(0, 100),
            happiness = (s.happiness - happinessDrop).coerceIn(0, 100),
            updatedAt = s.updatedAt,
            hungerAnchor = s.hungerAnchor,
            energyAnchor = s.energyAnchor,
            cleanlinessAnchor = s.cleanlinessAnchor,
            happinessAnchor = s.happinessAnchor
        )

        return pet.copy(stats = newStats)
    }
}
