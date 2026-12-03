package com.bobryanskiy.hvostiki.feature.pair.domain

import com.bobryanskiy.hvostiki.core.domain.model.PendingRequest
import com.bobryanskiy.hvostiki.core.domain.model.PetPair
import com.bobryanskiy.hvostiki.core.domain.result.PairResult
import kotlinx.coroutines.flow.Flow

interface PairRepository {
    fun observePair(pairId: String): Flow<PetPair?>
    fun observePendingRequests(pairId: String): Flow<List<PendingRequest>>

    suspend fun getPair(pairId: String): PairResult<PetPair?>
    suspend fun getPairsWhereHost(uid: String): PairResult<List<PetPair>>
    suspend fun getPairsWhereGuest(uid: String): PairResult<List<PetPair>>
    suspend fun getPairsWherePendingGuest(uid: String): PairResult<List<PetPair>>

    suspend fun createPair(creatorId: String, pairName: String, petId: String): PairResult<PetPair>
    suspend fun generateInviteKey(pairId: String): PairResult<String>
    suspend fun findPairByInviteKey(inviteKey: String): PairResult<PetPair>
    suspend fun updatePairName(pairId: String, newName: String): PairResult<Unit>

    suspend fun requestJoin(pairId: String, guestId: String): PairResult<Unit>
    suspend fun acceptJoinRequest(pairId: String, guestId: String, callerId: String): PairResult<Unit>
    suspend fun rejectJoinRequest(pairId: String, guestId: String, callerId: String): PairResult<Unit>
    suspend fun cancelJoinRequest(pairId: String, guestId: String): PairResult<Unit>
    suspend fun leaveSession(pairId: String, userId: String): PairResult<Unit>
    suspend fun endSession(pairId: String, callerId: String): PairResult<Unit>
    suspend fun kickPartner(pairId: String, callerId: String): PairResult<Unit>
    suspend fun deletePair(pairId: String): PairResult<Unit>
}
