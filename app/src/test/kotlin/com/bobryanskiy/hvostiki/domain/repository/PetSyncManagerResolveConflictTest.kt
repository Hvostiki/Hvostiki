package com.bobryanskiy.hvostiki.domain.repository

import com.bobryanskiy.hvostiki.core.domain.model.SyncStatus
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.pet.data.PetSyncManager
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetLocalDataSource
import com.bobryanskiy.hvostiki.feature.pet.data.mapper.toDto
import com.bobryanskiy.hvostiki.feature.pet.data.mapper.toEntity
import com.bobryanskiy.hvostiki.feature.pet.data.remote.PetRemoteDataSource
import com.bobryanskiy.hvostiki.petStats
import com.bobryanskiy.hvostiki.testPet
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever

class PetSyncManagerResolveConflictTest {

    private val local = mock<PetLocalDataSource>()
    private val remote = mock<PetRemoteDataSource>()
    private val auth = mock<AuthRepository>()
    private val logger = mock<AppLogger>()
    private val manager = PetSyncManager(local, remote, auth, logger, Dispatchers.Unconfined)

    @Test
    fun `offline cache read never clobbers PENDING local (H4 regression)`() = runTest {
        val localEntity = testPet(stats = petStats(updatedAt = 2000L)).toEntity()
            .copy(syncStatus = SyncStatus.PENDING)
        val remoteDto = testPet(stats = petStats(updatedAt = 1000L)).toEntity().toDto()
        val result = manager.resolveConflict("pet-1", remoteDto, localEntity, allowPush = false)
        assertEquals(localEntity, result)
        verifyBlocking(remote, never()) { upsertPet(any(), any()) }
    }

    @Test
    fun `local newer with server answer pushes and confirms`() = runTest {
        val localEntity = testPet(stats = petStats(updatedAt = 2000L)).toEntity()
            .copy(syncStatus = SyncStatus.PENDING)
        val remoteDto = testPet(stats = petStats(updatedAt = 1000L)).toEntity().toDto()
        whenever { remote.upsertPet(any(), any()) }.thenReturn(Unit)
        val result = manager.resolveConflict("pet-1", remoteDto, localEntity, allowPush = true)
        assertEquals(SyncStatus.SYNCED, result.syncStatus)
        assertEquals(true, result.remoteConfirmed)
        verifyBlocking(remote) { upsertPet(eq("pet-1"), any()) }
    }

    @Test
    fun `server version beats client clock (H4 phase 2)`() = runTest {
        val localEntity = testPet(stats = petStats(updatedAt = 3000L)).toEntity()
            .copy(syncStatus = SyncStatus.PENDING, versionMs = 5000L)
        val remoteDto = testPet(stats = petStats(updatedAt = 4000L)).toEntity().toDto()
            .let { dto -> dto.copy(stats = dto.stats?.copy(version = Timestamp(4L, 0))) }
        whenever { remote.upsertPet(any(), any()) }.thenReturn(Unit)
        // updatedAt у remote новее, но серверная версия старее → локаль побеждает и пушится
        val result = manager.resolveConflict("pet-1", remoteDto, localEntity, allowPush = true)
        assertEquals(SyncStatus.SYNCED, result.syncStatus)
        verifyBlocking(remote) { upsertPet(eq("pet-1"), any()) }
    }

    @Test
    fun `remote newer pulls`() = runTest {
        val localEntity = testPet(stats = petStats(updatedAt = 1000L)).toEntity()
        val remoteDto = testPet(stats = petStats(updatedAt = 2000L)).toEntity().toDto()
        val result = manager.resolveConflict("pet-1", remoteDto, localEntity, allowPush = true)
        assertEquals(2000L, result.updatedAt)
        assertEquals(SyncStatus.SYNCED, result.syncStatus)
    }

    @Test
    fun `absent remote without server answer keeps PENDING, no blind push`() = runTest {
        val localEntity = testPet(stats = petStats(updatedAt = 2000L)).toEntity()
            .copy(syncStatus = SyncStatus.PENDING)
        val result = manager.resolveConflict("pet-1", null, localEntity, allowPush = false)
        assertEquals(SyncStatus.PENDING, result.syncStatus)
        verifyBlocking(remote, never()) { upsertPet(any(), any()) }
    }
}
