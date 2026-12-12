package com.bobryanskiy.hvostiki.feature.pet.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bobryanskiy.hvostiki.core.domain.model.DeathCause
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.SyncStatus

@Entity(
    tableName = PetColumns.PETS,
    indices = [
        Index(PetColumns.OWNER_USER_ID),
        Index(PetColumns.CURRENT_PAIR_ID),
        Index(PetColumns.SYNC_STATUS),
        Index(PetColumns.UPDATED_AT)
    ]
)
data class PetEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = PetColumns.NAME) val name: String,
    @ColumnInfo(name = PetColumns.OWNER_USER_ID) val ownerUserId: String?,
    @ColumnInfo(name = PetColumns.CURRENT_PAIR_ID) val currentPairId: String?,
    @ColumnInfo(name = PetColumns.CREATED_AT) val createdAt: Long,
    @ColumnInfo(name = PetColumns.ABANDONED_AT) val abandonedAt: Long?,

    @ColumnInfo(name = PetColumns.LIFE_STATUS) val lifeStatus: PetLifeStatus,
    @ColumnInfo(name = PetColumns.DEATH_CAUSE) val deathCause: DeathCause?,

    @ColumnInfo(name = PetColumns.HUNGER) val hunger: Int,
    @ColumnInfo(name = PetColumns.ENERGY) val energy: Int,
    @ColumnInfo(name = PetColumns.CLEANLINESS) val cleanliness: Int,
    @ColumnInfo(name = PetColumns.HAPPINESS) val happiness: Int,

    @ColumnInfo(name = PetColumns.UPDATED_AT) val updatedAt: Long,
    @ColumnInfo(name = PetColumns.HUNGER_ANCHOR) val hungerAnchor: Long,
    @ColumnInfo(name = PetColumns.ENERGY_ANCHOR) val energyAnchor: Long,
    @ColumnInfo(name = PetColumns.CLEANLINESS_ANCHOR) val cleanlinessAnchor: Long,
    @ColumnInfo(name = PetColumns.HAPPINESS_ANCHOR) val happinessAnchor: Long,
    @ColumnInfo(name = PetColumns.DIED_AT) val diedAt: Long?,
    @ColumnInfo(name = PetColumns.SYNC_STATUS) val syncStatus: SyncStatus = SyncStatus.SYNCED,
    @ColumnInfo(name = PetColumns.REMOTE_CONFIRMED) val remoteConfirmed: Boolean = false,
    @ColumnInfo(name = PetColumns.VERSION_MS) val versionMs: Long = 0L
)
