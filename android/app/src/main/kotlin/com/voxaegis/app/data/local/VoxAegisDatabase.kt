package com.voxaegis.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.data.local.dao.AnalysisRecordDao
import com.voxaegis.app.data.local.dao.AppSettingsDao
import com.voxaegis.app.data.local.dao.TrustedContactDao
import com.voxaegis.app.data.local.dao.UserProfileDao
import com.voxaegis.app.data.local.entity.AnalysisRecordEntity
import com.voxaegis.app.data.local.entity.AppSettingsEntity
import com.voxaegis.app.data.local.entity.TrustedContactEntity
import com.voxaegis.app.data.local.entity.UserProfileEntity

class VoxAegisConverters {
    @TypeConverter
    fun fromRiskLevel(value: RiskLevel): String = value.name

    @TypeConverter
    fun toRiskLevel(raw: String): RiskLevel {
        return RiskLevel.entries.firstOrNull { it.name == raw } ?: RiskLevel.UNKNOWN
    }
}

@Database(
    entities = [
        UserProfileEntity::class,
        TrustedContactEntity::class,
        AnalysisRecordEntity::class,
        AppSettingsEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(VoxAegisConverters::class)
abstract class VoxAegisDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun trustedContactDao(): TrustedContactDao
    abstract fun analysisRecordDao(): AnalysisRecordDao
    abstract fun appSettingsDao(): AppSettingsDao
}
