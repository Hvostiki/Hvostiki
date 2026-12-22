package com.bobryanskiy.hvostiki.feature.pet.data

import com.bobryanskiy.hvostiki.core.domain.error.SyncError
import com.bobryanskiy.hvostiki.core.domain.model.SyncStatus
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.di.IoDispatcher
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetLocalDataSource
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetEntity
import com.bobryanskiy.hvostiki.feature.pet.data.mapper.toDto
import com.bobryanskiy.hvostiki.feature.pet.data.mapper.toEntity
import com.bobryanskiy.hvostiki.feature.pet.data.remote.PetDto
import com.bobryanskiy.hvostiki.feature.pet.data.remote.PetRemoteDataSource
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

@Singleton
class PetSyncManager @Inject constructor(
    private val local: PetLocalDataSource,
    private val remote: PetRemoteDataSource,
    private val authRepository: AuthRepository,
    private val logger: AppLogger,
    @param:IoDispatcher private val io: CoroutineDispatcher
) {
    companion object {
        private const val TAG = "PetSyncManager"
        private const val MAX_RETRIES = 3
        private const val INITIAL_RETRY_DELAY_MS = 1_000L
        private const val MAX_RETRY_DELAY_MS = 10_000L
        private val PERMANENT_CODES: Set<FirebaseFirestoreException.Code> by lazy {
            setOf(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                FirebaseFirestoreException.Code.NOT_FOUND,
                FirebaseFirestoreException.Code.INVALID_ARGUMENT,
                FirebaseFirestoreException.Code.FAILED_PRECONDITION,
                FirebaseFirestoreException.Code.UNAUTHENTICATED
            )
        }
    }

    /**
     * Overload for manual sync (syncPetById) where we already have localEntity.
     */
    fun newerOf(remote: PetEntity, local: PetEntity?): PetEntity =
        if (local == null || remote.updatedAt > local.updatedAt) remote else local

    private fun isLocalNewer(local: PetEntity, remote: PetEntity): Boolean =
        if (local.versionMs > 0 && remote.versionMs > 0 && local.versionMs != remote.versionMs) local.versionMs > remote.versionMs
        else local.updatedAt > remote.updatedAt

    suspend fun resolveConflict(
        petId: String,
        remoteDto: PetDto?,
        localEntity: PetEntity,
        allowPush: Boolean = true
    ): PetEntity {
        if (!allowPush && localEntity.syncStatus == SyncStatus.PENDING) return localEntity
        return when {
            remoteDto == null && allowPush -> {
                logger.d(TAG, "🆕 Pet $petId not in cloud, creating")
                remote.upsertPet(petId, localEntity.toDto())
                localEntity.copy(syncStatus = SyncStatus.SYNCED, remoteConfirmed = true)
            }
            remoteDto == null -> localEntity.copy(syncStatus = SyncStatus.PENDING)
            isLocalNewer(localEntity, remoteDto.toEntity(petId)) && allowPush -> {
                logger.d(TAG, "⬆️ Local newer, pushing to cloud")
                remote.upsertPet(petId, localEntity.toDto())
                localEntity.copy(syncStatus = SyncStatus.SYNCED, remoteConfirmed = true)
            }
            isLocalNewer(localEntity, remoteDto.toEntity(petId)) ->
                localEntity.copy(syncStatus = SyncStatus.PENDING)
            (remoteDto.stats?.updatedAt ?: 0L) > localEntity.updatedAt -> {
                logger.d(TAG, "⬇️ Remote newer, pulling to local")
                remoteDto.toEntity(petId).copy(syncStatus = SyncStatus.SYNCED)
            }
            else -> {
                logger.d(TAG, "✅ Versions match, marking SYNCED")
                localEntity.copy(syncStatus = if (allowPush) SyncStatus.SYNCED else localEntity.syncStatus)
            }
        }
    }

    suspend fun syncPending(): DomainResult<Int, SyncError> = withContext(io) {
        val userId = authRepository.getCurrentUserId()
        if (userId == null) {
            logger.w(TAG, "User not authenticated, skipping sync")
            return@withContext DomainResult.Success(0)
        }

        val pendingPets = local.getPendingPets()
        if (pendingPets.isEmpty()) {
            logger.d(TAG, "No pending pets to sync")
            return@withContext DomainResult.Success(0)
        }

        logger.d(TAG, "Syncing ${pendingPets.size} pending pets")

        var successCount = 0
        var transientFailures = 0
        var permanentFailures = 0

        for ((id) in pendingPets) {
            when (val result = syncSinglePet(id)) {
                is DomainResult.Success -> successCount++
                is DomainResult.Failure -> when (val error = result.error) {
                    is SyncError.PermanentError -> {
                        permanentFailures++
                        local.markFailed(id)
                        logger.e(TAG, "Permanent sync failure for $id: ${error.reason}")
                    }
                    else -> {
                        transientFailures++
                        logger.w(TAG, "Sync failed for pet $id: $error")
                    }
                }
            }
        }

        logger.d(TAG, "Sync completed: $successCount ok, $transientFailures transient, $permanentFailures permanent")

        if (transientFailures == 0) {
            DomainResult.Success(successCount)
        } else {
            DomainResult.Failure(SyncError.PartialSuccess(successCount, transientFailures))
        }
    }

    private suspend fun syncSinglePet(petId: String): DomainResult<Unit, SyncError> {
        var retryDelay = INITIAL_RETRY_DELAY_MS

        repeat(MAX_RETRIES) { attempt ->
            try {
                var fromServer = true
                val remoteDto = try {
                    remote.getPet(petId)
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                        fromServer = false
                        logger.w(TAG, "Server unreachable for $petId, cache read (no push)")
                        remote.getPetCached(petId)
                    } else throw e
                }
                val localEntity = local.getPet(petId)
                    ?: throw IllegalStateException("Pet disappeared during sync")

                val syncedEntity = resolveConflict(petId, remoteDto, localEntity, allowPush = fromServer)
                local.savePet(syncedEntity)

                return DomainResult.Success(Unit)

            } catch (e: FirebaseFirestoreException) {
                if (e.code in PERMANENT_CODES) {
                    logger.e(TAG, "Permanent sync error for $petId (${e.code}), not retrying", e)
                    return DomainResult.Failure(SyncError.PermanentError(petId, e.code.name))
                }
                logger.e(TAG, "Sync attempt ${attempt + 1}/$MAX_RETRIES failed for $petId", e)
                if (attempt < MAX_RETRIES - 1) {
                    delay(retryDelay.milliseconds)
                    retryDelay = (retryDelay * 2).coerceAtMost(MAX_RETRY_DELAY_MS)
                }
            } catch (e: Exception) {
                logger.e(TAG, "Sync attempt ${attempt + 1}/$MAX_RETRIES failed for $petId", e)
                if (attempt < MAX_RETRIES - 1) {
                    delay(retryDelay.milliseconds)
                    retryDelay = (retryDelay * 2).coerceAtMost(MAX_RETRY_DELAY_MS)
                }
            }
        }

        return DomainResult.Failure(SyncError.NetworkError)
    }
}
