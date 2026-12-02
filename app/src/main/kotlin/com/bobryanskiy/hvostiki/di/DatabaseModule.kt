package com.bobryanskiy.hvostiki.di

import android.content.Context
import androidx.room.Room
import com.bobryanskiy.hvostiki.BuildConfig
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetDao
import com.bobryanskiy.hvostiki.data.database.AppDatabase
import com.bobryanskiy.hvostiki.data.database.AppMigrations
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
        val builder = Room.databaseBuilder(context, AppDatabase::class.java, "hvostiki_db")
            .addMigrations(*AppMigrations.ALL)
        if (BuildConfig.DEBUG) {
            builder.fallbackToDestructiveMigration(true)
        }
        return builder.build()
    }

    @Provides
    @Singleton
    fun providePetDao(database: AppDatabase): PetDao = database.petDao()
}
