package com.bobryanskiy.hvostiki.feature.pet.data.remote

import kotlinx.coroutines.flow.Flow

/**
 * Контракт для работы с Firestore.
 * Реализация: FirestorePetRemoteDataSource.
 */
interface PetRemoteDataSource {

    fun observePet(petId: String): Flow<PetDto?>

    suspend fun getPet(petId: String): PetDto?
    suspend fun getPetCached(petId: String): PetDto?
    suspend fun upsertPet(petId: String, dto: PetDto)
    suspend fun deletePet(petId: String)

    suspend fun updatePetStats(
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
    )
    suspend fun updatePetLifeState(
        petId: String,
        status: String,
        deathCause: String?,
        diedAt: Long?,
        updatedAt: Long
    )
    suspend fun updatePetStatsAndLifeState(petId: String, stats: StatsDto, lifeState: LifeStateDto)
    suspend fun updatePetPairId(petId: String, pairId: String?, updatedAt: Long)
    suspend fun updatePetName(petId: String, name: String, updatedAt: Long)

    suspend fun getPetsByOwner(ownerId: String): List<Pair<String, PetDto>>
}
