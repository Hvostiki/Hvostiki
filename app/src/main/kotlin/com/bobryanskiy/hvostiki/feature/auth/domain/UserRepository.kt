package com.bobryanskiy.hvostiki.feature.auth.domain

import com.bobryanskiy.hvostiki.core.domain.model.User
import com.bobryanskiy.hvostiki.core.domain.result.UserResult
import kotlinx.coroutines.flow.Flow

interface UserRepository {
    fun observeCurrentUser(): Flow<User?>
    fun getCurrentUserId(): String?
    suspend fun getUser(uid: String): UserResult<User?>
    fun observeUser(uid: String): Flow<User?>
    suspend fun createUser(uid: String): UserResult<Unit>
    suspend fun updateUserSession(uid: String, petId: String?, pairId: String?): UserResult<Unit>
    suspend fun updateActivePet(uid: String, petId: String?): UserResult<Unit>
    suspend fun updateNickname(uid: String, nickname: String): UserResult<Unit>
    suspend fun getUserNickname(uid: String): UserResult<String?>
    suspend fun deleteProfile(uid: String): UserResult<Unit>
}
