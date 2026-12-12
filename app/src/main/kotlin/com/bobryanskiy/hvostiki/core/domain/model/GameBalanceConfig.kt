package com.bobryanskiy.hvostiki.core.domain.model

data class GameBalanceConfig(
    // Decay rates (скорость падения статов)
    val secondsPerHungerPoint: Long = 900L,
    val secondsPerEnergyPoint: Long = 1200L,
    val secondsPerCleanlinessPoint: Long = 1800L,
    val secondsPerHappinessPoint: Long = 1500L,

    // Thresholds
    val criticalThreshold: Int = 15,
    val warningThreshold: Int = 30,
    val deathThreshold: Int = 0,

    // Начальные статы нового пета
    val initialStatValue: Int = 80,

    // Action boosts (бонусы от действий)
    val feedHungerBoost: Int = 30,
    val feedHappinessBoost: Int = 10,
    val feedEnergyCost: Int = 2,
    val feedCleanlinessCost: Int = 1,

    val playHappinessBoost: Int = 25,
    val playEnergyCost: Int = 5,
    val playHungerCost: Int = 3,
    val playCleanlinessCost: Int = 2,

    val cleanCleanlinessBoost: Int = 40,
    val cleanEnergyCost: Int =3,
    val cleanHappinessCost: Int = 2,

    val restEnergyBoost: Int = 35,
    val restHungerCost: Int = 3,

    // Alarm intervals
    val defaultAlarmIntervalMs: Long = 3600_000L,
    val debugAlarmIntervalMs: Long = 30_000L,
    val minAlarmIntervalMs: Long = 60_000L,

    // Life state check interval
    val lifeStateCheckIntervalMs: Long = 30_000L,

    // Death prevention
    val deathPreventionThreshold: Int = 5,

    val inviteValidityMs: Long = INVITE_VALIDITY_MS
) {
    companion object {
        val DEFAULT = GameBalanceConfig()
        const val INVITE_VALIDITY_MS = 5 * 60 * 1000L
    }
}
