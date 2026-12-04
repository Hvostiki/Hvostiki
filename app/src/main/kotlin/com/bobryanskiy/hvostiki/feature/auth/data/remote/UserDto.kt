package com.bobryanskiy.hvostiki.feature.auth.data.remote

import com.bobryanskiy.hvostiki.data.remote.UserKeys
import com.google.firebase.firestore.PropertyName

data class UserDto(
    @get:PropertyName(UserKeys.UID) @set:PropertyName(UserKeys.UID)
    var uid: String = "",
    @get:PropertyName(UserKeys.NICKNAME) @set:PropertyName(UserKeys.NICKNAME)
    var nickname: String? = null,
    @get:PropertyName(UserKeys.ACTIVE_PET_ID) @set:PropertyName(UserKeys.ACTIVE_PET_ID)
    var activePetId: String? = null,
    @get:PropertyName(UserKeys.ACTIVE_PAIR_ID) @set:PropertyName(UserKeys.ACTIVE_PAIR_ID)
    var activePairId: String? = null,
    @get:PropertyName(UserKeys.CREATED_AT) @set:PropertyName(UserKeys.CREATED_AT)
    var createdAt: Long = 0L
) {
    constructor() : this("", null, null, null, 0L)
}
