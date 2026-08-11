package com.bobryanskiy.hvostiki.di

import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.logging.impl.TimberAppLogger
import com.bobryanskiy.hvostiki.core.string.ResourceStringProvider
import com.bobryanskiy.hvostiki.feature.pair.data.local.PairDao
import com.bobryanskiy.hvostiki.feature.pet.data.local.PetDao
import com.bobryanskiy.hvostiki.feature.pair.data.local.LocalPairDataSource
import com.bobryanskiy.hvostiki.feature.pet.data.local.LocalPetDataSource
import com.bobryanskiy.hvostiki.feature.pair.data.local.RoomLocalPairDataSource
import com.bobryanskiy.hvostiki.feature.pet.data.local.RoomLocalPetDataSource
import com.bobryanskiy.hvostiki.feature.auth.data.AuthRepositoryImpl
import com.bobryanskiy.hvostiki.data.repository.BalanceConfigRepositoryImpl
import com.bobryanskiy.hvostiki.data.repository.DataStoreSessionRepository
import com.bobryanskiy.hvostiki.data.repository.DataStoreSettingsRepository
import com.bobryanskiy.hvostiki.feature.pair.data.PairRepositoryImpl
import com.bobryanskiy.hvostiki.feature.pet.data.PetRepositoryImpl
import com.bobryanskiy.hvostiki.feature.auth.data.UserRepositoryImpl
import com.bobryanskiy.hvostiki.feature.pet.data.PetSyncManager
import com.bobryanskiy.hvostiki.core.util.SystemClock
import com.bobryanskiy.hvostiki.core.util.UuidIdGenerator
import com.bobryanskiy.hvostiki.core.domain.provider.StringProvider
import com.bobryanskiy.hvostiki.feature.auth.domain.AuthRepository
import com.bobryanskiy.hvostiki.core.domain.repository.BalanceConfigRepository
import com.bobryanskiy.hvostiki.feature.pair.domain.PairRepository
import com.bobryanskiy.hvostiki.feature.pet.domain.PetRepository
import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.repository.SettingsRepository
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.bobryanskiy.hvostiki.core.domain.util.Clock
import com.bobryanskiy.hvostiki.core.domain.util.IdGenerator
import com.bobryanskiy.hvostiki.feature.pair.data.remote.FirestorePairRemoteDataSource
import com.bobryanskiy.hvostiki.feature.pair.data.remote.PairRemoteDataSource
import com.bobryanskiy.hvostiki.feature.pet.data.remote.FirestorePetRemoteDataSource
import com.bobryanskiy.hvostiki.feature.pet.data.remote.PetRemoteDataSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    // ─── Repository bindings ─────────────────────────────────────────
    @Binds @Singleton
    abstract fun bindAuthRepo(impl: AuthRepositoryImpl): AuthRepository

    @Binds @Singleton
    abstract fun bindPetRepo(impl: PetRepositoryImpl): PetRepository

    @Binds @Singleton
    abstract fun bindPairRepo(impl: PairRepositoryImpl): PairRepository

    @Binds @Singleton
    abstract fun bindUserRepository(impl: UserRepositoryImpl): UserRepository
    @Binds @Singleton
    abstract fun bindBalanceConfigRepository(impl: BalanceConfigRepositoryImpl): BalanceConfigRepository

    @Binds @Singleton
    abstract fun provideSessionRepository(impl: DataStoreSessionRepository): SessionRepository

    @Binds @Singleton
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    // ─── DataSource bindings ─────────────────────────────────────────
    @Binds @Singleton
    abstract fun bindPetRemoteDataSource(impl: FirestorePetRemoteDataSource): PetRemoteDataSource
    @Binds @Singleton
    abstract fun bindPairRemoteDataSource(impl: FirestorePairRemoteDataSource): PairRemoteDataSource

    // ─── Utility bindings ────────────────────────────────────────────
    @Binds @Singleton
    abstract fun bindIdGenerator(impl: UuidIdGenerator): IdGenerator

    @Binds @Singleton
    abstract fun bindClock(impl: SystemClock): Clock

    @Binds @Singleton
    abstract fun bindAppLogger(impl: TimberAppLogger): AppLogger

    @Binds @Singleton
    abstract fun bindStringResourceProvider(impl: ResourceStringProvider): StringProvider

    // ─── Providers (то что нельзя через @Binds) ─────────────────────
    companion object {
        @Provides @Singleton
        fun provideLocalPetDataSource(petDao: PetDao): LocalPetDataSource =
            RoomLocalPetDataSource(petDao)

        @Provides @Singleton
        fun provideLocalPairDataSource(pairDao: PairDao): LocalPairDataSource =
            RoomLocalPairDataSource(pairDao)

        @Provides @Singleton
        fun provideSyncManager(
            local: LocalPetDataSource,
            remote: PetRemoteDataSource,
            auth: AuthRepository,
            logger: AppLogger,
            @IoDispatcher io: CoroutineDispatcher
        ): PetSyncManager = PetSyncManager(local, remote, auth, logger, io)
    }
}
