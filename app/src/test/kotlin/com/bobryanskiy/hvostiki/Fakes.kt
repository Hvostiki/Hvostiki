package com.bobryanskiy.hvostiki

import com.bobryanskiy.hvostiki.core.domain.model.GameBalanceConfig
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeState
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetProfile
import com.bobryanskiy.hvostiki.core.domain.model.PetStats
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeClock(var now: Long = 0L) : Clock {
    override fun currentTimeMillis(): Long = now
}

class FakeBalanceConfig(
    private val config: GameBalanceConfig = GameBalanceConfig.DEFAULT
) : BalanceConfigRepository {
    override fun observe(): Flow<GameBalanceConfig> = MutableStateFlow(config)
    override fun get(): GameBalanceConfig = config
}

fun petStats(
    hunger: Int = 100,
    energy: Int = 100,
    cleanliness: Int = 100,
    happiness: Int = 100,
    updatedAt: Long = 0L
) = PetStats(hunger, energy, cleanliness, happiness, updatedAt)

fun testPet(
    id: String = "pet-1",
    stats: PetStats = petStats(),
    lifeState: PetLifeState = PetLifeState(PetLifeStatus.NORMAL),
    owner: String? = "uid-1",
    pairId: String? = null
) = Pet(
    id = id,
    profile = PetProfile("Test", owner, pairId, 0L, null),
    stats = stats,
    lifeState = lifeState
)
