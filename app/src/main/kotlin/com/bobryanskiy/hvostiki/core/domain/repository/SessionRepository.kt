package com.bobryanskiy.hvostiki.core.domain.repository

import com.bobryanskiy.hvostiki.core.domain.util.Loadable
import kotlinx.coroutines.flow.Flow

/**
 * Контракт для работы с пользовательской сессией (активный pet, pair, статусы).
 *
 * Никаких `runBlocking` — все suspend или Flow.
 * Реализация через DataStore Preferences.
 */
interface SessionRepository {
    fun observeActivePetId(): Flow<Loadable<String?>>
    fun observePendingPairId(): Flow<String?>

    suspend fun getActivePetId(): String?
    suspend fun saveActivePetId(id: String)

    suspend fun getPendingPairId(): String?
    suspend fun savePendingPairId(id: String)

    suspend fun clearPendingPairId()
    suspend fun clearActivePetId()
    suspend fun clearAllSessionData()
}
