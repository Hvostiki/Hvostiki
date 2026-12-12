package com.bobryanskiy.hvostiki.feature.pet.data.mapper

import com.bobryanskiy.hvostiki.core.domain.model.DeathCause
import com.bobryanskiy.hvostiki.core.domain.model.Pet
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeState
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.PetProfile
import com.bobryanskiy.hvostiki.core.domain.model.PetStats
import com.bobryanskiy.hvostiki.core.domain.model.SyncStatus
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetEntity
import com.bobryanskiy.hvostiki.feature.pet.data.remote.LifeStateDto
import com.bobryanskiy.hvostiki.feature.pet.data.remote.PetDto
import com.bobryanskiy.hvostiki.feature.pet.data.remote.ProfileDto
import com.bobryanskiy.hvostiki.feature.pet.data.remote.StatsDto

private const val MILLIS_PER_SECOND = 1000L
private const val NANOS_PER_MILLI = 1_000_000L

/**
 * Firestore → Room.
 *
 * DTO — антикоррозийный слой: строки из облака превращаются
 * в enum ЗДЕСЬ, с безопасным фолбэком (старый клиент не должен
 * крашиться на новых статусах из облака).
 */
fun PetDto.toEntity(petId: String): PetEntity {
    val p = profile ?: ProfileDto()
    val s = stats ?: StatsDto()
    val l = lifeState ?: LifeStateDto()
    return PetEntity(
        id = petId,
        name = p.name,
        ownerUserId = p.ownerUserId,
        currentPairId = p.currentPairId,
        createdAt = p.createdAt,
        lifeStatus = l.lifeStatus.toLifeStatus(),
        deathCause = l.deathCause?.toDeathCause(),
        abandonedAt = p.abandonedAt,
        hunger = s.hunger,
        energy = s.energy,
        cleanliness = s.cleanliness,
        happiness = s.happiness,
        updatedAt = s.updatedAt,
        hungerAnchor = s.hungerAnchor ?: s.updatedAt,
        energyAnchor = s.energyAnchor ?: s.updatedAt,
        cleanlinessAnchor = s.cleanlinessAnchor ?: s.updatedAt,
        happinessAnchor = s.happinessAnchor ?: s.updatedAt,
        diedAt = l.diedAt,
        syncStatus = SyncStatus.SYNCED,
        remoteConfirmed = true,
        versionMs = s.version?.let { it.seconds * MILLIS_PER_SECOND + it.nanoseconds / NANOS_PER_MILLI } ?: 0L
    )
}

/**
 * Room → Domain.
 * Чистый маппинг: entity уже хранит enum.
 */
fun PetEntity.toDomain(): Pet = Pet(
    id = id,
    profile = PetProfile(
        name = name,
        ownerUserId = ownerUserId,
        currentPairId = currentPairId,
        createdAt = createdAt,
        abandonedAt = abandonedAt
    ),
    stats = PetStats(
        hunger = hunger,
        energy = energy,
        cleanliness = cleanliness,
        happiness = happiness,
        updatedAt = updatedAt,
        hungerAnchor = hungerAnchor,
        energyAnchor = energyAnchor,
        cleanlinessAnchor = cleanlinessAnchor,
        happinessAnchor = happinessAnchor
    ),
    lifeState = PetLifeState(
        status = lifeStatus,
        deathCause = deathCause,
        diedAt= diedAt
    )
)

/**
 * Room → Firestore. enum → name.
 */
fun PetEntity.toDto(): PetDto = PetDto(
    profile = ProfileDto(
        name = name,
        ownerUserId = ownerUserId,
        currentPairId = currentPairId,
        createdAt = createdAt,
        abandonedAt = abandonedAt
    ),
    stats = StatsDto(
        hunger = hunger,
        energy = energy,
        cleanliness = cleanliness,
        happiness = happiness,
        updatedAt = updatedAt,
        hungerAnchor = hungerAnchor,
        energyAnchor = energyAnchor,
        cleanlinessAnchor = cleanlinessAnchor,
        happinessAnchor = happinessAnchor
    ),
    lifeState = LifeStateDto(
        lifeStatus = lifeStatus.name,
        deathCause = deathCause?.name,
        diedAt = diedAt
    )
)

/**
 * Domain → Room.
 */
fun Pet.toEntity(): PetEntity = PetEntity(
    id = id,
    name = profile.name,
    ownerUserId = profile.ownerUserId,
    currentPairId = profile.currentPairId,
    createdAt = profile.createdAt,
    lifeStatus = lifeState.status,
    deathCause = lifeState.deathCause,
    abandonedAt = profile.abandonedAt,
    hunger = stats.hunger,
    energy = stats.energy,
    cleanliness = stats.cleanliness,
    happiness = stats.happiness,
    updatedAt = stats.updatedAt,
    hungerAnchor = stats.hungerAnchor,
    energyAnchor = stats.energyAnchor,
    cleanlinessAnchor = stats.cleanlinessAnchor,
    happinessAnchor = stats.happinessAnchor,
    diedAt = lifeState.diedAt,
    syncStatus = SyncStatus.SYNCED
)

private fun String.toLifeStatus(): PetLifeStatus =
    PetLifeStatus.entries.firstOrNull { it.name == this } ?: PetLifeStatus.DEAD

private fun String.toDeathCause(): DeathCause? =
    DeathCause.entries.firstOrNull { it.name == this }
