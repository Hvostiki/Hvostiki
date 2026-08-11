package com.bobryanskiy.hvostiki.feature.pet.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bobryanskiy.hvostiki.core.domain.model.DeathCause
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.SyncStatus

@Entity(
    tableName = "pets",
    indices = [
        Index("owner_user_id"),
        Index("current_pair_id"),
        Index("sync_status"),
        Index("updated_at")
    ]
)
data class PetEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "owner_user_id") val ownerUserId: String?,
    @ColumnInfo(name = "current_pair_id") val currentPairId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "abandoned_at") val abandonedAt: Long?,

    @ColumnInfo(name = "life_status") val lifeStatus: PetLifeStatus,
    @ColumnInfo(name = "death_cause") val deathCause: DeathCause?,

    @ColumnInfo(name = "hunger") val hunger: Int,
    @ColumnInfo(name = "energy") val energy: Int,
    @ColumnInfo(name = "cleanliness") val cleanliness: Int,
    @ColumnInfo(name = "happiness") val happiness: Int,

    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.SYNCED
)
