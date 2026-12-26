package com.example.ui

import android.content.Context
import com.example.ai.ExternalAiClient
import com.example.ai.GeminiAiService
import com.example.ai.MultiAiCoordinator
import com.example.data.local.GameForgeDatabase
import com.example.data.local.GameForgeRepository
import com.example.data.local.SettingsStore
import com.example.engine.BackupManager
import com.example.engine.ShizukuManager
import java.io.File

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: GameForgeDatabase = GameForgeDatabase.getInstance(appContext)
    val repository: GameForgeRepository = GameForgeRepository(database)
    val settingsStore: SettingsStore = SettingsStore(appContext)
    val backupManager: BackupManager = BackupManager(File(appContext.filesDir, "backups"))
    val shizukuManager: ShizukuManager = ShizukuManager(appContext)
    val geminiService: GeminiAiService = GeminiAiService()
    val externalAiClient: ExternalAiClient = ExternalAiClient()
    val aiCoordinator: MultiAiCoordinator = MultiAiCoordinator(geminiService, externalAiClient, repository)
    val keysDir: File = File(appContext.filesDir, "keys")
    val importsDir: File = File(appContext.filesDir, "imports").apply { mkdirs() }
    val exportsDir: File = File(appContext.filesDir, "exports").apply { mkdirs() }
}
