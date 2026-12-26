package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        GameProjectEntity::class,
        AnalysisReportEntity::class,
        AiQueryHistoryEntity::class,
        BackupRecordEntity::class,
        AutomationStepEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class GameForgeDatabase : RoomDatabase() {
    abstract fun gameProjectDao(): GameProjectDao
    abstract fun analysisReportDao(): AnalysisReportDao
    abstract fun aiHistoryDao(): AiHistoryDao
    abstract fun backupRecordDao(): BackupRecordDao
    abstract fun automationStepDao(): AutomationStepDao

    companion object {
        @Volatile
        private var INSTANCE: GameForgeDatabase? = null

        fun getInstance(context: Context): GameForgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GameForgeDatabase::class.java,
                    "gameforge_2027.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build()
                    .also { INSTANCE = it }
            }
        }
    }
}
