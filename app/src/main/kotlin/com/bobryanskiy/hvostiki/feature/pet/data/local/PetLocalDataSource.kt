package com.bobryanskiy.hvostiki.feature.pet.data.local

import com.bobryanskiy.hvostiki.core.domain.model.DeathCause
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeState
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetStats
import kotlinx.coroutines.flow.Flow

/**
 * Контракт локального хранилища (Room).
 * Реализация: [RoomPetLocalDataSource].
 */
interface PetLocalDataSource {

    fun observePet(petId: String): Flow<PetEntity?>
    suspend fun getPet(petId: String): PetEntity?
    suspend fun savePet(entity: PetEntity)

    suspend fun updateStats(
        petId: String,
        hunger: Int,
        energy: Int,
        cleanliness: Int,
        happiness: Int,
        hungerAnchor: Long,
        energyAnchor: Long,
        cleanlinessAnchor: Long,
        happinessAnchor: Long,
        timestamp: Long
    )
    suspend fun updateLifeState(
        petId: String,
        status: PetLifeStatus,
        deathCause: DeathCause?,
        diedAt: Long?,
        timestamp: Long
    )
    suspend fun updateStatsAndState(
        petId: String,
        stats: PetStats,
        state: PetLifeState,
        timestamp: Long
    )
    suspend fun updatePairId(petId: String, pairId: String?, timestamp: Long)
    suspend fun updateName(petId: String, name: String, timestamp: Long)
    suspend fun deletePet(petId: String)
    suspend fun deleteAll()

    suspend fun getPendingPets(): List<PetEntity>
    suspend fun getPetsByOwner(ownerId: String): List<PetEntity>
    suspend fun getAllActivePets(): List<PetEntity>

    suspend fun markSynced(petId: String)
    suspend fun markPending(petId: String)
    suspend fun markFailed(petId: String)
    suspend fun markRemoteConfirmed(petId: String)
    suspend fun markAllPending(): Int

    suspend fun migrateOwnerUserId(oldOwnerId: String?, newOwnerId: String, timestamp: Long)
}
