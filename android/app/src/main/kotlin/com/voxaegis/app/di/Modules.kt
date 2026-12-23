package com.voxaegis.app.di

import android.content.Context
import androidx.room.Room
import com.voxaegis.app.data.ai.AasistVoiceSpoofDetector
import com.voxaegis.app.data.ai.LocalModelRepository
import com.voxaegis.app.data.ai.OnnxAasistInferenceEngine
import com.voxaegis.app.data.audio.AasistAudioPreprocessor
import com.voxaegis.app.data.audio.AndroidAudioInspector
import com.voxaegis.app.data.audio.DefaultAnalysisOrchestrator
import com.voxaegis.app.data.audio.DefaultAudioQualityAnalyzer
import com.voxaegis.app.data.audio.HybridAudioDecoder
import com.voxaegis.app.data.local.VoxAegisDatabase
import com.voxaegis.app.data.local.dao.AnalysisRecordDao
import com.voxaegis.app.data.local.dao.AppSettingsDao
import com.voxaegis.app.data.local.dao.CallScreeningEventDao
import com.voxaegis.app.data.local.dao.FamilySafetyDao
import com.voxaegis.app.data.local.dao.TrustedContactDao
import com.voxaegis.app.data.local.dao.UserProfileDao
import com.voxaegis.app.data.repository.AnalysisRecordRepositoryImpl
import com.voxaegis.app.data.repository.AppSettingsRepositoryImpl
import com.voxaegis.app.data.repository.CallScreeningRepositoryImpl
import com.voxaegis.app.data.repository.TrustedContactRepositoryImpl
import com.voxaegis.app.data.repository.UserProfileRepositoryImpl
import com.voxaegis.app.data.scam.DefaultKeywordRiskEvaluator
import com.voxaegis.app.data.scam.DefaultKeywordSpottingEngine
import com.voxaegis.app.data.scam.DefaultLanguageDetector
import com.voxaegis.app.data.scam.DefaultScamIntentClassifier
import com.voxaegis.app.data.scam.DefaultTranscriptProcessor
import com.voxaegis.app.data.scam.MultilingualPhraseMatcher
import com.voxaegis.app.domain.audio.AnalysisOrchestrator
import com.voxaegis.app.domain.audio.AudioDecoder
import com.voxaegis.app.domain.audio.AudioInspector
import com.voxaegis.app.domain.audio.AudioPreprocessor
import com.voxaegis.app.domain.audio.AudioQualityAnalyzer
import com.voxaegis.app.domain.audio.ModelInferenceEngine
import com.voxaegis.app.domain.audio.ModelRepository
import com.voxaegis.app.domain.audio.VoiceSpoofDetector
import com.voxaegis.app.domain.repository.AnalysisRecordRepository
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.repository.CallScreeningRepository
import com.voxaegis.app.domain.repository.TrustedContactRepository
import com.voxaegis.app.domain.repository.UserProfileRepository
import com.voxaegis.app.domain.scam.KeywordRiskEvaluator
import com.voxaegis.app.domain.scam.KeywordSpottingEngine
import com.voxaegis.app.domain.scam.LanguageDetector
import com.voxaegis.app.domain.scam.PhraseMatcher
import com.voxaegis.app.domain.scam.ScamIntentClassifier
import com.voxaegis.app.domain.scam.TranscriptProcessor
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
        )
            .addMigrations(
                VoxAegisDatabase.MIGRATION_1_2,
                VoxAegisDatabase.MIGRATION_2_3,
                VoxAegisDatabase.MIGRATION_3_4
            )
            .build()
    }

    @Provides
    fun provideUserProfileDao(db: VoxAegisDatabase): UserProfileDao = db.userProfileDao()

    @Provides
    fun provideTrustedContactDao(db: VoxAegisDatabase): TrustedContactDao = db.trustedContactDao()

    @Provides
    fun provideAnalysisRecordDao(db: VoxAegisDatabase): AnalysisRecordDao = db.analysisRecordDao()

    @Provides
    fun provideAppSettingsDao(db: VoxAegisDatabase): AppSettingsDao = db.appSettingsDao()

    @Provides
    fun provideCallScreeningEventDao(db: VoxAegisDatabase): CallScreeningEventDao = db.callScreeningEventDao()

    @Provides
    fun provideFamilySafetyDao(db: VoxAegisDatabase): FamilySafetyDao = db.familySafetyDao()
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

    @Binds
    @Singleton
    abstract fun bindCallScreeningRepository(impl: CallScreeningRepositoryImpl): CallScreeningRepository
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AudioAiModule {

    @Binds
    @Singleton
    abstract fun bindAudioInspector(impl: AndroidAudioInspector): AudioInspector

    @Binds
    @Singleton
    abstract fun bindAudioDecoder(impl: HybridAudioDecoder): AudioDecoder

    @Binds
    @Singleton
    abstract fun bindAudioQualityAnalyzer(impl: DefaultAudioQualityAnalyzer): AudioQualityAnalyzer

    @Binds
    @Singleton
    abstract fun bindAudioPreprocessor(impl: AasistAudioPreprocessor): AudioPreprocessor

    @Binds
    @Singleton
    abstract fun bindModelInferenceEngine(impl: OnnxAasistInferenceEngine): ModelInferenceEngine

    @Binds
    @Singleton
    abstract fun bindVoiceSpoofDetector(impl: AasistVoiceSpoofDetector): VoiceSpoofDetector

    @Binds
    @Singleton
    abstract fun bindModelRepository(impl: LocalModelRepository): ModelRepository

    @Binds
    @Singleton
    abstract fun bindAnalysisOrchestrator(impl: DefaultAnalysisOrchestrator): AnalysisOrchestrator

    @Binds
    @Singleton
    abstract fun bindLanguageDetector(impl: DefaultLanguageDetector): LanguageDetector

    @Binds
    @Singleton
    abstract fun bindTranscriptProcessor(impl: DefaultTranscriptProcessor): TranscriptProcessor

    @Binds
    @Singleton
    abstract fun bindPhraseMatcher(impl: MultilingualPhraseMatcher): PhraseMatcher

    @Binds
    @Singleton
    abstract fun bindScamIntentClassifier(impl: DefaultScamIntentClassifier): ScamIntentClassifier

    @Binds
    @Singleton
    abstract fun bindKeywordSpottingEngine(impl: DefaultKeywordSpottingEngine): KeywordSpottingEngine

    @Binds
    @Singleton
    abstract fun bindKeywordRiskEvaluator(impl: DefaultKeywordRiskEvaluator): KeywordRiskEvaluator
}
