package com.bobryanskiy.hvostiki.feature.pet.data

import com.bobryanskiy.hvostiki.core.alarm.PetAlarmManager
import com.bobryanskiy.hvostiki.core.data.remote.SharedRemoteFlows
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
import com.bobryanskiy.hvostiki.core.notification.NotificationHelper
import com.bobryanskiy.hvostiki.core.di.IoDispatcher
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetStats
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.result.onFailure
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetLocalDataSource
import com.bobryanskiy.hvostiki.feature.pet.data.mapper.toDomain
import com.bobryanskiy.hvostiki.feature.pet.data.mapper.toDto
import com.bobryanskiy.hvostiki.feature.pet.data.mapper.toEntity
import com.bobryanskiy.hvostiki.feature.pet.data.remote.LifeStateDto
import com.bobryanskiy.hvostiki.feature.pet.data.remote.PetDto
import com.bobryanskiy.hvostiki.feature.pet.data.remote.PetRemoteDataSource
import com.bobryanskiy.hvostiki.feature.pet.data.remote.StatsDto
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

@Singleton
class PetRepositoryImpl @Inject constructor(
    private val local: PetLocalDataSource,
    private val remote: PetRemoteDataSource,
    private val authRepository: AuthRepository,
    private val petSyncManager: PetSyncManager,
    private val clock: Clock,
    private val logger: AppLogger,
    private val notificationHelper: NotificationHelper,
    private val petAlarmManager: PetAlarmManager,
    private val userRepository: UserRepository,
    private val sessionRepository: SessionRepository,
    @param:IoDispatcher private val io: CoroutineDispatcher
) : PetRepository {

    private val syncScope = CoroutineScope(
        SupervisorJob() + io + CoroutineExceptionHandler { _, e ->
            logger.e(TAG, "Uncaught sync scope exception", e)
        }
    )
    companion object {
        private const val TAG = "PetRepo"
        private const val DELETE_TIMEOUT_MS = 5_000L
    }

    private val remotePetFlows = SharedRemoteFlows<String, PetDto>(syncScope, logger, TAG)
    private val pendingSyncJobs = ConcurrentHashMap<String, Job>()


    override fun observePet(petId: String): Flow<Pet?> = flow {
        local.getPet(petId)?.let { emit(it.toDomain()) }

        coroutineScope {
            launch {
                if (!authRepository.isLoggedIn()) {
                    logger.d(TAG, "User not authenticated, skipping Firestore sync for $petId")
                    return@launch
                }
                try {
                    sharedRemotePet(petId).collect { dto ->
                        if (dto == null) return@collect
                        val remoteEntity = dto.toEntity(petId).copy(syncStatus = SyncStatus.SYNCED)
                        val localEntity = local.getPet(petId)
                        local.savePet(petSyncManager.newerOf(remoteEntity, localEntity))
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

    private fun sharedRemotePet(petId: String): Flow<PetDto?> =
        remotePetFlows.get(petId, "pet $petId") {
            remote.observePet(petId).onEach { dto -> if (dto == null) reconcileAbsentPet(petId) }
        }

    private suspend fun reconcileAbsentPet(petId: String) {
        val localEntity = local.getPet(petId)
        if (localEntity == null) {
            clearPetPointer(petId)
            return
        }
        // Одноразовая верификация: отличаем «документ удалён / доступ отозван»
        // от транзиентной ошибки. Удалять локальную копию вслепую нельзя.
        val remoteNow = try {
            remote.getPet(petId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                val uid = authRepository.getCurrentUserId()
                if (uid != null && localEntity.ownerUserId == uid) {
                    // Владелец по правилам не может потерять доступ к своему пету:
                    // это сбой оценки rules, а не кик. Локальную копию сохраняем.
                    logger.w(TAG, "PERMISSION_DENIED for own pet $petId, keeping local copy")
                    return
                }
                null // гость: доступ реально отозван (кик) — чистим ниже
            } else {
                logger.w(TAG, "Transient verify error for $petId, keeping local copy", e)
                return
            }
        } catch (e: Exception) {
            logger.w(TAG, "Verify get failed for $petId, keeping local copy", e)
            return
        }
        if (remoteNow != null) {
            logger.w(TAG, "Pet $petId still exists remotely (transient deny), keeping local copy")
            return
        }
        logger.w(TAG, "Pet $petId gone remotely, trusting server, cleaning")
        cleanupOrphan(petId)
    }

    private suspend fun clearPetPointer(petId: String) {
        if (sessionRepository.getActivePetId() == petId) sessionRepository.clearActivePetId()
        val uid = authRepository.getCurrentUserId()
        if (uid != null) {
            userRepository.updateUserSession(uid, null, null)
                .onFailure { logger.w(TAG, "Cloud pet pointer cleanup failed: $it") }
        }
    }

    private suspend fun cleanupOrphan(petId: String) {
        if (sessionRepository.getActivePetId() == petId) sessionRepository.clearActivePetId()
        local.deletePet(petId)
        petAlarmManager.cancelCheck(petId)
        notificationHelper.cancelPetNotification(petId)
        val uid = authRepository.getCurrentUserId()
        if (uid != null) {
            userRepository.updateUserSession(uid, petId = null, pairId = null)
                .onFailure { logger.w(TAG, "Session cleanup failed for $petId: $it") }
        }
        logger.d(TAG, "🧹 Orphan pet cleaned locally: $petId")
    }

    override suspend fun getPetById(petId: String): PetResult<Pet?> = execute {
        local.getPet(petId)?.toDomain()
    }

    override suspend fun createPet(pet: Pet): PetResult<String> = execute {
        val entity = pet.toEntity().copy(syncStatus = SyncStatus.PENDING)
        local.savePet(entity)
        if (authRepository.isLoggedIn()) {
            scheduleSync(pet.id, entity.toDto())
        }
        pet.id
    }

    override suspend fun savePet(pet: Pet): PetResult<Unit> = execute {
        val entity = pet.toEntity().copy(
            syncStatus = SyncStatus.PENDING,
            updatedAt = clock.currentTimeMillis(),
            remoteConfirmed = local.getPet(pet.id)?.remoteConfirmed ?: false
        )
        local.savePet(entity)
        if (authRepository.isLoggedIn()) {
            scheduleSync(pet.id, entity.toDto())
        }
    }

    override suspend fun updateStats(
        petId: String,
        hunger: Int,
        energy: Int,
        cleanliness: Int,
        happiness: Int,
        hungerAnchor: Long,
        energyAnchor: Long,
        cleanlinessAnchor: Long,
        happinessAnchor: Long
    ): PetResult<Unit> = execute {
        val now = clock.currentTimeMillis()
        local.updateStats(petId, hunger, energy, cleanliness, happiness,
            hungerAnchor, energyAnchor, cleanlinessAnchor, happinessAnchor,
            now)
        if (authRepository.isLoggedIn()) {
            scheduleStatsSync(petId, hunger, energy, cleanliness, happiness,
                hungerAnchor, energyAnchor, cleanlinessAnchor, happinessAnchor,
                now)
        }
    }

    override suspend fun updateCriticalState(petId: String, state: PetLifeState): PetResult<Unit> = execute {
        val old = local.getPet(petId)?.toDomain()?.lifeState
        if (old == state) return@execute
        val now = clock.currentTimeMillis()
        val stamped = if (state.status == PetLifeStatus.DEAD && state.diedAt == null)
            state.copy(diedAt = now) else state
        local.updateLifeState(petId, stamped.status, stamped.deathCause, stamped.diedAt, now)
        if (authRepository.isLoggedIn()) {
            scheduleLifeSync(petId, stamped, now)
        }
    }
    override suspend fun settleDecay(petId: String, stats: PetStats, state: PetLifeState): PetResult<Unit> = execute {
        val now = clock.currentTimeMillis()
        val stamped = if (state.status == PetLifeStatus.DEAD && state.diedAt == null)
            state.copy(diedAt = now) else state
        local.updateStatsAndState(petId, stats, stamped, now)
        if (authRepository.isLoggedIn()) {
            val dto = local.getPet(petId)?.toDto()
            val s = dto?.stats
            val l = dto?.lifeState
            if (s != null && l != null) scheduleStateSync(petId, s, l)
        }
    }

    override suspend fun updatePairId(petId: String, pairId: String?): PetResult<Unit> = execute {
        val now = clock.currentTimeMillis()
        local.updatePairId(petId, pairId, now)
        if (authRepository.isLoggedIn()) {
            schedulePairIdSync(petId, pairId, now)
        }
    }

    override suspend fun updatePetName(petId: String, name: String): PetResult<Unit> = execute {
        val trimmed = name.trim()
        if (trimmed.length !in NameLimits.PET_NAME_MIN..NameLimits.PET_NAME_MAX) {
            throw IllegalArgumentException("Invalid pet name length")
        }
        val now = clock.currentTimeMillis()
        local.updateName(petId, trimmed, now)
        if (authRepository.isLoggedIn()) {
            scheduleNameSync(petId, trimmed, now)
        }
    }

    override suspend fun deletePet(petId: String): PetResult<Unit> = withContext(io) {
        try {
            val entity = local.getPet(petId)
                ?: return@withContext DomainResult.Failure(PetError.PetNotFound)
            if (entity.remoteConfirmed) {
                // пет живёт в облаке (возможно, общий): удаление — серверная транзакция
                if (!authRepository.isLoggedIn())
                    return@withContext DomainResult.Failure(PetError.NotAuthenticated)
                val ok = withTimeoutOrNull(DELETE_TIMEOUT_MS.milliseconds) {
                    try {
                        remote.deletePet(petId)
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logger.w(TAG, "Remote delete failed", e)
                        false
                    }
                }
                if (ok != true) return@withContext DomainResult.Failure(PetError.Network)
            } else {
                // локальный-only пет: в облаке его нет; гасим отложенный пуш
                pendingSyncJobs.remove(petId)?.cancel()
            }
            local.deletePet(petId)
            notificationHelper.cancelPetNotification(petId)
            petAlarmManager.cancelCheck(petId)
            DomainResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e(TAG, "Delete pet failed", e)
            DomainResult.Failure(PetError.Database)
        }
    }

    override suspend fun deletePetLocal(petId: String): PetResult<Unit> = execute {
        petAlarmManager.cancelCheck(petId)
        notificationHelper.cancelPetNotification(petId)
        local.deletePet(petId)
    }

    override suspend fun clearLocalPets(): PetResult<Unit> = execute {
        local.deleteAll()
    }

    override suspend fun getAllPetsByOwner(ownerId: String): PetResult<List<Pet>> = execute {
        local.getPetsByOwner(ownerId).map { it.toDomain() }
    }

    override suspend fun getAllActivePets(): PetResult<List<Pet>> = execute {
        local.getAllActivePets().map { it.toDomain() }
    }

    override suspend fun petExistsRemotely(petId: String): PetResult<Boolean> = execute {
        try {
            remote.getPet(petId) != null
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) true else throw e
        }
    }

    override suspend fun syncPetsForOwner(ownerId: String): PetResult<List<Pet>> = execute {
        remote.getPetsByOwner(ownerId).map { [id, dto] ->
            val remoteEntity = dto.toEntity(id).copy(syncStatus = SyncStatus.SYNCED)
            val localEntity = local.getPet(id)
            val merged = if (localEntity == null) remoteEntity
                else petSyncManager.resolveConflict(id, dto, localEntity)
            local.savePet(merged)
            merged.toDomain()
        }
    }

    override suspend fun syncPetById(petId: String): PetResult<Pet> = execute {
        val localEntity = local.getPet(petId)
            ?: throw IllegalStateException("Pet $petId not found in local DB")

        val remoteDto = try {
            remote.getPet(petId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(TAG, "Remote get failed for $petId, keeping local PENDING", e)
            return@execute localEntity.copy(syncStatus = SyncStatus.PENDING).toDomain()
        }
        val syncedEntity = petSyncManager.resolveConflict(petId, remoteDto, localEntity)

        local.savePet(syncedEntity)
        syncedEntity.toDomain()
    }

    override suspend fun syncAllPending(): SyncResult<Int> = petSyncManager.syncPending()

    private fun scheduleLifeSync(petId: String, state: PetLifeState, updatedAt: Long) {
        syncScope.launch {
            try {
                remote.updatePetLifeState(
                    petId, state.status.name, state.deathCause?.name, state.diedAt, updatedAt
                )
                local.markSynced(petId)
            } catch (e: Exception) {
                logger.w(TAG, "Remote updateLifeState failed for $petId", e)
            }
        }
    }
    private fun scheduleStateSync(petId: String, stats: StatsDto, lifeState: LifeStateDto) {
        syncScope.launch {
            try {
                remote.updatePetStatsAndLifeState(petId, stats, lifeState)
                local.markSynced(petId)
            } catch (e: Exception) {
                logger.w(TAG, "Remote settle failed for $petId", e)
            }
        }
    }

    private fun scheduleSync(petId: String, dto: PetDto) {
        pendingSyncJobs[petId] = syncScope.launch {
            try {
                if (local.getPet(petId) == null) return@launch
                remote.upsertPet(petId, dto)
                local.markSynced(petId)
                local.markRemoteConfirmed(petId)
            } catch (e: Exception) {
                logger.e(TAG, "Sync failed for $petId", e)
            } finally {
                pendingSyncJobs.remove(petId)
            }
        }
    }

    private fun scheduleStatsSync(
        petId: String,
        hunger: Int,
        energy: Int,
        cleanliness: Int,
        happiness: Int,
        hungerAnchor: Long,
        energyAnchor: Long,
        cleanlinessAnchor: Long,
        happinessAnchor: Long,
        updatedAt: Long
    ) {
        syncScope.launch {
            try {
                remote.updatePetStats(petId, hunger, energy, cleanliness, happiness,
                    hungerAnchor, energyAnchor, cleanlinessAnchor, happinessAnchor,
                    updatedAt)
                local.markSynced(petId)
            } catch (e: Exception) {
                logger.w(TAG, "Remote updateStats failed", e)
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
        } catch (e: FirebaseFirestoreException) {
            logger.e(TAG, "Firestore error in local-facing operation", e)
            DomainResult.Failure(
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                    e.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
                    ) PetError.NotAuthenticated else PetError.Network
            )
        } catch (e: Exception) {
            logger.e(TAG, "CRITICAL DB ERROR", e)
            DomainResult.Failure(PetError.Database)
        }
    }
}
