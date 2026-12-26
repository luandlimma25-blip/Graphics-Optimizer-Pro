package com.example.data.local

import kotlinx.coroutines.flow.Flow

class GameForgeRepository(
    private val db: GameForgeDatabase
) {
    val projects: Flow<List<GameProjectEntity>> = db.gameProjectDao().observeAll()
    val reports: Flow<List<AnalysisReportEntity>> = db.analysisReportDao().observeAll()
    val aiHistory: Flow<List<AiQueryHistoryEntity>> = db.aiHistoryDao().observeAll()
    val backups: Flow<List<BackupRecordEntity>> = db.backupRecordDao().observeAll()
    val automationSteps: Flow<List<AutomationStepEntity>> = db.automationStepDao().observeAll()

    fun reportsForProject(projectId: Long): Flow<List<AnalysisReportEntity>> =
        db.analysisReportDao().observeByProject(projectId)

    suspend fun upsertProject(project: GameProjectEntity): Long {
        val existing = db.gameProjectDao().findByPackage(project.packageName)
        return if (existing != null) {
            val updated = project.copy(id = existing.id)
            db.gameProjectDao().update(updated)
            existing.id
        } else {
            db.gameProjectDao().insert(project)
        }
    }

    suspend fun getProjectById(id: Long): GameProjectEntity? =
        db.gameProjectDao().findById(id)

    suspend fun deleteProject(id: Long) = db.gameProjectDao().deleteById(id)

    suspend fun addReport(report: AnalysisReportEntity): Long =
        db.analysisReportDao().insert(report)

    suspend fun deleteReport(id: Long) = db.analysisReportDao().deleteById(id)

    suspend fun addAiHistory(entry: AiQueryHistoryEntity): Long =
        db.aiHistoryDao().insert(entry)

    suspend fun clearAiHistory() = db.aiHistoryDao().clearAll()

    suspend fun addBackup(record: BackupRecordEntity): Long =
        db.backupRecordDao().insert(record)

    suspend fun findBackup(id: Long): BackupRecordEntity? =
        db.backupRecordDao().findById(id)

    suspend fun deleteBackup(id: Long) = db.backupRecordDao().deleteById(id)

    suspend fun replaceAutomationSteps(steps: List<AutomationStepEntity>) {
        db.automationStepDao().clearAll()
        db.automationStepDao().upsertAll(steps)
    }

    suspend fun updateAutomationStep(step: AutomationStepEntity) {
        db.automationStepDao().upsert(step)
    }
}
