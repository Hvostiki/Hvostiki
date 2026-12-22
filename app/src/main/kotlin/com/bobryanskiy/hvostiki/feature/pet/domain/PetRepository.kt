package com.bobryanskiy.hvostiki.feature.pet.domain

import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeState
import com.bobryanskiy.hvostiki.core.domain.model.PetStats
import com.bobryanskiy.hvostiki.core.domain.result.PetResult
import com.bobryanskiy.hvostiki.core.domain.result.SyncResult
import kotlinx.coroutines.flow.Flow

interface PetRepository {
    fun observePet(petId: String): Flow<Pet?>

    suspend fun getPetById(petId: String): PetResult<Pet?>
    suspend fun getAllPetsByOwner(ownerId: String): PetResult<List<Pet>>
    suspend fun getAllActivePets(): PetResult<List<Pet>>

    suspend fun createPet(pet: Pet): PetResult<String>
    suspend fun savePet(pet: Pet): PetResult<Unit>
    suspend fun updateStats(petId: String,hunger: Int, energy: Int, cleanliness: Int, happiness: Int,
                            hungerAnchor: Long,
                            energyAnchor: Long,
                            cleanlinessAnchor: Long,
                            happinessAnchor: Long): PetResult<Unit>
    suspend fun updateCriticalState(petId: String, state: PetLifeState): PetResult<Unit>
    suspend fun settleDecay(petId: String, stats: PetStats, state: PetLifeState): PetResult<Unit>
    suspend fun updatePairId(petId: String, pairId: String?): PetResult<Unit>
    suspend fun updatePetName(petId: String, name: String): PetResult<Unit>
    suspend fun deletePet(petId: String): PetResult<Unit>
    suspend fun deletePetLocal(petId: String): PetResult<Unit>
    suspend fun clearLocalPets(): PetResult<Unit>
    suspend fun petExistsRemotely(petId: String): PetResult<Boolean>

    suspend fun syncPetsForOwner(ownerId: String): PetResult<List<Pet>>
    suspend fun syncPetById(petId: String): PetResult<Pet>
    suspend fun syncAllPending(): SyncResult<Int>
}
