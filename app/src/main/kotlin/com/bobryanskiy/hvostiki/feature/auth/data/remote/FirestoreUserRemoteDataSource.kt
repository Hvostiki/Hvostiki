package com.bobryanskiy.hvostiki.feature.auth.data.remote

import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.data.remote.UserKeys
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirestoreUserRemoteDataSource @Inject constructor(
    private val db: FirebaseFirestore,
    private val logger: AppLogger
) : UserRemoteDataSource {

    companion object {
        private const val TAG = "FirestoreUserDS"
    }

    override fun observeUser(uid: String): Flow<UserDto?> =
        db.collection(UserKeys.USERS).document(uid).snapshots()
            .map { it.toObject(UserDto::class.java) }

    override suspend fun getUser(uid: String): UserDto? =
        db.collection(UserKeys.USERS).document(uid).get().await().toObject(UserDto::class.java)

    override suspend fun userExists(uid: String): Boolean =
        db.collection(UserKeys.USERS).document(uid).get().await().exists()

    override suspend fun createUser(uid: String, dto: UserDto) {
        db.collection(UserKeys.USERS).document(uid).set(dto).await()
        logger.d(TAG, "✅ User doc created: $uid")
    }

    override suspend fun updateSession(uid: String, petId: String?, pairId: String?) {
        db.collection(UserKeys.USERS).document(uid).update(
            mapOf(
                UserKeys.ACTIVE_PET_ID to (petId ?: FieldValue.delete()),
                UserKeys.ACTIVE_PAIR_ID to (pairId ?: FieldValue.delete())
            )
        ).await()
    }

    override suspend fun updateActivePet(uid: String, petId: String?) {
        db.collection(UserKeys.USERS).document(uid)
            .update(mapOf(UserKeys.ACTIVE_PET_ID to (petId ?: FieldValue.delete())))
            .await()
    }

    override suspend fun updateNickname(uid: String, nickname: String) {
        db.collection(UserKeys.USERS).document(uid).update(mapOf(UserKeys.NICKNAME to nickname)).await()
    }

    override suspend fun getNickname(uid: String): String? =
        db.collection(UserKeys.USERS).document(uid).get().await().getString(UserKeys.NICKNAME)

    override suspend fun deleteUser(uid: String) {
        db.collection(UserKeys.USERS).document(uid).delete().await()
    }
}
