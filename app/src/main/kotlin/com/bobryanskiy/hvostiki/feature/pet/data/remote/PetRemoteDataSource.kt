package com.bobryanskiy.hvostiki.feature.pet.data.remote

import kotlinx.coroutines.flow.Flow

interface PetRemoteDataSource {
    fun observePet(petId: String): Flow<PetDto?>
    suspend fun getPet(petId: String): PetDto?
    suspend fun upsertPet(petId: String, dto: PetDto)
    suspend fun updatePetStats(petId: String, hunger: Int, energy: Int, cleanliness: Int, happiness: Int, updatedAt: Long)
    suspend fun updatePetLifeState(petId: String, status: String, deathCause: String?, updatedAt: Long)
    suspend fun updatePetPairId(petId: String, pairId: String?, updatedAt: Long)
    suspend fun updatePetName(petId: String, name: String, updatedAt: Long)
    suspend fun deletePet(petId: String)
    suspend fun getPetsByOwner(ownerId: String): List<Pair<String, PetDto>>
    suspend fun batchMigrateOwnerUserId(oldOwnerId: String?, newOwnerId: String)
}