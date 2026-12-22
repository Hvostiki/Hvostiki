package com.bobryanskiy.hvostiki.feature.pet.data.remote

import com.bobryanskiy.hvostiki.core.data.remote.firestoreDocumentFlow
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.data.remote.PetKeys
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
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
    }

    override fun observePet(petId: String): Flow<PetDto?> =
        firestoreDocumentFlow(
            ref = db.collection(PetKeys.PETS).document(petId),
            logger = logger,
            tag = TAG,
            label = "pet $petId"
        ) { it.toObject(PetDto::class.java) }

    override suspend fun getPet(petId: String): PetDto? =
        db.collection(PetKeys.PETS).document(petId).get(Source.SERVER).await().toObject(PetDto::class.java)

    override suspend fun getPetCached(petId: String): PetDto? =
        db.collection(PetKeys.PETS).document(petId).get(Source.CACHE).await().toObject(PetDto::class.java)

    override suspend fun upsertPet(petId: String, dto: PetDto) {
        val s = dto.stats ?: StatsDto()
        val stats = mapOf(
            PetKeys.STATS_HUNGER to s.hunger,
            PetKeys.STATS_ENERGY to s.energy,
            PetKeys.STATS_CLEANLINESS to s.cleanliness,
            PetKeys.STATS_HAPPINESS to s.happiness,
            PetKeys.STATS_UPDATED_AT to s.updatedAt,
            PetKeys.STATS_HUNGER_ANCHOR to s.hungerAnchor,
            PetKeys.STATS_ENERGY_ANCHOR to s.energyAnchor,
            PetKeys.STATS_CLEANLINESS_ANCHOR to s.cleanlinessAnchor,
            PetKeys.STATS_HAPPINESS_ANCHOR to s.happinessAnchor,
            PetKeys.STATS_VERSION to FieldValue.serverTimestamp()
        )
        db.collection(PetKeys.PETS).document(petId).set(
            mapOf(
                PetKeys.PROFILE to dto.profile,
                PetKeys.STATS to stats,
                PetKeys.LIFE_STATE to dto.lifeState
            )
        ).await()
    }

    override suspend fun updatePetStats(
        petId: String,
        hunger: Int,
        energy: Int,
        cleanliness: Int,
        happiness: Int,
        hungerAnchor: Long,
        energyAnchor: Long,
        cleanlinessAnchor: Long,
        happinessAnchor: Long,
        updatedAt: Long
    ) {
        db.collection(PetKeys.PETS).document(petId)
            .update(
                PetKeys.STATS, mapOf(
                    PetKeys.STATS_HUNGER to hunger,
                    PetKeys.STATS_ENERGY to energy,
                    PetKeys.STATS_CLEANLINESS to cleanliness,
                    PetKeys.STATS_HAPPINESS to happiness,
                    PetKeys.STATS_HUNGER_ANCHOR to hungerAnchor,
                    PetKeys.STATS_ENERGY_ANCHOR to energyAnchor,
                    PetKeys.STATS_CLEANLINESS_ANCHOR to cleanlinessAnchor,
                    PetKeys.STATS_HAPPINESS_ANCHOR to happinessAnchor,
                    PetKeys.STATS_UPDATED_AT to updatedAt,
                    PetKeys.STATS_VERSION to FieldValue.serverTimestamp()
            )
        ).await()
    }

    override suspend fun updatePetLifeState(
        petId: String,
        status: String,
        deathCause: String?,
        diedAt: Long?,
        updatedAt: Long
    ) {
        db.collection(PetKeys.PETS).document(petId).update(
            mapOf(
                "${PetKeys.LIFE_STATE}.${PetKeys.LIFE_STATE_STATUS}" to status,
                "${PetKeys.LIFE_STATE}.${PetKeys.LIFE_STATE_DEATH_CAUSE}" to deathCause,
                "${PetKeys.LIFE_STATE}.${PetKeys.LIFE_STATE_DIED_AT}" to diedAt,
                "${PetKeys.STATS}.${PetKeys.STATS_UPDATED_AT}" to updatedAt,
                "${PetKeys.STATS}.${PetKeys.STATS_VERSION}" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    override suspend fun updatePetStatsAndLifeState(petId: String, stats: StatsDto, lifeState: LifeStateDto) {
        db.collection(PetKeys.PETS).document(petId).update(
            mapOf(
                PetKeys.STATS to mapOf(
                    PetKeys.STATS_HUNGER to stats.hunger,
                    PetKeys.STATS_ENERGY to stats.energy,
                    PetKeys.STATS_CLEANLINESS to stats.cleanliness,
                    PetKeys.STATS_HAPPINESS to stats.happiness,
                    PetKeys.STATS_HUNGER_ANCHOR to stats.hungerAnchor,
                    PetKeys.STATS_ENERGY_ANCHOR to stats.energyAnchor,
                    PetKeys.STATS_CLEANLINESS_ANCHOR to stats.cleanlinessAnchor,
                    PetKeys.STATS_HAPPINESS_ANCHOR to stats.happinessAnchor,
                    PetKeys.STATS_UPDATED_AT to stats.updatedAt,
                    PetKeys.STATS_VERSION to FieldValue.serverTimestamp()
                ),
                "${PetKeys.LIFE_STATE}.${PetKeys.LIFE_STATE_STATUS}" to lifeState.lifeStatus,
                "${PetKeys.LIFE_STATE}.${PetKeys.LIFE_STATE_DEATH_CAUSE}" to lifeState.deathCause,
                "${PetKeys.LIFE_STATE}.${PetKeys.LIFE_STATE_DIED_AT}" to lifeState.diedAt
            )
        ).await()
    }

    override suspend fun updatePetPairId(petId: String, pairId: String?, updatedAt: Long) {
        db.collection(PetKeys.PETS).document(petId).update(
            mapOf(
                "${PetKeys.PROFILE}.${PetKeys.PROFILE_CURRENT_PAIR_ID}" to pairId,
                "${PetKeys.STATS}.${PetKeys.STATS_UPDATED_AT}" to updatedAt,
                "${PetKeys.STATS}.${PetKeys.STATS_VERSION}" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    override suspend fun updatePetName(petId: String, name: String, updatedAt: Long) {
        db.collection(PetKeys.PETS).document(petId).update(
            mapOf(
                "${PetKeys.PROFILE}.${PetKeys.PROFILE_NAME}" to name,
                "${PetKeys.STATS}.${PetKeys.STATS_UPDATED_AT}" to updatedAt,
                "${PetKeys.STATS}.${PetKeys.STATS_VERSION}" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    override suspend fun deletePet(petId: String) {
        db.collection(PetKeys.PETS).document(petId).delete().await()
    }

    override suspend fun getPetsByOwner(ownerId: String): List<Pair<String, PetDto>> {
        val snapshot = db.collection(PetKeys.PETS)
            .whereEqualTo("${PetKeys.PROFILE}.${PetKeys.PROFILE_OWNER_USER_ID}", ownerId)
            .get()
            .await()
        return snapshot.documents.mapNotNull { doc ->
            doc.toObject(PetDto::class.java)?.let { doc.id to it }
        }
    }
}
