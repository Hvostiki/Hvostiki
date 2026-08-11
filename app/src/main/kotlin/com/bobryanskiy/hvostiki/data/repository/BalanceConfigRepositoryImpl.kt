package com.bobryanskiy.hvostiki.data.repository

import com.bobryanskiy.hvostiki.core.domain.model.GameBalanceConfig
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BalanceConfigRepositoryImpl @Inject constructor() : BalanceConfigRepository {
    private val _config = MutableStateFlow(GameBalanceConfig.DEFAULT)

    override fun observe(): Flow<GameBalanceConfig> = _config.asStateFlow()
    override fun get(): GameBalanceConfig = _config.value
}
