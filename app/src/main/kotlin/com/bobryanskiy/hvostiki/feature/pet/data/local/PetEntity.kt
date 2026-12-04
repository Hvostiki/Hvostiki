package com.bobryanskiy.hvostiki.feature.pet.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bobryanskiy.hvostiki.core.domain.model.DeathCause
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.SyncStatus
import com.bobryanskiy.hvostiki.data.remote.PetKeys

@Entity(
    tableName = PetKeys.PETS,
    indices = [
        Index(PetKeys.PROFILE_OWNER_USER_ID),
        Index(PetKeys.PROFILE_CURRENT_PAIR_ID),
        Index(PetKeys.SYNC_STATUS),
        Index(PetKeys.STATS_UPDATED_AT)
    ]
)
data class PetEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = PetKeys.PROFILE_NAME) val name: String,
    @ColumnInfo(name = PetKeys.PROFILE_OWNER_USER_ID) val ownerUserId: String?,
    @ColumnInfo(name = PetKeys.PROFILE_CURRENT_PAIR_ID) val currentPairId: String?,
    @ColumnInfo(name = PetKeys.PROFILE_CREATED_AT) val createdAt: Long,
    @ColumnInfo(name = PetKeys.PROFILE_ABANDONED_AT) val abandonedAt: Long?,

    @ColumnInfo(name = PetKeys.LIFE_STATUS) val lifeStatus: PetLifeStatus,
    @ColumnInfo(name = PetKeys.LIFE_DEATH_CAUSE) val deathCause: DeathCause?,

    @ColumnInfo(name = PetKeys.STATS_HUNGER) val hunger: Int,
    @ColumnInfo(name = PetKeys.STATS_ENERGY) val energy: Int,
    @ColumnInfo(name = PetKeys.STATS_CLEANLINESS) val cleanliness: Int,
    @ColumnInfo(name = PetKeys.STATS_HAPPINESS) val happiness: Int,

    @ColumnInfo(name = PetKeys.STATS_UPDATED_AT) val updatedAt: Long,
    @ColumnInfo(name = PetKeys.SYNC_STATUS) val syncStatus: SyncStatus = SyncStatus.SYNCED
)
