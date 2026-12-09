package com.bobryanskiy.hvostiki.feature.pair.data.remote

import com.bobryanskiy.hvostiki.core.data.remote.firestoreDocumentFlow
import com.bobryanskiy.hvostiki.core.domain.model.PairStatus
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.data.remote.PairKeys
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirestorePairRemoteDataSource @Inject constructor(
    private val db: FirebaseFirestore,
    private val clock: Clock,
    private val logger: AppLogger
) : PairRemoteDataSource {

    companion object {
        private const val TAG = "FirestoreDS"
    }

    override fun observePair(pairId: String): Flow<PairDto?> =
        firestoreDocumentFlow(
            ref = db.collection(PairKeys.PAIRS).document(pairId),
            logger = logger,
            tag = TAG,
            label = "pair $pairId"
        ) { it.toObject(PairDto::class.java) }

    override fun observePendingRequests(pairId: String): Flow<List<Map<String, Any?>>> =
        firestoreDocumentFlow(
            ref = db.collection(PairKeys.PAIRS).document(pairId),
            logger = logger,
            tag = TAG,
            label = "pending requests $pairId"
        ) { snapshot ->
            val requestData = snapshot.get(PairKeys.PENDING_REQUEST) as? Map<*, *>
            if (requestData?.get(PairKeys.PENDING_REQUEST_GUEST_ID) is String) {
                listOf(requestData.mapKeys { (key, _) -> key.toString() })
            } else {
                emptyList()
            }
        }.map { it ?: emptyList() }

    override suspend fun getPair(pairId: String): PairDto? =
        db.collection(PairKeys.PAIRS).document(pairId).get().await().toObject(PairDto::class.java)

    override suspend fun getPairsByUserId1(uid: String): List<Pair<String, PairDto>> =
        db.collection(PairKeys.PAIRS).whereEqualTo(PairKeys.USER_ID_1, uid).get().await()
            .documents.mapNotNull { doc -> doc.toObject(PairDto::class.java)?.let { doc.id to it } }

    override suspend fun getPairsByUserId2(uid: String): List<Pair<String, PairDto>> =
        db.collection(PairKeys.PAIRS).whereEqualTo(PairKeys.USER_ID_2, uid).get().await()
            .documents.mapNotNull { doc -> doc.toObject(PairDto::class.java)?.let { doc.id to it } }

    override suspend fun getPairsByPendingGuest(uid: String): List<Pair<String, PairDto>> =
        db.collection(PairKeys.PAIRS).whereEqualTo("${PairKeys.PENDING_REQUEST}.${PairKeys.PENDING_REQUEST_GUEST_ID}", uid).get().await()
            .documents.mapNotNull { doc -> doc.toObject(PairDto::class.java)?.let { doc.id to it } }

    override suspend fun upsertPair(pairId: String, dto: PairDto) {
        db.collection(PairKeys.PAIRS).document(pairId).set(dto).await()
    }

    override suspend fun deletePair(pairId: String) {
        db.collection(PairKeys.PAIRS).document(pairId).delete().await()
    }

    override suspend fun findPairByInviteKey(inviteKey: String): Pair<String, PairDto>? {
        val snapshot = db.collection(PairKeys.PAIRS)
            .whereEqualTo("${PairKeys.INVITE_KEY}.${PairKeys.INVITE_KEY_CODE}", inviteKey.uppercase())
            .whereEqualTo(PairKeys.STATUS, PairStatus.PENDING.name)
            .whereGreaterThan("${PairKeys.INVITE_KEY}.${PairKeys.INVITE_KEY_EXPIRES_AT}", clock.currentTimeMillis())
            .limit(1)
            .get()
            .await()

        if (snapshot.isEmpty) return null

        val doc = snapshot.documents.first()
        val dto = doc.toObject(PairDto::class.java) ?: return null

        return doc.id to dto
    }

    override suspend fun requestJoin(pairId: String, guestId: String) {
        db.collection(PairKeys.PAIRS).document(pairId)
            .update(
                PairKeys.PENDING_REQUEST, mapOf(
                    PairKeys.PENDING_REQUEST_GUEST_ID to guestId,
                    PairKeys.PENDING_REQUEST_REQUESTED_AT to FieldValue.serverTimestamp()
                )
            )
            .await()
    }

    override suspend fun acceptJoinRequest(pairId: String, guestId: String) {
        db.runTransaction { transaction ->
            val ref = db.collection(PairKeys.PAIRS).document(pairId)
            transaction.get(ref)

            transaction.update(ref, PairKeys.USER_ID_2, guestId)
            transaction.update(ref, PairKeys.STATUS, PairStatus.ACTIVE.name)
            transaction.update(ref, PairKeys.PENDING_REQUEST, FieldValue.delete())
            transaction.update(ref, PairKeys.INVITE_KEY, FieldValue.delete())
            transaction.update(ref, PairKeys.UPDATED_AT, clock.currentTimeMillis())
        }.await()
    }

    override suspend fun rejectJoinRequest(pairId: String) {
        db.collection(PairKeys.PAIRS).document(pairId)
            .update(PairKeys.PENDING_REQUEST, FieldValue.delete())
            .await()
    }

    override suspend fun leaveSession(pairId: String) {
        db.collection(PairKeys.PAIRS).document(pairId)
            .update(
                PairKeys.USER_ID_2, FieldValue.delete(),
                PairKeys.STATUS, PairStatus.PENDING.name,
                PairKeys.INVITE_KEY, FieldValue.delete(),
                PairKeys.PENDING_REQUEST, FieldValue.delete(),
                PairKeys.UPDATED_AT, clock.currentTimeMillis()
            )
            .await()
    }

    override suspend fun cancelJoinRequest(pairId: String, guestId: String) {
        db.runTransaction { tx ->
            val ref = db.collection(PairKeys.PAIRS).document(pairId)
            val pending = tx.get(ref).get(PairKeys.PENDING_REQUEST) as? Map<*, *>
            if (pending?.get(PairKeys.PENDING_REQUEST_GUEST_ID) == guestId) {
                tx.update(ref, PairKeys.PENDING_REQUEST, FieldValue.delete())
            }
        }.await()
    }

    override suspend fun endSession(pairId: String) {
        db.collection(PairKeys.PAIRS).document(pairId)
            .update(
                PairKeys.STATUS, PairStatus.ENDED.name,
                PairKeys.ENDED_AT, FieldValue.serverTimestamp(),
                PairKeys.INVITE_KEY, FieldValue.delete(),
                PairKeys.PENDING_REQUEST, FieldValue.delete(),
                PairKeys.UPDATED_AT, clock.currentTimeMillis()
            )
            .await()
    }

    override suspend fun kickPartner(pairId: String, code: String, expiresAt: Long) {
        db.collection(PairKeys.PAIRS).document(pairId)
            .update(
                PairKeys.USER_ID_2, FieldValue.delete(),
                PairKeys.STATUS, PairStatus.PENDING.name,
                PairKeys.INVITE_KEY, mapOf(
                    PairKeys.INVITE_KEY_CODE to code,
                    PairKeys.INVITE_KEY_EXPIRES_AT to expiresAt
                ),
                PairKeys.PENDING_REQUEST, FieldValue.delete(),
                PairKeys.UPDATED_AT, clock.currentTimeMillis()
            )
            .await()
    }

    override suspend fun generateInviteKey(pairId: String, code: String, expiresAt: Long) {
        db.collection(PairKeys.PAIRS).document(pairId)
            .update(
                PairKeys.INVITE_KEY, mapOf(
                    PairKeys.INVITE_KEY_CODE to code,
                    PairKeys.INVITE_KEY_EXPIRES_AT to expiresAt
                )
            )
            .await()
    }

    override fun generateDocumentId(collection: String): String =
        db.collection(collection).document().id

    override suspend fun updatePairName(pairId: String, newName: String) {
        db.collection(PairKeys.PAIRS).document(pairId)
            .update(PairKeys.NAME, newName, PairKeys.UPDATED_AT, clock.currentTimeMillis())
            .await()
    }
}
