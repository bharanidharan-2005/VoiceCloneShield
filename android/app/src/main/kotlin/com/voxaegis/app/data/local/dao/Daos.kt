package com.voxaegis.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.data.local.entity.AnalysisRecordEntity
import com.voxaegis.app.data.local.entity.AppSettingsEntity
import com.voxaegis.app.data.local.entity.TrustedContactEntity
import com.voxaegis.app.data.local.entity.UserProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    suspend fun getProfile(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)

    @Query("DELETE FROM user_profile")
    suspend fun clearAll()
}

@Dao
interface TrustedContactDao {
    @Query("SELECT * FROM trusted_contacts ORDER BY isPrimary DESC, createdAtEpochMs DESC")
    fun observeAll(): Flow<List<TrustedContactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(contact: TrustedContactEntity): Long

    @Query("UPDATE trusted_contacts SET isPrimary = 0 WHERE isPrimary = 1")
    suspend fun clearPrimaryFlags()

    @Query("UPDATE trusted_contacts SET isPrimary = 1 WHERE id = :contactId")
    suspend fun markPrimary(contactId: Long)

    @Transaction
    suspend fun setPrimaryAtomic(contactId: Long) {
        clearPrimaryFlags()
        markPrimary(contactId)
    }

    @Query("UPDATE trusted_contacts SET isGuardian = 0 WHERE isGuardian = 1")
    suspend fun clearGuardianFlags()

    @Query("UPDATE trusted_contacts SET isGuardian = 1 WHERE id = :contactId")
    suspend fun markGuardian(contactId: Long)

    @Transaction
    suspend fun setGuardianAtomic(contactId: Long?) {
        clearGuardianFlags()
        if (contactId != null) {
            markGuardian(contactId)
        }
    }

    @Query("DELETE FROM trusted_contacts WHERE id = :contactId")
    suspend fun deleteById(contactId: Long)

    @Query("DELETE FROM trusted_contacts")
    suspend fun clearAll()
}

@Dao
interface AnalysisRecordDao {
    @Query("SELECT * FROM analysis_records ORDER BY analyzedAtEpochMs DESC")
    fun observeAll(): Flow<List<AnalysisRecordEntity>>

    @Query("SELECT * FROM analysis_records WHERE riskLevel = :riskLevel ORDER BY analyzedAtEpochMs DESC")
    fun observeByRisk(riskLevel: RiskLevel): Flow<List<AnalysisRecordEntity>>

    @Query("SELECT * FROM analysis_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AnalysisRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: AnalysisRecordEntity)

    @Query("DELETE FROM analysis_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM analysis_records")
    suspend fun clearAll()
}

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettingsEntity)

    @Query("DELETE FROM app_settings")
    suspend fun clearAll()
}
