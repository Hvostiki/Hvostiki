package com.bobryanskiy.hvostiki.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.util.Loadable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreSessionRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : SessionRepository {

    private object Keys {
        val ACTIVE_PET_ID = stringPreferencesKey("active_pet_id")
        val PENDING_PAIR_ID = stringPreferencesKey("pending_pair_id")
    }

    override fun observeActivePetId(): Flow<Loadable<String?>> =
        dataStore.data
            .map<Preferences, Loadable<String?>> { prefs ->
                Loadable.Loaded(prefs[Keys.ACTIVE_PET_ID])
            }
            .onStart { emit(Loadable.Loading) }
    override fun observePendingPairId(): Flow<String?> = dataStore.data.map { prefs -> prefs[Keys.PENDING_PAIR_ID] }

    override suspend fun getActivePetId(): String? = dataStore.data.first()[Keys.ACTIVE_PET_ID]
    override suspend fun saveActivePetId(id: String) { dataStore.edit { it[Keys.ACTIVE_PET_ID] = id } }

    override suspend fun getPendingPairId(): String? = dataStore.data.first()[Keys.PENDING_PAIR_ID]
    override suspend fun savePendingPairId(id: String) { dataStore.edit { it[Keys.PENDING_PAIR_ID] = id } }

    override suspend fun clearPendingPairId() { dataStore.edit { it.remove(Keys.PENDING_PAIR_ID) } }
    override suspend fun clearActivePetId() { dataStore.edit { it.remove(Keys.ACTIVE_PET_ID) } }
    override suspend fun clearAllSessionData() {
        dataStore.edit {
            it.remove(Keys.ACTIVE_PET_ID)
            it.remove (Keys.PENDING_PAIR_ID)
        }
    }
}
