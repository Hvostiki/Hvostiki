package com.bobryanskiy.hvostiki.core.domain.repository

import com.bobryanskiy.hvostiki.core.domain.model.GameBalanceConfig
import kotlinx.coroutines.flow.Flow

interface BalanceConfigRepository {
    fun observe(): Flow<GameBalanceConfig>
    fun get(): GameBalanceConfig
}
