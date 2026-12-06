package com.bobryanskiy.hvostiki.feature.auth.data.remote

import kotlinx.coroutines.flow.Flow

interface UserRemoteDataSource {
    fun observeUser(uid: String): Flow<UserDto?>
    suspend fun getUser(uid: String): UserDto?
    suspend fun userExists(uid: String): Boolean
    suspend fun createUser(uid: String, dto: UserDto)
    suspend fun updateSession(uid: String, petId: String?, pairId: String?)
    suspend fun updateActivePet(uid: String, petId: String?)
    suspend fun updateNickname(uid: String, nickname: String)
    suspend fun getNickname(uid: String): String?
    suspend fun deleteUser(uid: String)
}
