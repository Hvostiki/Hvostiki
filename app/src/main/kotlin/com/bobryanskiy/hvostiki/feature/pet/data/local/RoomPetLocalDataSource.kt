package com.bobryanskiy.hvostiki.feature.pet.data.local

import com.bobryanskiy.hvostiki.core.domain.model.DeathCause
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeState
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetStats
import com.bobryanskiy.hvostiki.core.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-реализация [PetLocalDataSource].
 * Тонкая делегация в DAO — вся логика в repository.
 */
@Singleton
class RoomPetLocalDataSource @Inject constructor(
    private val petDao: PetDao
) : PetLocalDataSource {

    override fun observePet(petId: String): Flow<PetEntity?> = petDao.observePet(petId)
    override suspend fun getPet(petId: String): PetEntity? = petDao.getPet(petId)
    override suspend fun savePet(entity: PetEntity) = petDao.savePet(entity)

    override suspend fun updateStats(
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
    ) = petDao.updateStats(
        petId, hunger, energy, cleanliness, happiness, hungerAnchor, energyAnchor, cleanlinessAnchor, happinessAnchor,
        timestamp, SyncStatus.PENDING)

    override suspend fun updateLifeState(
        petId: String,
        status: PetLifeStatus,
        deathCause: DeathCause?,
        diedAt: Long?,
        timestamp: Long
    ) = petDao.updateLifeState(petId, status, deathCause, diedAt, timestamp, SyncStatus.PENDING)

    override suspend fun updateStatsAndState(
        petId: String,
        stats: PetStats,
        state: PetLifeState,
        timestamp: Long
    ) = petDao.updateStatsAndLifeState(
        petId,
        stats.hunger, stats.energy, stats.cleanliness, stats.happiness,
        stats.hungerAnchor, stats.energyAnchor, stats.cleanlinessAnchor, stats.happinessAnchor,
        state.status, state.deathCause, state.diedAt,
        timestamp, SyncStatus.PENDING
    )

    override suspend fun updatePairId(petId: String, pairId: String?, timestamp: Long) =
        petDao.updatePairId(petId, pairId, timestamp, SyncStatus.PENDING)

    override suspend fun updateName(petId: String, name: String, timestamp: Long) =
        petDao.updateName(petId, name, timestamp, SyncStatus.PENDING)

    override suspend fun deletePet(petId: String) = petDao.deletePet(petId)
    override suspend fun deleteAll() = petDao.deleteAll()

    override suspend fun getPendingPets(): List<PetEntity> = petDao.getPetsWithStatus(SyncStatus.PENDING)
    override suspend fun getPetsByOwner(ownerId: String): List<PetEntity> = petDao.getPetsByOwner(ownerId)
    override suspend fun getAllActivePets(): List<PetEntity> = petDao.getPetsByLifeStatus(PetLifeStatus.NORMAL)

    override suspend fun markSynced(petId: String) = petDao.setSyncStatus(petId, SyncStatus.SYNCED)
    override suspend fun markFailed(petId: String) = petDao.setSyncStatus(petId, SyncStatus.FAILED)
    override suspend fun markPending(petId: String) = petDao.setSyncStatus(petId, SyncStatus.PENDING)
    override suspend fun markRemoteConfirmed(petId: String) = petDao.markRemoteConfirmed(petId)
    override suspend fun markAllPending() = petDao.markAll(SyncStatus.SYNCED, SyncStatus.PENDING)

    override suspend fun migrateOwnerUserId(oldOwnerId: String?, newOwnerId: String, timestamp: Long) =
        petDao.migrateOwnerUserId(oldOwnerId, newOwnerId, timestamp, SyncStatus.PENDING)
}
