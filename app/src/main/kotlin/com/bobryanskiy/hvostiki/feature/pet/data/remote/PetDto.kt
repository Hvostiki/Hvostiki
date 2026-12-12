package com.bobryanskiy.hvostiki.feature.pet.data.remote

import com.bobryanskiy.hvostiki.core.domain.model.GameBalanceConfig
import com.bobryanskiy.hvostiki.data.remote.PetKeys
import com.google.firebase.Timestamp
import com.google.firebase.firestore.PropertyName

/**
 * DTO для Firestore документа pets/{petId}.
 *
 * ВАЖНО: Firestore требует var + пустой конструктор для десериализации.
 * Магические числа (80) — дефолтные значения для пустого пета.
 * Реальные начальные значения задаются в CreatePetUseCase через GameBalanceConfig.
 */
data class PetDto(
    @get:PropertyName(PetKeys.PROFILE) @set:PropertyName(PetKeys.PROFILE)
    var profile: ProfileDto? = null,
    @get:PropertyName(PetKeys.STATS) @set:PropertyName(PetKeys.STATS)
    var stats: StatsDto? = null,
    @get:PropertyName(PetKeys.LIFE_STATE) @set:PropertyName(PetKeys.LIFE_STATE)
    var lifeState: LifeStateDto? = null
) {
    constructor() : this(null, null, null)
}

data class ProfileDto(
    @get:PropertyName(PetKeys.PROFILE_NAME) @set:PropertyName(PetKeys.PROFILE_NAME)
    var name: String = "",
    @get:PropertyName(PetKeys.PROFILE_OWNER_USER_ID) @set:PropertyName(PetKeys.PROFILE_OWNER_USER_ID)
    var ownerUserId: String? = null,
    @get:PropertyName(PetKeys.PROFILE_CURRENT_PAIR_ID) @set:PropertyName(PetKeys.PROFILE_CURRENT_PAIR_ID)
    var currentPairId: String? = null,
    @get:PropertyName(PetKeys.PROFILE_CREATED_AT) @set:PropertyName(PetKeys.PROFILE_CREATED_AT)
    var createdAt: Long = 0L,
    @get:PropertyName(PetKeys.PROFILE_ABANDONED_AT) @set:PropertyName(PetKeys.PROFILE_ABANDONED_AT)
    var abandonedAt: Long? = null
) {
    constructor() : this("", null, null, 0L, null)
}

data class StatsDto(
    @get:PropertyName(PetKeys.STATS_HUNGER) @set:PropertyName(PetKeys.STATS_HUNGER)
    var hunger: Int = GameBalanceConfig.DEFAULT.initialStatValue,
    @get:PropertyName(PetKeys.STATS_ENERGY) @set:PropertyName(PetKeys.STATS_ENERGY)
    var energy: Int = GameBalanceConfig.DEFAULT.initialStatValue,
    @get:PropertyName(PetKeys.STATS_CLEANLINESS) @set:PropertyName(PetKeys.STATS_CLEANLINESS)
    var cleanliness: Int = GameBalanceConfig.DEFAULT.initialStatValue,
    @get:PropertyName(PetKeys.STATS_HAPPINESS) @set:PropertyName(PetKeys.STATS_HAPPINESS)
    var happiness: Int = GameBalanceConfig.DEFAULT.initialStatValue,
    @get:PropertyName(PetKeys.STATS_UPDATED_AT) @set:PropertyName(PetKeys.STATS_UPDATED_AT)
    var updatedAt: Long = 0L,
    @get:PropertyName(PetKeys.STATS_HUNGER_ANCHOR) @set:PropertyName(PetKeys.STATS_HUNGER_ANCHOR)
    var hungerAnchor: Long? = null,
    @get:PropertyName(PetKeys.STATS_ENERGY_ANCHOR) @set:PropertyName(PetKeys.STATS_ENERGY_ANCHOR)
    var energyAnchor: Long? = null,
    @get:PropertyName(PetKeys.STATS_CLEANLINESS_ANCHOR) @set:PropertyName(PetKeys.STATS_CLEANLINESS_ANCHOR)
    var cleanlinessAnchor: Long? = null,
    @get:PropertyName(PetKeys.STATS_HAPPINESS_ANCHOR) @set:PropertyName(PetKeys.STATS_HAPPINESS_ANCHOR)
    var happinessAnchor: Long? = null,
    @get:PropertyName(PetKeys.STATS_VERSION) @set:PropertyName(PetKeys.STATS_VERSION)
    var version: Timestamp? = null
) {
    constructor() : this(GameBalanceConfig.DEFAULT.initialStatValue, GameBalanceConfig.DEFAULT.initialStatValue,
        GameBalanceConfig.DEFAULT.initialStatValue, GameBalanceConfig.DEFAULT.initialStatValue, 0L,
        null, null, null, null, null)
}

data class LifeStateDto(
    @get:PropertyName(PetKeys.LIFE_STATE_STATUS) @set:PropertyName(PetKeys.LIFE_STATE_STATUS)
    var lifeStatus: String = "NORMAL",
    @get:PropertyName(PetKeys.LIFE_STATE_DEATH_CAUSE) @set:PropertyName(PetKeys.LIFE_STATE_DEATH_CAUSE)
    var deathCause: String? = null,
    @get:PropertyName(PetKeys.LIFE_STATE_DIED_AT) @set:PropertyName(PetKeys.LIFE_STATE_DIED_AT)
    var diedAt: Long? = null
) {
    constructor() : this("NORMAL", null, null)
}
