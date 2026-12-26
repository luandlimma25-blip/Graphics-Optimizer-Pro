package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameProjectDao {
    @Query("SELECT * FROM game_projects ORDER BY lastScanTimestamp DESC")
    fun observeAll(): Flow<List<GameProjectEntity>>

    @Query("SELECT * FROM game_projects WHERE packageName = :packageName LIMIT 1")
    suspend fun findByPackage(packageName: String): GameProjectEntity?

    @Query("SELECT * FROM game_projects WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): GameProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: GameProjectEntity): Long

    @Update
    suspend fun update(project: GameProjectEntity)

    @Query("DELETE FROM game_projects WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AnalysisReportDao {
    @Query("SELECT * FROM analysis_reports ORDER BY timestampMs DESC LIMIT 200")
    fun observeAll(): Flow<List<AnalysisReportEntity>>

    @Query("SELECT * FROM analysis_reports WHERE projectId = :projectId ORDER BY timestampMs DESC")
    fun observeByProject(projectId: Long): Flow<List<AnalysisReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(report: AnalysisReportEntity): Long

    @Query("DELETE FROM analysis_reports WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AiHistoryDao {
    @Query("SELECT * FROM ai_query_history ORDER BY timestampMs DESC LIMIT 150")
    fun observeAll(): Flow<List<AiQueryHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AiQueryHistoryEntity): Long

    @Query("DELETE FROM ai_query_history")
    suspend fun clearAll()
}

@Dao
interface BackupRecordDao {
    @Query("SELECT * FROM backup_records ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<BackupRecordEntity>>

    @Query("SELECT * FROM backup_records WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): BackupRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: BackupRecordEntity): Long

    @Query("DELETE FROM backup_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AutomationStepDao {
    @Query("SELECT * FROM automation_steps ORDER BY stepOrder ASC")
    fun observeAll(): Flow<List<AutomationStepEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(steps: List<AutomationStepEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(step: AutomationStepEntity)

    @Query("DELETE FROM automation_steps")
    suspend fun clearAll()
}
