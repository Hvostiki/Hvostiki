package com.bobryanskiy.hvostiki.feature.auth.domain

import com.bobryanskiy.hvostiki.core.domain.result.UserResult

interface AuthRepository {
    fun getCurrentUserId(): String?
    fun getCurrentUserEmail(): String?
    fun isLoggedIn(): Boolean

    suspend fun signIn(email: String, password: String): UserResult<Unit>
    suspend fun signUp(email: String, password: String): UserResult<Unit>
    suspend fun signOut(): UserResult<Unit>
    suspend fun reauthenticate(password: String): UserResult<Unit>
    suspend fun deleteAccount(): UserResult<Unit>
}
