package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.model.DeathCause
import com.bobryanskiy.hvostiki.core.domain.model.NotificationKey
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetNotification
import com.bobryanskiy.hvostiki.core.domain.model.StatType
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import javax.inject.Inject

class PreparePetNotificationUseCase @Inject constructor(
    private val balanceConfigRepository: BalanceConfigRepository,
    private val calculateLiveStatsUseCase: CalculateLiveStatsUseCase,
    private val clock: Clock
) {
    operator fun invoke(pet: Pet): PetNotification {
        val config = balanceConfigRepository.get()

        if (pet.lifeState.isTerminal()) {
            return PetNotification(
                petId = pet.id,
                petName = pet.profile.name,
                key = NotificationKey.Dead,
                isUrgent = false,
                status = pet.lifeState.status,
                shouldShow = false
            )
        }

        val stats = calculateLiveStatsUseCase(pet, clock.currentTimeMillis()).stats
        val statsByType: Map<StatType, Int> = mapOf(
            StatType.HUNGER to stats.hunger,
            StatType.ENERGY to stats.energy,
            StatType.CLEANLINESS to stats.cleanliness,
            StatType.HAPPINESS to stats.happiness
        )

        val worstStat = statsByType.minByOrNull { it.value }?.key ?: StatType.HAPPINESS
        val minStatValue = statsByType[worstStat] ?: 0
        val isCritical = minStatValue <= config.criticalThreshold

        val key = when (worstStat) {
            StatType.HUNGER -> if (isCritical) NotificationKey.CriticalHunger else NotificationKey.WarningHunger
            StatType.ENERGY -> if (isCritical) NotificationKey.CriticalEnergy else NotificationKey.WarningEnergy
            StatType.CLEANLINESS -> if (isCritical) NotificationKey.CriticalCleanliness else NotificationKey.WarningCleanliness
            StatType.HAPPINESS -> if (isCritical) NotificationKey.CriticalHappiness else NotificationKey.WarningHappiness
        }

        return PetNotification(
            petId = pet.id,
            petName = pet.profile.name,
            key = key,
            isUrgent = isCritical,
            status = pet.lifeState.status,
            shouldShow = minStatValue <= config.warningThreshold
        )
    }

    fun deathEvent(pet: Pet): PetNotification {
        val deathKey = when (pet.lifeState.deathCause) {
            DeathCause.HUNGER -> NotificationKey.DeadFromHunger
            DeathCause.EXHAUSTION -> NotificationKey.DeadFromExhaustion
            DeathCause.DISEASE -> NotificationKey.DeadFromDisease
            DeathCause.ESCAPED -> NotificationKey.DeadEscaped
            null -> NotificationKey.Dead
        }
        return PetNotification(
            petId = pet.id,
            petName = pet.profile.name,
            key = deathKey,
            isUrgent = true,
            status = PetLifeStatus.DEAD,
            shouldShow = true
        )
    }
}
