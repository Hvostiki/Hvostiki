package com.bobryanskiy.hvostiki.feature.pet.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bobryanskiy.hvostiki.core.domain.model.DeathCause
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow

/**
 * DAO для таблицы pets.
**/
@Dao
interface PetDao {

    @Query("SELECT * FROM ${PetColumns.PETS} WHERE ${PetColumns.ID} = :petId LIMIT 1")
    fun observePet(petId: String): Flow<PetEntity?>

    @Query("SELECT * FROM ${PetColumns.PETS} WHERE ${PetColumns.ID} = :petId LIMIT 1")
    suspend fun getPet(petId: String): PetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePet(pet: PetEntity)

    @Query("""
        UPDATE ${PetColumns.PETS} SET 
            ${PetColumns.HUNGER} = :hunger, 
            ${PetColumns.ENERGY} = :energy, 
            ${PetColumns.CLEANLINESS} = :cleanliness, 
            ${PetColumns.HAPPINESS} = :happiness, 
            ${PetColumns.UPDATED_AT} = :timestamp, 
            ${PetColumns.HUNGER_ANCHOR} = :hungerAnchor,
            ${PetColumns.ENERGY_ANCHOR} = :energyAnchor,
            ${PetColumns.CLEANLINESS_ANCHOR} = :cleanlinessAnchor,
            ${PetColumns.HAPPINESS_ANCHOR} = :happinessAnchor,
            ${PetColumns.SYNC_STATUS} = :syncStatus
        WHERE ${PetColumns.ID} = :petId
    """)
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
        timestamp: Long,
        syncStatus: SyncStatus
    )

    @Query("""
        UPDATE ${PetColumns.PETS} SET 
            ${PetColumns.HUNGER} = :hunger,
            ${PetColumns.ENERGY} = :energy,
            ${PetColumns.CLEANLINESS} = :cleanliness,
            ${PetColumns.HAPPINESS} = :happiness,
            ${PetColumns.HUNGER_ANCHOR} = :hungerAnchor,
            ${PetColumns.ENERGY_ANCHOR} = :energyAnchor,
            ${PetColumns.CLEANLINESS_ANCHOR} = :cleanlinessAnchor,
            ${PetColumns.HAPPINESS_ANCHOR} = :happinessAnchor,
            ${PetColumns.LIFE_STATUS} = :status,
            ${PetColumns.DEATH_CAUSE} = :deathCause,
            ${PetColumns.DIED_AT} = :diedAt,
            ${PetColumns.UPDATED_AT} = :timestamp,
            ${PetColumns.SYNC_STATUS} = :syncStatus
        WHERE ${PetColumns.ID} = :petId
    """)
    suspend fun updateStatsAndLifeState(
        petId: String,
        hunger: Int,
        energy: Int,
        cleanliness: Int,
        happiness: Int,
        hungerAnchor: Long,
        energyAnchor: Long,
        cleanlinessAnchor: Long,
        happinessAnchor: Long,
        status: PetLifeStatus,
        deathCause: DeathCause?,
        diedAt: Long?,
        timestamp: Long,
        syncStatus: SyncStatus
    )

    @Query("""
        UPDATE ${PetColumns.PETS} SET 
            ${PetColumns.LIFE_STATUS} = :status,
            ${PetColumns.DEATH_CAUSE} = :deathCause,
            ${PetColumns.DIED_AT} = :diedAt,
            ${PetColumns.UPDATED_AT} = :timestamp, 
            ${PetColumns.SYNC_STATUS} = :syncStatus
        WHERE ${PetColumns.ID} = :petId
    """)
    suspend fun updateLifeState(
        petId: String,
        status: PetLifeStatus,
        deathCause: DeathCause?,
        diedAt: Long?,
        timestamp: Long,
        syncStatus: SyncStatus
    )

    @Query("""
        UPDATE ${PetColumns.PETS} SET 
            ${PetColumns.CURRENT_PAIR_ID} = :pairId, 
            ${PetColumns.UPDATED_AT} = :timestamp, 
            ${PetColumns.SYNC_STATUS} = :syncStatus
        WHERE ${PetColumns.ID} = :petId
    """)
    suspend fun updatePairId(petId: String, pairId: String?, timestamp: Long, syncStatus: SyncStatus)

    @Query("""
        UPDATE ${PetColumns.PETS} SET 
            ${PetColumns.NAME} = :name, 
            ${PetColumns.UPDATED_AT} = :timestamp, 
            ${PetColumns.SYNC_STATUS} = :syncStatus 
        WHERE ${PetColumns.ID} = :petId
    """)
    suspend fun updateName(petId: String, name: String, timestamp: Long, syncStatus: SyncStatus)

    @Query("UPDATE ${PetColumns.PETS} SET ${PetColumns.SYNC_STATUS} = :syncStatus WHERE ${PetColumns.ID} = :petId")
    suspend fun setSyncStatus(petId: String, syncStatus: SyncStatus)

    @Query("UPDATE ${PetColumns.PETS} SET ${PetColumns.SYNC_STATUS} = :syncStatusTo WHERE ${PetColumns.SYNC_STATUS} = :syncStatusFrom")
    suspend fun markAll(syncStatusFrom: SyncStatus, syncStatusTo: SyncStatus): Int

    @Query("SELECT * FROM ${PetColumns.PETS} WHERE ${PetColumns.SYNC_STATUS} = :syncStatus")
    suspend fun getPetsWithStatus(syncStatus: SyncStatus): List<PetEntity>

    @Query("SELECT * FROM ${PetColumns.PETS} WHERE ${PetColumns.OWNER_USER_ID} = :ownerId")
    suspend fun getPetsByOwner(ownerId: String): List<PetEntity>

    @Query("SELECT * FROM ${PetColumns.PETS} WHERE ${PetColumns.LIFE_STATUS} = :status")
    suspend fun getPetsByLifeStatus(status: PetLifeStatus): List<PetEntity>

    @Query("""
        UPDATE ${PetColumns.PETS} SET 
            ${PetColumns.OWNER_USER_ID} = :newOwnerId,
            ${PetColumns.UPDATED_AT} = :timestamp, 
            ${PetColumns.SYNC_STATUS} = :syncStatus
        WHERE ${PetColumns.OWNER_USER_ID} = :oldOwnerId OR ${PetColumns.OWNER_USER_ID} IS NULL
    """)
    suspend fun migrateOwnerUserId(oldOwnerId: String?, newOwnerId: String, timestamp: Long, syncStatus: SyncStatus)

    @Query("UPDATE ${PetColumns.PETS} SET ${PetColumns.REMOTE_CONFIRMED} = 1 WHERE ${PetColumns.ID} = :petId")
    suspend fun markRemoteConfirmed(petId: String)

    @Query("DELETE FROM ${PetColumns.PETS} WHERE ${PetColumns.ID} = :petId")
    suspend fun deletePet(petId: String)

    @Query("DELETE FROM ${PetColumns.PETS}")
    suspend fun deleteAll()
}
