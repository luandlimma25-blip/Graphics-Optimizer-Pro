package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "game_projects")
data class GameProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int? = null,
    val targetSdk: Int? = null,
    val sourceType: String, // "INSTALLED" or "IMPORTED"
    val baseApkPath: String,
    val splitApkCount: Int,
    val splitPathsJoined: String = "",
    val nativeLibDir: String = "",
    val obbPath: String = "",
    val primaryAbi: String,
    val isApkReadable: Boolean,
    val obbAccessible: Boolean,
    val signatureSha256: String = "Indisponível",
    val signatureSubject: String = "",
    val detectedEngine: String,
    val engineConfidence: String,
    val engineEvidenceSummary: String,
    val graphicsIndicatorsSummary: String = "",
    val configCandidatesJoined: String = "",
    val lastSha256: String,
    val lastScanTimestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "analysis_reports")
data class AnalysisReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long?,
    val fileName: String,
    val filePath: String,
    val sha256: String,
    val toolName: String,
    val toolVersion: String,
    val method: String,
    val evidenceFound: String,
    val outcome: String,
    val classification: String, // EvidenceLevel name
    val errorMessage: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_query_history")
data class AiQueryHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long?,
    val providerName: String,
    val modelName: String,
    val agentRole: String,
    val promptSummary: String,
    val responseText: String,
    val latencyMs: Long,
    val evidenceLevel: String,
    val consensusSummary: String? = null,
    val errorMessage: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "backup_records")
data class BackupRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long?,
    val originalFileName: String,
    val originalSourceHint: String,
    val backupFilePath: String,
    val sizeBytes: Long,
    val sha256Original: String,
    val sha256Modified: String? = null,
    val operationType: String,
    val notes: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "automation_steps")
data class AutomationStepEntity(
    @PrimaryKey val stepOrder: Int,
    val runId: String,
    val title: String,
    val status: String, // PENDING, RUNNING, DONE, FAILED, BLOCKED, CANCELLED
    val detail: String,
    val evidenceOrigin: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)
