package com.voxaegis.app.di

import android.content.Context
import androidx.room.Room
import com.voxaegis.app.data.local.VoxAegisDatabase
import com.voxaegis.app.data.local.dao.AnalysisRecordDao
import com.voxaegis.app.data.local.dao.AppSettingsDao
import com.voxaegis.app.data.local.dao.TrustedContactDao
import com.voxaegis.app.data.local.dao.UserProfileDao
import com.voxaegis.app.data.repository.AnalysisRecordRepositoryImpl
import com.voxaegis.app.data.repository.AppSettingsRepositoryImpl
import com.voxaegis.app.data.repository.TrustedContactRepositoryImpl
import com.voxaegis.app.data.repository.UserProfileRepositoryImpl
import com.voxaegis.app.domain.repository.AnalysisRecordRepository
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.repository.TrustedContactRepository
import com.voxaegis.app.domain.repository.UserProfileRepository
import dagger.Binds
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
    fun provideVoxAegisDatabase(
        @ApplicationContext context: Context
    ): VoxAegisDatabase {
        return Room.databaseBuilder(
            context,
            VoxAegisDatabase::class.java,
            "voxaegis_local.db"
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    fun provideUserProfileDao(db: VoxAegisDatabase): UserProfileDao = db.userProfileDao()

    @Provides
    fun provideTrustedContactDao(db: VoxAegisDatabase): TrustedContactDao = db.trustedContactDao()

    @Provides
    fun provideAnalysisRecordDao(db: VoxAegisDatabase): AnalysisRecordDao = db.analysisRecordDao()

    @Provides
    fun provideAppSettingsDao(db: VoxAegisDatabase): AppSettingsDao = db.appSettingsDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindUserProfileRepository(impl: UserProfileRepositoryImpl): UserProfileRepository

    @Binds
    @Singleton
    abstract fun bindTrustedContactRepository(impl: TrustedContactRepositoryImpl): TrustedContactRepository

    @Binds
    @Singleton
    abstract fun bindAnalysisRecordRepository(impl: AnalysisRecordRepositoryImpl): AnalysisRecordRepository

    @Binds
    @Singleton
    abstract fun bindAppSettingsRepository(impl: AppSettingsRepositoryImpl): AppSettingsRepository
}
