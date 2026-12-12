package com.bobryanskiy.hvostiki.data.repository

import com.bobryanskiy.hvostiki.BuildConfig
import com.bobryanskiy.hvostiki.R
import com.bobryanskiy.hvostiki.core.domain.model.GameBalanceConfig
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BalanceConfigRepositoryImpl @Inject constructor(
    private val remoteConfig: FirebaseRemoteConfig,
    private val logger: AppLogger
) : BalanceConfigRepository {

    companion object {
        private const val TAG = "BalanceConfig"
        private const val CACHE_EXPIRATION_SECONDS = 3600L
        private const val MAX_INVITE_TTL_MS = 900_000L
    }

    private val _config = MutableStateFlow(GameBalanceConfig.DEFAULT)

    init {
        // 1. Настройки: кэш на 1 час (в DEBUG можно чаще)
        val configSettings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(
                if (BuildConfig.DEBUG) 0L
                else CACHE_EXPIRATION_SECONDS
            )
            .build()
        remoteConfig.setConfigSettingsAsync(configSettings)

        // 2. Дефолтные значения (на случай отсутствия сети)
        remoteConfig.setDefaultsAsync(R.xml.remote_config_defaults)
            .addOnCompleteListener {
                _config.value = buildConfigFromRemote()
            }

        // 3. Подтягиваем актуальные значения
        fetchAndActivate()
    }

    private fun fetchAndActivate() {
        try {
            remoteConfig.fetchAndActivate()
                .addOnSuccessListener { changed ->
                    logger.d(TAG, "Remote config fetched, changed=$changed")
                    _config.value = buildConfigFromRemote()
                }
                .addOnFailureListener { e ->
                    logger.w(TAG, "Remote config fetch failed, keeping defaults", e)
                }
        } catch (e: Exception) {
            logger.e(TAG, "❌ Remote Config error", e)
        }
    }

    private fun buildConfigFromRemote(): GameBalanceConfig = GameBalanceConfig(
        secondsPerHungerPoint = remoteConfig.getLong("seconds_per_hunger_point").coerceAtLeast(1L),
        secondsPerEnergyPoint = remoteConfig.getLong("seconds_per_energy_point").coerceAtLeast(1L),
        secondsPerCleanlinessPoint = remoteConfig.getLong("seconds_per_cleanliness_point").coerceAtLeast(1L),
        secondsPerHappinessPoint = remoteConfig.getLong("seconds_per_happiness_point").coerceAtLeast(1L),

        criticalThreshold = remoteConfig.getLong("critical_threshold").toInt(),
        warningThreshold = remoteConfig.getLong("warning_threshold").toInt(),
        deathThreshold = 0,

        feedHungerBoost = remoteConfig.getLong("feed_hunger_boost").toInt(),
        feedHappinessBoost = remoteConfig.getLong("feed_happiness_boost").toInt(),
        feedEnergyCost = remoteConfig.getLong("feed_energy_cost").toInt(),
        feedCleanlinessCost = remoteConfig.getLong("feed_cleanliness_cost").toInt(),

        playHappinessBoost = remoteConfig.getLong("play_happiness_boost").toInt(),
        playEnergyCost = remoteConfig.getLong("play_energy_cost").toInt(),
        playHungerCost = remoteConfig.getLong("play_hunger_cost").toInt(),
        playCleanlinessCost = remoteConfig.getLong("play_cleanliness_cost").toInt(),

        cleanCleanlinessBoost = remoteConfig.getLong("clean_cleanliness_boost").toInt(),
        cleanEnergyCost = remoteConfig.getLong("clean_energy_cost").toInt(),
        cleanHappinessCost = remoteConfig.getLong("clean_happiness_cost").toInt(),

        restEnergyBoost = remoteConfig.getLong("rest_energy_boost").toInt(),
        restHungerCost = remoteConfig.getLong("rest_hunger_cost").toInt(),

        defaultAlarmIntervalMs = remoteConfig.getLong("default_alarm_interval_ms"),
        debugAlarmIntervalMs = remoteConfig.getLong("debug_alarm_interval_ms"),
        minAlarmIntervalMs = remoteConfig.getLong("min_alarm_interval_ms"),

        lifeStateCheckIntervalMs = remoteConfig.getLong("life_state_check_interval_ms"),
        deathPreventionThreshold = remoteConfig.getLong("death_prevention_threshold").toInt(),
        inviteValidityMs = remoteConfig.getLong("invite_validity_ms").coerceAtMost(MAX_INVITE_TTL_MS),
        initialStatValue = remoteConfig.getLong("initial_stat_value").toInt().coerceIn(1, 100)
    )

    override fun observe(): Flow<GameBalanceConfig> = _config.asStateFlow()

    override fun get(): GameBalanceConfig = _config.value
}
