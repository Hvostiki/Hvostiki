package com.bobryanskiy.hvostiki.data.database

import androidx.room.TypeConverter
import com.bobryanskiy.hvostiki.core.domain.model.DeathCause
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.model.SyncStatus

/**
 * Конвертеры enum ↔ TEXT для Room.
 * Храним enum.name — SQL-литералы в DAO остаются валидными.
 */
class Converters {

    @TypeConverter
    fun fromSyncStatus(value: SyncStatus): String = value.name

    @TypeConverter
    fun toSyncStatus(value: String): SyncStatus = SyncStatus.valueOf(value)

    @TypeConverter
    fun fromLifeStatus(value: PetLifeStatus): String = value.name

    @TypeConverter
    fun toLifeStatus(value: String): PetLifeStatus = PetLifeStatus.valueOf(value)

    @TypeConverter
    fun fromDeathCause(value: DeathCause?): String? = value?.name

    @TypeConverter
    fun toDeathCause(value: String?): DeathCause? = value?.let { DeathCause.valueOf(it) }
}
