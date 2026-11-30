package com.bobryanskiy.hvostiki.feature.pair.data.remote

import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.data.remote.PairKeys
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

@Singleton
class FirestorePairRemoteDataSource @Inject constructor(
    private val db: FirebaseFirestore,
    private val clock: Clock,
    private val logger: AppLogger
) : PairRemoteDataSource {

    companion object {
        private const val TAG = "FirestoreDS"
        private const val MAX_RETRY_ATTEMPTS = 10L
        private const val BASE_DELAY_MS = 2_000L
        private const val MAX_DELAY_MS = 30_000L
    }

    override fun observePair(pairId: String): Flow<PairDto?> = callbackFlow {
        logger.d(TAG, "🔗 Attaching pair listener: $pairId")

        val registration = db.collection("pairs").document(pairId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    logger.w(TAG, "⚠️ Pair $pairId snapshot error, closing for retry", error)
                    close(error)
                    return@addSnapshotListener
                }

                if (snapshot == null || !snapshot.exists()) {
                    trySend(null)
                    return@addSnapshotListener
                }
                try {
                    val dto = snapshot.toObject(PairDto::class.java)
                    logger.d(
                        TAG,
                        "📦 Pair update: status=${dto?.status}, userId2=${dto?.userId2}"
                    )
                    trySend(dto)
                } catch (e: Exception) {
                    logger.e(TAG, "Error parsing PairDto", e)
                }
            }

        awaitClose {
            registration.remove()
            logger.d(TAG, "🔌 Removed pair listener: $pairId")
        }
    }.retryWhen { cause, attempt ->
        if (attempt >= MAX_RETRY_ATTEMPTS) {
            logger.e(TAG, "❌ Max retries for pair $pairId", cause)
            return@retryWhen false
        }
        val delayMs = (BASE_DELAY_MS * (attempt + 1)).coerceAtMost(MAX_DELAY_MS)
        logger.w(TAG, "🔄 Retrying pair $pairId (attempt ${attempt + 1})")
        delay(delayMs.milliseconds)
        true
    }

    override suspend fun getPair(pairId: String): PairDto? =
        db.collection("pairs").document(pairId).get().await().toObject(PairDto::class.java)

    override suspend fun getPairsByUserId1(uid: String): List<Pair<String, PairDto>> =
        db.collection("pairs").whereEqualTo("user_id_1", uid).get().await()
            .documents.mapNotNull { doc -> doc.toObject(PairDto::class.java)?.let { doc.id to it } }

    override suspend fun getPairsByUserId2(uid: String): List<Pair<String, PairDto>> =
        db.collection("pairs").whereEqualTo("user_id_2", uid).get().await()
            .documents.mapNotNull { doc -> doc.toObject(PairDto::class.java)?.let { doc.id to it } }

    override suspend fun getPairsByPendingGuest(uid: String): List<Pair<String, PairDto>> =
        db.collection("pairs").whereEqualTo("pending_request.guest_id", uid).get().await()
            .documents.mapNotNull { doc -> doc.toObject(PairDto::class.java)?.let { doc.id to it } }

    override suspend fun upsertPair(pairId: String, dto: PairDto) {
        db.collection("pairs").document(pairId).set(dto).await()
    }

    override suspend fun updatePairStatus(pairId: String, status: String, updatedAt: Long) {
        db.collection("pairs").document(pairId).update(
            mapOf(PairKeys.STATUS to status, PairKeys.UPDATED_AT to updatedAt)
        ).await()
    }

    override suspend fun updatePairUserId2(pairId: String, userId2: String?, updatedAt: Long) {
        db.collection("pairs").document(pairId).update(
            mapOf(PairKeys.USER_ID_2 to userId2, PairKeys.UPDATED_AT to updatedAt)
        ).await()
    }

    override suspend fun deletePair(pairId: String) {
        db.collection("pairs").document(pairId).delete().await()
    }

    override suspend fun findPairByInviteKey(inviteKey: String): Pair<String, PairDto>? {
        val snapshot = db.collection("pairs")
            .whereEqualTo("invite_key.code", inviteKey.uppercase())
            .whereEqualTo("status", "PENDING")
            .whereGreaterThan("invite_key.expires_at", clock.currentTimeMillis())
            .limit(1)
            .get()
            .await()

        if (snapshot.isEmpty) return null

        val doc = snapshot.documents.first()
        val dto = doc.toObject(PairDto::class.java) ?: return null

        return doc.id to dto
    }

    override suspend fun requestJoin(pairId: String, guestId: String) {
        db.collection("pairs").document(pairId)
            .update(
                "pending_request", mapOf(
                    "guest_id" to guestId,
                    "requested_at" to FieldValue.serverTimestamp()
                )
            )
            .await()
    }

    override suspend fun acceptJoinRequest(pairId: String, guestId: String) {
        db.runTransaction { transaction ->
            val ref = db.collection("pairs").document(pairId)
            transaction.get(ref)

            transaction.update(ref, "user_id_2", guestId)
            transaction.update(ref, "status", "ACTIVE")
            transaction.update(ref, "pending_request", FieldValue.delete())
            transaction.update(ref, "invite_key", FieldValue.delete())
            transaction.update(ref, "updated_at", clock.currentTimeMillis())
        }.await()
    }

    override suspend fun rejectJoinRequest(pairId: String, guestId: String) {
        db.collection("pairs").document(pairId)
            .update("pending_request", FieldValue.delete())
            .await()
    }

    override suspend fun leaveSession(pairId: String, userId: String) {
        db.collection("pairs").document(pairId)
            .update(
                "user_id_2", FieldValue.delete(),
                "status", "PENDING",
                "invite_key", FieldValue.delete(),
                "pending_request", FieldValue.delete(),
                "updated_at", clock.currentTimeMillis()
            )
            .await()
    }

    override suspend fun cancelJoinRequest(pairId: String, guestId: String) {
        db.runTransaction { tx ->
            val ref = db.collection("pairs").document(pairId)
            val pending = tx.get(ref).get("pending_request") as? Map<*, *>
            if (pending?.get("guest_id") == guestId) {
                tx.update(ref, "pending_request", FieldValue.delete())
            }
        }.await()
    }

    override suspend fun endSession(pairId: String, callerId: String) {
        db.collection("pairs").document(pairId)
            .update(
                "status", "ENDED",
                "ended_at", FieldValue.serverTimestamp(),
                "invite_key", FieldValue.delete(),
                "pending_request", FieldValue.delete(),
                "updated_at", clock.currentTimeMillis()
            )
            .await()
    }

    override suspend fun kickPartner(pairId: String, callerId: String, code: String, expiresAt: Long) {
        db.collection("pairs").document(pairId)
            .update(
                "user_id_2", FieldValue.delete(),
                "status", "PENDING",
                "invite_key", mapOf(
                    "code" to code,
                    "expires_at" to expiresAt
                ),
                "pending_request", FieldValue.delete(),
                "updated_at", clock.currentTimeMillis()
            )
            .await()
    }

    override suspend fun generateInviteKey(pairId: String, code: String, expiresAt: Long) {
        db.collection("pairs").document(pairId)
            .update(
                "invite_key", mapOf(
                    "code" to code,
                    "expires_at" to expiresAt
                )
            )
            .await()
    }

    override fun observePendingRequests(pairId: String): Flow<List<Map<String, Any?>>> = callbackFlow {
        logger.d(TAG, "🔍 Observing pending requests for pair: $pairId")

        val registration = db.collection("pairs").document(pairId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    logger.w(TAG, "⚠️ Pending requests error", error)
                    trySend(emptyList())
                    return@addSnapshotListener
                }

                if (snapshot == null || !snapshot.exists()) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }

                val requestData = snapshot.get("pending_request") as? Map<*, *>
                val list = if (requestData?.get("guest_id") is String) {
                    listOf(requestData.mapKeys { (key, _) -> key.toString() })
                } else emptyList()

                trySend(list)
            }

        awaitClose {
            registration.remove()
            logger.d(TAG, "🔌 Removed pending requests listener: $pairId")
        }
    }.retryWhen { _, attempt ->
        if (attempt >= MAX_RETRY_ATTEMPTS) return@retryWhen false
        val delayMs = (BASE_DELAY_MS * (attempt + 1)).coerceAtMost(MAX_DELAY_MS)
        logger.w(TAG, "🔄 Retrying pending requests for $pairId")
        delay(delayMs.milliseconds)
        true
    }

    override fun generateDocumentId(collection: String): String =
        db.collection(collection).document().id

    override suspend fun updatePairName(pairId: String, newName: String) {
        db.collection("pairs").document(pairId)
            .update("name", newName, PairKeys.UPDATED_AT, clock.currentTimeMillis())
            .await()
    }
}
