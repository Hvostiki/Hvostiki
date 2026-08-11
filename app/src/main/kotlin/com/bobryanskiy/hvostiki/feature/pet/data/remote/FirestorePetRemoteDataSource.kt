package com.bobryanskiy.hvostiki.feature.pet.data.remote

import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.data.remote.PetKeys
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirestorePetRemoteDataSource @Inject constructor(
    private val db: FirebaseFirestore,
    private val logger: AppLogger
) : PetRemoteDataSource {

    companion object {
        private const val TAG = "FirestoreDS"
        private const val MAX_RETRY_ATTEMPTS = 10L
        private const val BASE_DELAY_MS = 2_000L
        private const val MAX_DELAY_MS = 30_000L
    }

    override fun observePet(petId: String): Flow<PetDto?> = callbackFlow {
        logger.d(TAG, "🔗 Attaching Firestore listener for pet: $petId")

        val registration = db.collection("pets").document(petId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    logger.w(TAG, "⚠️ Snapshot error for $petId", error)
                    close(error)
                    return@addSnapshotListener
                }

                val dto = if (snapshot?.exists() == true) {
                    try {
                        snapshot.toObject(PetDto::class.java)
                    } catch (e: Exception) {
                        logger.e(TAG, "Failed to parse PetDto for $petId", e)
                        null
                    }
                } else {
                    null
                }

                val result = trySend(dto)
                if (result.isFailure) {
                    logger.w(TAG, "trySend failed for $petId: ${result.exceptionOrNull()?.message}")
                }
            }

        awaitClose {
            registration.remove()
            logger.d(TAG, "🔌 Removed Firestore listener for pet: $petId")
        }
    }

    override suspend fun getPet(petId: String): PetDto? =
        db.collection("pets").document(petId).get().await().toObject(PetDto::class.java)

    override suspend fun upsertPet(petId: String, dto: PetDto) {
        db.collection("pets").document(petId).set(dto).await()
    }

    override suspend fun updatePetStats(
        petId: String,
        hunger: Int,
        energy: Int,
        cleanliness: Int,
        happiness: Int,
        updatedAt: Long
    ) {
        db.collection("pets").document(petId).update(
            mapOf(
                PetKeys.STATS_HUNGER to hunger,
                PetKeys.STATS_ENERGY to energy,
                PetKeys.STATS_CLEANLINESS to cleanliness,
                PetKeys.STATS_HAPPINESS to happiness,
                PetKeys.STATS_UPDATED_AT to updatedAt
            )
        ).await()
    }

    override suspend fun updatePetLifeState(
        petId: String,
        status: String,
        deathCause: String?,
        updatedAt: Long
    ) {
        db.collection("pets").document(petId).update(
            mapOf(
                PetKeys.LIFE_STATUS to status,
                PetKeys.LIFE_DEATH_STATUS to deathCause,
                PetKeys.STATS_UPDATED_AT to updatedAt
            )
        ).await()
    }

    override suspend fun updatePetPairId(petId: String, pairId: String?, updatedAt: Long) {
        db.collection("pets").document(petId).update(
            mapOf(
                PetKeys.PROFILE_CURRENT_PAIR_ID to pairId,
                PetKeys.STATS_UPDATED_AT to updatedAt
            )
        ).await()
    }

    override suspend fun updatePetName(petId: String, name: String, updatedAt: Long) {
        db.collection("pets").document(petId).update(
            mapOf(
                PetKeys.PROFILE_NAME to name,
                PetKeys.STATS_UPDATED_AT to updatedAt
            )
        ).await()
    }

    override suspend fun deletePet(petId: String) {
        db.collection("pets").document(petId).delete().await()
    }

    override suspend fun getPetsByOwner(ownerId: String): List<Pair<String, PetDto>> {
        val snapshot = db.collection("pets")
            .whereEqualTo(PetKeys.PROFILE_OWNER_USER_ID, ownerId)
            .get()
            .await()
        return snapshot.documents.mapNotNull { doc ->
            doc.toObject(PetDto::class.java)?.let { doc.id to it }
        }
    }

    override suspend fun batchMigrateOwnerUserId(oldOwnerId: String?, newOwnerId: String) {
        val batch = db.batch()
        val query = if (oldOwnerId == null) {
            db.collection("pets").whereEqualTo(PetKeys.PROFILE_OWNER_USER_ID, "")
        } else {
            db.collection("pets").whereEqualTo(PetKeys.PROFILE_OWNER_USER_ID, oldOwnerId)
        }

        query.get().await().documents.forEach { doc ->
            batch.update(doc.reference, PetKeys.PROFILE_OWNER_USER_ID, newOwnerId)
            batch.update(doc.reference, PetKeys.STATS_UPDATED_AT, System.currentTimeMillis())
        }
        batch.commit().await()
    }
}