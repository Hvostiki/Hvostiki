package com.bobryanskiy.hvostiki.feature.auth.data

import com.bobryanskiy.hvostiki.core.domain.error.UserError
import com.bobryanskiy.hvostiki.core.domain.result.DomainResult
import com.bobryanskiy.hvostiki.core.domain.result.UserResult
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val auth: FirebaseAuth,
    private val userRepository: UserRepository,
    private val logger: AppLogger
) : AuthRepository {

    companion object {
        private const val TAG = "AuthRepository"
    }

    override fun getCurrentUserId(): String? = auth.currentUser?.uid
    override fun getCurrentUserEmail(): String? = auth.currentUser?.email
    override fun isLoggedIn(): Boolean = auth.currentUser != null

    override suspend fun signIn(email: String, password: String): UserResult<Unit> = try {
        val cleanEmail = email.trim().lowercase()
        auth.signInWithEmailAndPassword(cleanEmail, password).await()
        logger.d(TAG, "✅ User signed in: $email")
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.e(TAG, "Sign in failed", e)
        DomainResult.Failure(UserError.LoginError)
    }

    override suspend fun signUp(email: String, password: String): UserResult<Unit> = try {
        val cleanEmail = email.trim().lowercase()
        val result = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
        val uid = result.user?.uid ?: throw IllegalStateException("User created but uid is null")

        val createResult = userRepository.createUser(uid)
        if (createResult is DomainResult.Failure) {
            logger.e(TAG, "User doc creation failed for $uid: ${createResult.error}")
            return DomainResult.Failure(createResult.error)
        }

        logger.d(TAG, "✅ User signed up: $uid")
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (_: FirebaseAuthUserCollisionException) {
        logger.w(TAG, "Sign up failed: email already exists")
        DomainResult.Failure(UserError.EmailAlreadyExists)
    } catch (_: FirebaseAuthWeakPasswordException) {
        logger.w(TAG, "Sign up failed: weak password")
        DomainResult.Failure(UserError.WeakPassword)
    } catch (e: Exception) {
        logger.e(TAG, "Sign up failed", e)
        DomainResult.Failure(UserError.Unknown)
    }

    override suspend fun signOut(): UserResult<Unit> = try {
        auth.signOut()
        logger.d(TAG, "✅ User signed out")
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.e(TAG, "Sign out failed", e)
        DomainResult.Failure(UserError.Unknown)
    }

    override suspend fun reauthenticate(password: String): UserResult<Unit> = try {
        val user = auth.currentUser ?: return DomainResult.Failure(UserError.NotAuthenticated)
        val email = user.email ?: return DomainResult.Failure(UserError.NotAuthenticated)
        user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.e(TAG, "Reauth failed", e)
        DomainResult.Failure(UserError.LoginError)
    }

    override suspend fun deleteAccount(): UserResult<Unit> = try {
        val user = auth.currentUser ?: return DomainResult.Failure(UserError.NotAuthenticated)
        user.delete().await()
        DomainResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.e("AuthRepository", "Account delete failed", e)
        DomainResult.Failure(UserError.Unknown)
    }
}
