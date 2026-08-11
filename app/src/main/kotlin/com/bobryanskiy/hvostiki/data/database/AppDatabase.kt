package com.bobryanskiy.hvostiki.data.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.bobryanskiy.hvostiki.feature.pair.data.local.PairDao
import com.bobryanskiy.hvostiki.feature.pair.data.local.PairEntity
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetDao
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetEntity

@Database(
    entities = [PetEntity::class, PairEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun petDao(): PetDao
    abstract fun pairDao(): PairDao
}
