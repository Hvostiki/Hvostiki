package com.bobryanskiy.hvostiki.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.bobryanskiy.hvostiki.feature.pair.data.local.PairDao
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetDao
import com.bobryanskiy.hvostiki.data.database.AppDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(context, AppDatabase::class.java, "hvostiki_db")
            .fallbackToDestructiveMigration(true) // TODO
            .build()
    }

    @Provides
    @Singleton
    fun providePetDao(database: AppDatabase): PetDao = database.petDao()

    @Provides
    @Singleton
    fun providePairDao(database: AppDatabase): PairDao = database.pairDao()
}
