package com.bobryanskiy.hvostiki.feature.pair.data

import com.bobryanskiy.hvostiki.core.di.IoDispatcher
import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.model.PendingRequest
import com.bobryanskiy.hvostiki.core.domain.model.PetPair
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.core.domain.util.NameLimits
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.data.remote.PairKeys
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.feature.pair.data.mapper.toDomain
import com.bobryanskiy.hvostiki.feature.pair.data.remote.FirestorePairRemoteDataSource
import com.bobryanskiy.hvostiki.feature.pair.data.remote.InviteKeyDto
import com.bobryanskiy.hvostiki.feature.pair.data.remote.PairDto
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PairRepositoryImpl @Inject constructor(
    private val remote: FirestorePairRemoteDataSource,
    private val petRepository: PetRepository,
    private val userRepository: UserRepository,
    private val balanceConfigRepository: BalanceConfigRepository,
    private val clock: Clock,
    private val logger: AppLogger,
    @param:IoDispatcher private val io: CoroutineDispatcher
) : PairRepository {


    companion object {
        private const val TAG = "PairRepo"
        private val inviteRandom = SecureRandom()
    }

    private val syncScope = CoroutineScope(
        SupervisorJob() + io + CoroutineExceptionHandler { _, e ->
            logger.e(TAG, "Uncaught pair sync exception", e)
        }
    )
    private val remotePairFlows = ConcurrentHashMap<String, Flow<PairDto?>>()

    override fun observePair(pairId: String): Flow<PetPair?> =
        sharedRemotePair(pairId)
            .map { dto -> dto?.toDomain(pairId) }

    private fun sharedRemotePair(pairId: String): Flow<PairDto?> =
        remotePairFlows.getOrPut(pairId) {
            remote.observePair(pairId)
                .catch { e ->
                    logger.w(TAG, "Remote pair flow failed for $pairId", e)
                    emit(null)
                }
                .shareIn(syncScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)
        }

    override fun observePendingRequests(pairId: String): Flow<List<PendingRequest>> =
        remote.observePendingRequests(pairId)
            .map { list ->
                list.mapNotNull { map ->
                    val guestId = map[PairKeys.PENDING_REQUEST_GUEST_ID] as? String ?: return@mapNotNull null
                    val requestedAt = (map[PairKeys.PENDING_REQUEST_REQUESTED_AT] as? Timestamp)
                        ?.toDate()?.time ?: clock.currentTimeMillis()
                    PendingRequest(guestId = guestId, requestedAt = requestedAt)
                }
            }
            .catch { e ->
                logger.e(TAG, "Error observing requests for $pairId", e)
                emit(emptyList())
            }

    override suspend fun createPair(
        creatorId: String,
        pairName: String,
        petId: String
    ): PairResult<PetPair> = try {
        val pairId = remote.generateDocumentId(PairKeys.PAIRS)
        val now = clock.currentTimeMillis()
        val config = balanceConfigRepository.get()

        val dto = PairDto(
            name = pairName,
            userId1 = creatorId,
            userId2 = null,
            currentPetId = petId,
            status = PairStatus.PENDING.name,
            createdAt = now,
            updatedAt = now,
            inviteKey = InviteKeyDto(
                code = generateRandomCode(),
                expiresAt = now + config.inviteValidityMs
            ),
            pendingRequest = null
        )

        remote.upsertPair(pairId, dto)

        petRepository.updatePairId(petId, pairId)
        userRepository.updateUserSession(creatorId, petId, pairId)

        DomainResult.Success(dto.toDomain(pairId))
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "createPair failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun generateInviteKey(pairId: String): PairResult<String> = try {
        val config = balanceConfigRepository.get()
        val code = generateRandomCode()
        val expiresAt = clock.currentTimeMillis() + config.inviteValidityMs

        remote.generateInviteKey(pairId, code, expiresAt)

        DomainResult.Success(code)
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "generateInviteKey failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun findPairByInviteKey(inviteKey: String): PairResult<PetPair> = try {
        val [pairId, dto] = remote.findPairByInviteKey(inviteKey)
            ?: return DomainResult.Failure(PairError.PairNotFound)

        val pair = dto.toDomain(pairId)

        if (pair.userId2 != null) return DomainResult.Failure(PairError.AlreadyJoined)
        if (pair.status != PairStatus.PENDING) return DomainResult.Failure(PairError.InvalidRequest)

        DomainResult.Success(pair)
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "findPairByInviteKey failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun requestJoin(pairId: String, guestId: String): PairResult<Unit> = try {
        remote.requestJoin(pairId, guestId)

        userRepository.updateUserSession(guestId, null, pairId)

        DomainResult.Success(Unit)
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "requestJoin failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun acceptJoinRequest(pairId: String, guestId: String): PairResult<Unit> = try {
        remote.acceptJoinRequest(pairId, guestId)
        DomainResult.Success(Unit)
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "acceptJoinRequest failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun rejectJoinRequest(pairId: String): PairResult<Unit> = try {
        remote.rejectJoinRequest(pairId)
        DomainResult.Success(Unit)
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "rejectJoinRequest failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun cancelJoinRequest(pairId: String, guestId: String): PairResult<Unit> = try {
        remote.cancelJoinRequest(pairId, guestId)
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        logger.e(TAG, "cancelJoinRequest failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun leaveSession(pairId: String, userId: String): PairResult<Unit> = try {
        remote.leaveSession(pairId)
        userRepository.updateUserSession(userId, null, null)
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        logger.e(TAG, "leaveSession failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun endSession(pairId: String, callerId: String): PairResult<Unit> = try {
        remote.endSession(pairId)

        userRepository.updateUserSession(callerId, null, null)

        DomainResult.Success(Unit)
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "endSession failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun kickPartner(pairId: String): PairResult<Unit> = try {
        val config = balanceConfigRepository.get()
        val code = generateRandomCode()
        val expiresAt = clock.currentTimeMillis() + config.inviteValidityMs

        remote.kickPartner(pairId, code, expiresAt)
        DomainResult.Success(Unit)
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "kickPartner failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun updatePairName(pairId: String, newName: String): PairResult<Unit> = try {
        val trimmed = newName.trim()
        if (trimmed.length !in NameLimits.PAIR_NAME_MIN..NameLimits.PAIR_NAME_MAX) {
            return DomainResult.Failure(PairError.InvalidInput)
        }

        remote.updatePairName(pairId, trimmed)

        DomainResult.Success(Unit)
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "updatePairName failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun getPair(pairId: String): PairResult<PetPair?> = try {
        val dto = remote.getPair(pairId)
        val pair = dto?.toDomain(pairId)
        DomainResult.Success(pair)
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "getPair failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun getPairsWhereHost(uid: String): PairResult<List<PetPair>> = try {
        DomainResult.Success(
            remote.getPairsByUserId1(uid).map { [id, dto] -> dto.toDomain(id) }
        )
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "getPairsWhereHost failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun getPairsWhereGuest(uid: String): PairResult<List<PetPair>> = try {
        DomainResult.Success(
            remote.getPairsByUserId2(uid).map { [id, dto] -> dto.toDomain(id) }
        )
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "getPairsWhereGuest failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun getPairsWherePendingGuest(uid: String): PairResult<List<PetPair>> = try {
        DomainResult.Success(
            remote.getPairsByPendingGuest(uid).map { [id, dto] -> dto.toDomain(id) }
        )
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "getPairsWherePendingGuest failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    override suspend fun deletePair(pairId: String): PairResult<Unit> = try {
        remote.deletePair(pairId)
        DomainResult.Success(Unit)
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        logger.e(TAG, "deletePair failed", e)
        DomainResult.Failure(mapToPairError(e))
    }

    private fun generateRandomCode(length: Int = 6): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        return (1..length).map { chars[inviteRandom.nextInt(chars.length)] }.joinToString("")
    }

    private fun mapToPairError(error: Throwable): PairError = when (error) {
        is FirebaseFirestoreException -> when (error.code) {
            FirebaseFirestoreException.Code.NOT_FOUND -> PairError.PairNotFound
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
                if (userRepository.getCurrentUserId() == null) PairError.NotAuthenticated
                else PairError.InvalidRequest
            }
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.CANCELLED -> PairError.Network
            else -> PairError.Unknown
        }
        is CancellationException -> throw error
        is IllegalArgumentException, is IllegalStateException -> PairError.InvalidRequest
        else -> PairError.Unknown
    }
}
