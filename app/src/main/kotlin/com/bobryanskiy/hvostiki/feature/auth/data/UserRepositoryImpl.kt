package com.bobryanskiy.hvostiki.feature.auth.data

import com.bobryanskiy.hvostiki.core.di.IoDispatcher
import com.bobryanskiy.hvostiki.core.domain.error.UserError
import com.bobryanskiy.hvostiki.core.domain.model.User
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.UserResult
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.data.mapper.toDomain
import com.bobryanskiy.hvostiki.feature.auth.data.mapper.toDto
import com.bobryanskiy.hvostiki.feature.auth.data.remote.UserRemoteDataSource
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

@Singleton
class UserRepositoryImpl @Inject constructor(
    private val remote: UserRemoteDataSource,
    private val auth: FirebaseAuth,
    private val clock: Clock,
    private val logger: AppLogger,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : UserRepository {

    companion object { private const val TAG = "UserRepository" }

    override fun observeCurrentUser(): Flow<User?> {
        val uid = auth.currentUser?.uid ?: return flow { emit(null) }
        return observeUser(uid)
    }

    override fun getCurrentUserId(): String? = auth.currentUser?.uid

    override suspend fun getUser(uid: String): UserResult<User?> = try {
        DomainResult.Success(remote.getUser(uid)?.toDomain())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.w(TAG, "Failed to get user $uid", e)
        DomainResult.Failure(mapToUserError(e))
    }

    override fun observeUser(uid: String): Flow<User?> =
        remote.observeUser(uid)
            .map { dto -> dto?.toDomain() }
            .catch { e ->
                logger.e(TAG, "Error observing user $uid", e)
                emit(null)
            }
            .flowOn(ioDispatcher + CoroutineName("UserRepo-$uid"))

    override suspend fun createUser(uid: String): UserResult<Unit> = try {
        if (remote.userExists(uid)) {
            logger.d(TAG, "User doc already exists: $uid")
        } else {
            remote.createUser(uid, User(
                uid = uid,
                createdAt = clock.currentTimeMillis(),
                nickname = null,
                activePetId = null,
                activePairId = null
            ).toDto())
        }
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.e(TAG, "Failed to create user doc $uid", e)
        DomainResult.Failure(mapToUserError(e))
    }

    override suspend fun updateUserSession(uid: String, petId: String?, pairId: String?): UserResult<Unit> =
        sessionWrite(uid, "✅ User session updated: petId=$petId, pairId=$pairId") {
            remote.updateSession(uid, petId, pairId)
        }

    override suspend fun updateActivePet(uid: String, petId: String?): UserResult<Unit> =
        sessionWrite(uid, "✅ Active pet updated: petId=$petId") {
            remote.updateActivePet(uid, petId)
        }

    private suspend fun sessionWrite(
        uid: String,
        logSuccess: String,
        block: suspend () -> Unit
    ): UserResult<Unit> = try {
        block()
        logger.d(TAG, logSuccess)
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseFirestoreException) {
        if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
            logger.d(TAG, "User doc absent, session write skipped: $uid")
            DomainResult.Success(Unit)
        } else {
            logger.w(TAG, "Session cache update failed for $uid", e)
            DomainResult.Failure(mapToUserError(e))
        }
    } catch (e: Exception) {
        logger.w(TAG, "Session cache update failed for $uid", e)
        DomainResult.Failure(mapToUserError(e))
    }

    override suspend fun updateNickname(uid: String, nickname: String): UserResult<Unit> = try {
        remote.updateNickname(uid, nickname)
        logger.d(TAG, "✅ Nickname updated for $uid")
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.e(TAG, "Failed to update nickname for $uid", e)
        DomainResult.Failure(mapToUserError(e))
    }

    override suspend fun getUserNickname(uid: String): UserResult<String?> = try {
        DomainResult.Success(remote.getNickname(uid))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.w(TAG, "Failed to get nickname for $uid", e)
        DomainResult.Failure(mapToUserError(e))
    }

    override suspend fun deleteProfile(uid: String): UserResult<Unit> = try {
        remote.deleteUser(uid)
        logger.d(TAG, "🗑️ User doc deleted: $uid")
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.e(TAG, "Failed to delete user doc $uid", e)
        DomainResult.Failure(mapToUserError(e))
    }

    private fun mapToUserError(error: Throwable): UserError = when (error) {
        is FirebaseFirestoreException -> when (error.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.CANCELLED -> UserError.Network
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                if (auth.currentUser == null) UserError.NotAuthenticated else UserError.Unknown
            else -> UserError.Unknown
        }
        else -> UserError.Unknown
    }
}
