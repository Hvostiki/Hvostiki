package com.bobryanskiy.hvostiki.feature.pet.data

import com.bobryanskiy.hvostiki.core.domain.error.PetError
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeState
import com.bobryanskiy.hvostiki.core.domain.model.SyncStatus
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.domain.result.SyncResult
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.core.domain.util.NameLimits
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.di.IoDispatcher
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.feature.pet.data.local.LocalPetDataSource
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetEntity
import com.bobryanskiy.hvostiki.feature.pet.data.mapper.toDomain
import com.bobryanskiy.hvostiki.feature.pet.data.mapper.toDto
import com.bobryanskiy.hvostiki.feature.pet.data.mapper.toEntity
import com.bobryanskiy.hvostiki.feature.pet.data.remote.PetDto
import com.bobryanskiy.hvostiki.feature.pet.data.remote.PetRemoteDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PetRepositoryImpl @Inject constructor(
    private val local: LocalPetDataSource,
    private val remote: PetRemoteDataSource,
    private val authRepository: AuthRepository,
    private val petSyncManager: PetSyncManager,
    private val clock: Clock,
    private val logger: AppLogger,
    @param:IoDispatcher private val io: CoroutineDispatcher
) : PetRepository {

    private val syncScope = CoroutineScope(SupervisorJob() + io)

    companion object {
        private const val TAG = "PetRepo"
    }


    override fun observePet(petId: String): Flow<Pet?> = flow {
        local.getPet(petId)?.let { emit(it.toDomain()) }

        coroutineScope {
            launch {
                if (!authRepository.isLoggedIn()) {
                    logger.d(TAG, "User not authenticated, skipping Firestore sync for $petId")
                    return@launch
                }

                try {
                    remote.observePet(petId).collect { dto ->
                        if (dto == null) {
                            local.deletePet(petId)
                            logger.d(TAG, "🗑️ Pet deleted in cloud, removed locally: $petId")
                            return@collect
                        }

                        petSyncManager.resolveConflict(petId, dto)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.e(TAG, "Firestore observe error for $petId", e)
                }
            }

            local.observePet(petId)
                .mapNotNull { it?.toDomain() }
                .distinctUntilChanged()
                .collect { pet -> emit(pet) }
        }
    }.flowOn(io)


    override suspend fun getPetById(petId: String): PetResult<Pet?> = execute {
        local.getPet(petId)?.toDomain()
    }

    override suspend fun createPet(pet: Pet): PetResult<String> = execute {
        val entity = pet.toEntity().copy(syncStatus = SyncStatus.PENDING)
        val dto = entity.toDto()

        local.savePet(entity)
        scheduleSync(pet.id, dto)
        pet.id
    }

    override suspend fun savePet(pet: Pet): PetResult<Unit> = execute {
        val entity = pet.toEntity().copy(
            syncStatus = SyncStatus.PENDING,
            updatedAt = clock.currentTimeMillis()
        )
        local.savePet(entity)
        scheduleSync(pet.id, entity.toDto())
    }

    override suspend fun updateStats(
        petId: String,
        hunger: Int,
        energy: Int,
        cleanliness: Int,
        happiness: Int
    ): PetResult<Unit> = execute {
        val now = clock.currentTimeMillis()
        local.updateStats(petId, hunger, energy, cleanliness, happiness, now)
        local.markPending(petId)
        scheduleStatsSync(petId, hunger, energy, cleanliness, happiness, now)
    }

    override suspend fun updateCriticalState(petId: String, state: PetLifeState): PetResult<Unit> = execute {
        val now = clock.currentTimeMillis()
        local.updateLifeState(petId, state.status, state.deathCause, now)
        local.markPending(petId)
        scheduleLifeStateSync(petId, state.status.name, state.deathCause?.name, now)
    }

    override suspend fun updatePairId(petId: String, pairId: String?): PetResult<Unit> = execute {
        val now = clock.currentTimeMillis()
        local.updatePairId(petId, pairId, now)
        local.markPending(petId)
        schedulePairIdSync(petId, pairId, now)
    }

    override suspend fun updatePetName(petId: String, name: String): PetResult<Unit> = execute {
        val trimmed = name.trim()
        if (trimmed.length !in NameLimits.PET_NAME_MIN..NameLimits.PET_NAME_MAX) {
            throw IllegalArgumentException("Invalid pet name length")
        }

        val now = clock.currentTimeMillis()
        local.updateName(petId, trimmed, now)
        local.markPending(petId)
        scheduleNameSync(petId, trimmed, now)
    }

    override suspend fun deletePet(petId: String): PetResult<Unit> = withContext(io) {
        try {
            runCatching { remote.deletePet(petId) }
                .onFailure { e -> logger.w(TAG, "Remote delete failed (ignored)", e) }
            local.deletePet(petId)
            DomainResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e(TAG, "Delete pet failed", e)
            DomainResult.Failure(PetError.Database)
        }
    }


    override suspend fun getAllPetsByOwner(ownerId: String): PetResult<List<Pet>> = execute {
        local.getPetsByOwner(ownerId).map { it.toDomain() }
    }

    override suspend fun getAllActivePets(): PetResult<List<Pet>> = execute {
        local.getAllActivePets().map { it.toDomain() }
    }

    override suspend fun syncPetsForOwner(ownerId: String): PetResult<List<Pet>> = execute {
        val pairs: List<Pair<String, PetDto>> = remote.getPetsByOwner(ownerId)
        val entities = pairs.map { (id, dto) -> dto.toEntity(id).copy(syncStatus = SyncStatus.SYNCED) }
        entities.forEach { local.savePet(it) }
        entities.map { it.toDomain() }
    }

    override suspend fun syncPetById(petId: String): PetResult<Pet> = execute {
        val localEntity = local.getPet(petId)
            ?: throw IllegalStateException("Pet $petId not found in local DB")

        val remoteDto = runCatching { remote.getPet(petId) }.getOrNull()
        val syncedEntity = petSyncManager.resolveConflict(petId, remoteDto, localEntity)

        local.savePet(syncedEntity)
        syncedEntity.toDomain()
    }

    override suspend fun syncAllPending(): SyncResult<Int> = petSyncManager.syncPending()


    private fun scheduleSync(petId: String, dto: PetDto) {
        syncScope.launch {
            try {
                remote.upsertPet(petId, dto)
                local.markSynced(petId)
            } catch (e: Exception) {
                logger.e(TAG, "Sync failed for $petId", e)
            }
        }
    }

    private fun scheduleStatsSync(
        petId: String,
        hunger: Int,
        energy: Int,
        cleanliness: Int,
        happiness: Int,
        updatedAt: Long
    ) {
        syncScope.launch {
            try {
                remote.updatePetStats(petId, hunger, energy, cleanliness, happiness, updatedAt)
                local.markSynced(petId)
            } catch (e: Exception) {
                logger.w(TAG, "Remote updateStats failed", e)
            }
        }
    }

    private fun scheduleLifeStateSync(petId: String, status: String, deathCause: String?, updatedAt: Long) {
        syncScope.launch {
            try {
                remote.updatePetLifeState(petId, status, deathCause, updatedAt)
                local.markSynced(petId)
            } catch (e: Exception) {
                logger.w(TAG, "Remote updateLifeState failed", e)
            }
        }
    }

    private fun schedulePairIdSync(petId: String, pairId: String?, updatedAt: Long) {
        syncScope.launch {
            try {
                remote.updatePetPairId(petId, pairId, updatedAt)
                local.markSynced(petId)
            } catch (e: Exception) {
                logger.w(TAG, "Remote updatePairId failed", e)
            }
        }
    }

    private fun scheduleNameSync(petId: String, name: String, updatedAt: Long) {
        syncScope.launch {
            try {
                remote.updatePetName(petId, name, updatedAt)
                local.markSynced(petId)
            } catch (e: Exception) {
                logger.w(TAG, "Remote updatePetName failed", e)
            }
        }
    }

    private suspend fun <T> execute(block: suspend () -> T): PetResult<T> = withContext(io) {
        try {
            DomainResult.Success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e(TAG, "CRITICAL DB ERROR", e)
            DomainResult.Failure(PetError.Database)
        }
    }
}
