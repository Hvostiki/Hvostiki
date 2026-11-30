package com.bobryanskiy.hvostiki.feature.pair.data.mapper

import com.bobryanskiy.hvostiki.core.domain.model.InviteKey
import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.model.PendingRequest
import com.bobryanskiy.hvostiki.core.domain.model.PetPair
import com.bobryanskiy.hvostiki.feature.pair.data.remote.PairDto

fun PairDto.toDomain(pairId: String): PetPair {
    val statusEnum = try {
        PairStatus.valueOf(status)
    } catch (_: IllegalArgumentException) {
        PairStatus.PENDING
    }

    val invite = inviteKey?.let {
        InviteKey(code = it.code, expiresAt = it.expiresAt)
    }

    val request = pendingRequest?.let {
        PendingRequest(guestId = it.guestId, requestedAt = it.requestedAt?.toDate()?.time ?: 0L)
    }

    return PetPair(
        name = name,
        id = pairId,
        userId1 = userId1,
        userId2 = userId2,
        currentPetId = currentPetId,
        status = statusEnum,
        inviteKey = invite,
        pendingRequest = request,
        createdAt = createdAt,
        updatedAt = updatedAt,
        endedAt = endedAt?.toDate()?.time
    )
}
