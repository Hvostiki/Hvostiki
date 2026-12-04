package com.bobryanskiy.hvostiki.feature.pair.data.remote

import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.data.remote.PairKeys
import com.google.firebase.Timestamp
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

data class PairDto(
    @get:PropertyName(PairKeys.NAME) @set:PropertyName(PairKeys.NAME)
    var name: String = "",
    @get:PropertyName(PairKeys.USER_ID_1) @set:PropertyName(PairKeys.USER_ID_1)
    var userId1: String = "",
    @get:PropertyName(PairKeys.USER_ID_2) @set:PropertyName(PairKeys.USER_ID_2)
    var userId2: String? = null,
    @get:PropertyName(PairKeys.CURRENT_PET_ID) @set:PropertyName(PairKeys.CURRENT_PET_ID)
    var currentPetId: String = "",
    @get:PropertyName(PairKeys.STATUS) @set:PropertyName(PairKeys.STATUS)
    var status: String = PairStatus.PENDING.name,
    @get:PropertyName(PairKeys.INVITE_KEY) @set:PropertyName(PairKeys.INVITE_KEY)
    var inviteKey: InviteKeyDto? = null,
    @get:PropertyName(PairKeys.PENDING_REQUEST) @set:PropertyName(PairKeys.PENDING_REQUEST)
    var pendingRequest: PendingRequestDto? = null,
    @get:PropertyName(PairKeys.CREATED_AT) @set:PropertyName(PairKeys.CREATED_AT)
    var createdAt: Long = 0L,
    @get:PropertyName(PairKeys.UPDATED_AT) @set:PropertyName(PairKeys.UPDATED_AT)
    var updatedAt: Long = 0L,
    @get:PropertyName(PairKeys.ENDED_AT) @set:PropertyName(PairKeys.ENDED_AT) @ServerTimestamp
    var endedAt: Timestamp? = null
) {
    constructor() : this("", "", null, "", PairStatus.PENDING.name, null, null, 0L, 0L, null)
}

data class InviteKeyDto(
    @get:PropertyName(PairKeys.INVITE_KEY_CODE) @set:PropertyName(PairKeys.INVITE_KEY_CODE)
    var code: String = "",
    @get:PropertyName(PairKeys.INVITE_KEY_EXPIRES_AT) @set:PropertyName(PairKeys.INVITE_KEY_EXPIRES_AT)
    var expiresAt: Long = 0L
) {
    constructor() : this("", 0L)
}

data class PendingRequestDto(
    @get:PropertyName(PairKeys.PENDING_REQUEST_GUEST_ID) @set:PropertyName(PairKeys.PENDING_REQUEST_GUEST_ID)
    var guestId: String = "",
    @get:PropertyName(PairKeys.PENDING_REQUEST_REQUESTED_AT) @set:PropertyName(PairKeys.PENDING_REQUEST_REQUESTED_AT) @ServerTimestamp
    var requestedAt: Timestamp? = null
) {
    constructor() : this("", null)
}
