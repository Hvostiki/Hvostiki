package com.bobryanskiy.hvostiki.feature.pet.domain.usecase

import com.bobryanskiy.hvostiki.core.domain.error.PetError
import com.bobryanskiy.hvostiki.core.domain.model.GameBalanceConfig
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetAction
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetStats
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import javax.inject.Inject

class ApplyPetActionUseCase @Inject constructor(
    private val petRepository: PetRepository,
    private val evaluateStateUseCase: EvaluatePetCriticalStateUseCase,
    private val calculateLiveStatsUseCase: CalculateLiveStatsUseCase,
    private val balanceConfigRepository: BalanceConfigRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(petId: String, action: PetAction): PetResult<Unit> {
        val config = balanceConfigRepository.get()

        return when (val result = petRepository.getPetById(petId)) {
            is DomainResult.Failure -> result
            is DomainResult.Success -> result.data?.let { pet ->
                applyAction(petId, pet, action, config)
            } ?: DomainResult.Failure(PetError.PetNotFound)
        }
    }

    private suspend fun applyAction(
        petId: String,
        pet: Pet,
        action: PetAction,
        config: GameBalanceConfig
    ): PetResult<Unit> =
        if (pet.lifeState.status == PetLifeStatus.DEAD) {
            DomainResult.Failure(PetError.ActionBlocked)
        } else {
            applyLiveAction(petId, pet, action, config)
        }

    private suspend fun applyLiveAction(
        petId: String,
        pet: Pet,
        action: PetAction,
        config: GameBalanceConfig
    ): PetResult<Unit> {
        val currentTime = clock.currentTimeMillis()
        val livePet = calculateLiveStatsUseCase(pet, currentTime)
        // Decay мог уже довести стат до нуля, пока смерть не зафиксирована:
        // пет мёртв, действие не воскрешает. Фиксируем смерть атомарно.
        val liveState = evaluateStateUseCase(livePet.stats)
        if (liveState.status == PetLifeStatus.DEAD) {
            val settled = calculateLiveStatsUseCase.settle(pet, currentTime)
            petRepository.settleDecay(petId, settled.stats, liveState)
            return DomainResult.Failure(PetError.ActionBlocked)
        }
        val newStats = livePet.stats.applyAction(action, currentTime, config)
        if (!isActionAllowed(livePet.stats, newStats, action, config)) {
            return DomainResult.Failure(PetError.ActionWouldKillPet)
        }
        val newState = evaluateStateUseCase(newStats)
        val statsResult = petRepository.updateStats(
            petId = petId,
            hunger = newStats.hunger,
            energy = newStats.energy,
            cleanliness = newStats.cleanliness,
            happiness = newStats.happiness,
            hungerAnchor = newStats.hungerAnchor,
            energyAnchor = newStats.energyAnchor,
            cleanlinessAnchor = newStats.cleanlinessAnchor,
            happinessAnchor = newStats.happinessAnchor
        )
        return when (statsResult) {
            is DomainResult.Failure -> statsResult
            is DomainResult.Success -> petRepository.updateCriticalState(petId, newState)
        }
    }
    /**
     * Защита от случайной смерти + право на спасение (согласовано с владельцем):
     * — действие, поднимающее САМЫЙ НИЗКИЙ стат, разрешено всегда (спасение),
     *   даже если другой стат просядет — это осознанный выбор игрока;
     * — иначе блок, если действие ухудшает стат, уже находящийся в опасной зоне,
     *   или опускает любой стат в опасную зону (<= deathPreventionThreshold).
     *
     * Заменяет clamp «все статы >= 1»: clamp молча искажал стоимость действий
     * и позволял воскресить уже фактически мёртвого пета последним кликом.
     */
    private fun isActionAllowed(
        before: PetStats,
        after: PetStats,
        action: PetAction,
        config: GameBalanceConfig
    ): Boolean {
        val threshold = config.deathPreventionThreshold
        val lowest = minOf(before.hunger, before.energy, before.cleanliness, before.happiness)
        val [primaryBefore, primaryAfter] = when (action) {
            PetAction.Feed -> before.hunger to after.hunger
            PetAction.Rest -> before.energy to after.energy
            PetAction.Clean -> before.cleanliness to after.cleanliness
            PetAction.Play -> before.happiness to after.happiness
        }
        return primaryBefore == lowest && primaryAfter > primaryBefore || !(after.hunger <= threshold && after.hunger < before.hunger ||
                after.energy <= threshold && after.energy < before.energy ||
                after.cleanliness <= threshold && after.cleanliness < before.cleanliness ||
                after.happiness <= threshold && after.happiness < before.happiness)
    }
}
