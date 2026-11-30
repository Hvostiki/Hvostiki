package com.bobryanskiy.hvostiki.core.domain.model

data class User(
    val uid: String,
    val nickname: String?,
    val activePetId: String?,
    val activePairId: String?,
    val createdAt: Long
)
